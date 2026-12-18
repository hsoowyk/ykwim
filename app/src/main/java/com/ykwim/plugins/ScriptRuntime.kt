package com.ykwim.plugins

import com.ykwim.lyrics.LyricsDoc
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.mozilla.javascript.Callable
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.Function
import org.mozilla.javascript.LambdaFunction
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Thrown from the instruction observer: scripts cannot catch an Error. */
private class ScriptTimeout : Error("script timed out")

/** A script failure that was already logged to the plugin's log. */
internal class PluginError(msg: String) : RuntimeException(msg)

private class PCtx(f: ContextFactory) : Context(f) { @JvmField var deadline = Long.MAX_VALUE }

/** Interpreted mode (no bytecode generation on Android), ES6, and a deadline checked every few thousand instructions. */
private object Factory : ContextFactory() {
    override fun makeContext(): Context = PCtx(this).apply {
        @Suppress("DEPRECATION") setInterpretedMode(true)
        languageVersion = Context.VERSION_ES6
        instructionObserverThreshold = 10_000
        maximumInterpreterStackDepth = 3000
        setClassShutter { false }
    }

    override fun observeInstructionCount(cx: Context, instructionCount: Int) {
        if (System.currentTimeMillis() > (cx as PCtx).deadline) throw ScriptTimeout()
    }
}

/**
 * JavaScript plugins on Rhino. One scope and one
 * thread per plugin, so a slow plugin never blocks another and scripts stay single-threaded.
 * Everything crosses the bridge as JSON strings; the JS side (PRELUDE) builds the modules.
 */
internal class ScriptRuntime(p: Plugin) : Runtime(p) {
    private val exec: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(null, r, "plugin-${p.id}", 2L shl 20).apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
    }
    private var scope: ScriptableObject? = null
    private var bootError: String? = null
    private object Missing

    companion object {
        private val capNames = Cap.entries.joinToString("|") { it.key }
        private val direct = Regex("""exports\s*\.\s*($capNames)\s*=""")
        private val anyKey = Regex("""\b($capNames)\s*[:(]""")

        /** Exports, found without running the script (so listing plugins costs nothing). */
        fun scanCaps(p: Plugin): Set<Cap> {
            val files = p.dir.walkTopDown().maxDepth(3).filter { it.isFile && it.extension == "js" }.take(20).toList()
            val names = HashSet<String>()
            files.forEach { f ->
                val src = runCatching { f.readText() }.getOrDefault("")
                direct.findAll(src).forEach { names += it.groupValues[1] }
                if (Regex("""module\.exports\s*=""").containsMatchIn(src)) anyKey.findAll(src.substringAfter("module.exports")).forEach { names += it.groupValues[1] }
            }
            return Cap.entries.filter { it.key in names }.toSet()
        }

        private val constDecl = Regex("""(?<![\w$.'"])const\s+(?=[\w$\[{])""")
        private fun str(a: Array<out Any?>, i: Int): String = if (i < a.size) Context.toString(a[i]) else ""
    }

    // ------------------------------------------------------------ calls

    /** Run exports[fn](...args) with a deadline. Returns null if the export is missing or returned nothing. */
    private fun call(fn: String, args: List<JsonElement>, deadline: Long): JsonElement? {
        val fut = exec.submit(java.util.concurrent.Callable<Any?> { invoke(fn, JsonArray(args).toString(), deadline) })
        val r = try {
            fut.get((deadline - System.currentTimeMillis()).coerceAtLeast(1) + 400, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            fut.cancel(true); fail("$fn() timed out")
        } catch (e: java.util.concurrent.ExecutionException) {
            throw e.cause ?: e
        }
        return if (r === Missing) null else r as JsonElement?
    }

    private fun fail(msg: String): Nothing {
        p.lastError = msg
        p.log.add('E', msg)
        throw PluginError(msg)
    }

    private fun invoke(fn: String, argsJson: String, deadline: Long): Any? {
        val cx = Factory.enterContext() as PCtx
        try {
            cx.deadline = deadline
            val sc = boot(cx)
            val callFn = sc.get("__call", sc) as Function
            val out = Context.toString(callFn.call(cx, sc, sc, arrayOf(fn, argsJson)))
            val o = Manifest.json.parseToJsonElement(out)
            if (o["missing"] != null) return Missing
            return o["v"]?.takeIf { it != JsonNull }
        } catch (e: ScriptTimeout) {
            fail("$fn() timed out")
        } catch (e: RhinoException) {
            fail("$fn(): ${e.details()}" + (e.scriptStackTrace?.lineSequence()?.firstOrNull { it.isNotBlank() }?.let { " (${it.trim()})" } ?: ""))
        } finally {
            Context.exit()
        }
    }

    private fun boot(cx: Context): ScriptableObject {
        scope?.let { return it }
        bootError?.let { throw PluginError(it) }
        val t0 = System.currentTimeMillis()
        try {
            p.manifest.requires.forEach { dep ->
                val d = Plugins.find(dep) ?: error("needs the dep plugin \"$dep\", which is not installed")
                require(Manifest.T_DEP in d.manifest.kinds) { "\"$dep\" is not a dep plugin" }
                require(Plugins.isEnabled(dep)) { "needs \"$dep\", which is disabled" }
            }
            val sc = cx.initSafeStandardObjects()
            ScriptableObject.putProperty(sc, "__native", LambdaFunction(sc, "__native", 2, Callable { _, _, _, a -> native(str(a, 0), str(a, 1)) }))
            ScriptableObject.putProperty(sc, "__compile", LambdaFunction(sc, "__compile", 1, Callable { c, s, _, a -> compile(c, s, str(a, 0)) }))
            ScriptableObject.putProperty(sc, "__settings", JsonObject(p.settings().mapValues { JsonPrimitive(it.value) }).toString())
            ScriptableObject.putProperty(sc, "__app", buildJsonObject {
                put("name", "ykwim"); put("version", Plugins.appVersion); put("userAgent", Plugins.userAgent)
                put("platform", "android"); put("plugin", p.id)
            }.toString())
            cx.evaluateString(sc, PRELUDE, "<ykwim>", 1, null)
            cx.evaluateString(sc, "__boot(" + JsonPrimitive(p.manifest.entry).toString() + ")", "<boot>", 1, null)
            scope = sc
            p.log.add('D', "Loaded in ${System.currentTimeMillis() - t0} ms")
            return sc
        } catch (e: Throwable) {
            val msg = "Could not load: " + ((e as? RhinoException)?.let { it.details() + " (line ${it.lineNumber()})" } ?: e.message ?: e.javaClass.simpleName)
            bootError = msg
            p.lastError = msg
            p.log.add('E', msg)
            throw PluginError(msg)
        }
    }

    /** Resolve a require() target to a file inside the plugin (or a dep) folder. */
    private fun resolveModule(base: String, dir: String, name: String): JsonObject {
        val (root, newBase, rel) = if (name.startsWith("dep:")) {
            val id = name.removePrefix("dep:")
            require(id in p.manifest.requires) { "require(\"$name\"): list \"$id\" in \"requires\"" }
            val d = Plugins.find(id) ?: error("dep plugin \"$id\" is not installed")
            Triple(d.dir, "dep:$id", d.manifest.entry)
        } else {
            require(name.startsWith("./") || name.startsWith("../")) { "unknown module \"$name\"" }
            val root = if (base.startsWith("dep:")) Plugins.find(base.removePrefix("dep:"))?.dir ?: error("missing $base") else p.dir
            Triple(root, base, if (dir.isEmpty()) name else "$dir/$name")
        }
        var f = File(root, rel).canonicalFile
        if (!f.exists() && File(f.path + ".js").exists()) f = File(f.path + ".js")
        if (f.isDirectory) f = File(f, "index.js")
        require(f.path.startsWith(root.canonicalPath + File.separator)) { "require(\"$name\") leaves the plugin folder" }
        require(f.isFile) { "require(\"$name\"): file not found" }
        val relPath = f.path.removePrefix(root.canonicalPath + File.separator)
        return buildJsonObject { put("key", "$newBase|$relPath"); put("base", newBase); put("dir", relPath.substringBeforeLast('/', "")) }
    }

    private fun compile(cx: Context, sc: Scriptable, key: String): Any {
        val base = key.substringBefore('|'); val rel = key.substringAfter('|')
        val root = if (base.startsWith("dep:")) Plugins.find(base.removePrefix("dep:"))!!.dir else p.dir
        // Rhino scopes `const` to the function (and rejects `for (const x of …)`); `let` is block-scoped there.
        val src = constDecl.replace(File(root, rel).readText(), "let ")
        return cx.evaluateString(sc, "(function (exports, require, module) {" + src + "\n})", "${p.id}/$rel".removePrefix("${p.id}/dep:"), 1, null)
    }

    // ------------------------------------------------------------ native modules

    /** One entry point for every native call: op + JSON args → {"v":…} or {"e":"message"}. */
    private fun native(op: String, argsJson: String): String = try {
        val a = Manifest.json.parseToJsonElement(argsJson) as JsonArray
        fun s(i: Int) = a.getOrNull(i).text()
        val v: JsonElement = when (op) {
            "log" -> { p.log.add(s(0).firstOrNull() ?: 'I', s(1)); JsonNull }
            "resolve" -> resolveModule(s(0), s(1), s(2))
            "http" -> http(a[0] as JsonObject)
            "crypto" -> JsonPrimitive(crypto(s(0), s(1), s(2)))
            "storage.get" -> p.storage.get(s(0))?.let { JsonPrimitive(it) } ?: JsonNull
            "storage.set" -> { p.storage.set(s(0), s(1)); JsonNull }
            "storage.remove" -> { p.storage.set(s(0), null); JsonNull }
            "storage.all" -> JsonObject(p.storage.all().mapValues { JsonPrimitive(it.value) })
            "lyrics.parse" -> Match.parseLyrics(s(0), s(1), p.name)?.let { Match.lyricsToJson(it) } ?: JsonNull
            "lyrics.clean" -> JsonPrimitive(Match.cleanTitle(s(0)))
            "lyrics.primary" -> JsonPrimitive(Match.primaryArtist(s(0)))
            "lyrics.score" -> JsonPrimitive(Match.score(s(0), s(1), s(2).toDoubleOrNull()?.toLong() ?: 0, s(3), s(4), s(5).toDoubleOrNull()?.toLong() ?: 0))
            "lyrics.krc" -> JsonPrimitive(Match.decodeKrc(s(0)))
            "ytdlp.search" -> JsonArray(Match.youtubeSearch(s(0), s(1).toIntOrNull() ?: 20, s(2).ifEmpty { "ytmusic" }).map { it.json() })
            "ytdlp.playlist" -> JsonArray(Match.youtubePlaylist(s(0), s(1).toIntOrNull() ?: 50).map { it.json() })
            "ytdlp.info" -> {
                val id = Match.youtubeId(s(0)).ifEmpty { error("not a YouTube URL") }
                Match.youtubeSearch(id, 1, "youtube").firstOrNull { it.videoId == id }?.json() ?: PTrack(id = id, source = "youtube", videoId = id, streamUrl = s(0)).json()
            }
            "ytdlp.stream" -> JsonPrimitive(kotlinx.coroutines.runBlocking { Plugins.resolveYoutube(Match.youtubeId(s(0)).ifEmpty { error("only YouTube URLs can be extracted on Android") }) }?.url ?: error("no YouTube plugin could play it"))
            else -> error("unknown native op $op")
        }
        "{\"v\":$v}"
    } catch (e: ScriptTimeout) {
        throw e
    } catch (e: Throwable) {
        buildJsonObject { put("e", e.message ?: e.javaClass.simpleName) }.toString()
    }

    private fun http(o: JsonObject): JsonElement {
        val deadline = (Context.getCurrentContext() as? PCtx)?.deadline ?: (System.currentTimeMillis() + 8000)
        val headers = (o["headers"] as? JsonObject)?.mapValues { it.value.text() }.orEmpty()
        val body = o["body"]?.takeIf { it != JsonNull }?.text()
        val r = Net.request(
            p, o["method"].text(), o["url"].text(), headers, body,
            o["contentType"].text().ifEmpty { null } ?: headers.entries.firstOrNull { it.key.equals("content-type", true) }?.value,
            deadline, o["timeout"].text().toLongOrNull() ?: 0,
        )
        return buildJsonObject {
            put("status", r.status); put("body", r.body); put("url", r.url)
            put("headers", JsonObject(r.headers.mapValues { JsonPrimitive(it.value) }))
        }
    }

    private fun crypto(algo: String, data: String, key: String): String {
        fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
        fun digest(name: String) = hex(MessageDigest.getInstance(name).digest(data.toByteArray()))
        fun hmac(name: String): String {
            val mac = Mac.getInstance(name); mac.init(SecretKeySpec(key.toByteArray(), name))
            return hex(mac.doFinal(data.toByteArray()))
        }
        return when (algo) {
            "md5" -> digest("MD5"); "sha1" -> digest("SHA-1"); "sha256" -> digest("SHA-256"); "sha512" -> digest("SHA-512")
            "hmac-sha256" -> hmac("HmacSHA256"); "hmac-sha1" -> hmac("HmacSHA1"); "hmac-sha512" -> hmac("HmacSHA512"); "hmac-md5" -> hmac("HmacMD5")
            "b64e" -> android.util.Base64.encodeToString(data.toByteArray(), android.util.Base64.NO_WRAP)
            "b64d" -> String(android.util.Base64.decode(data, android.util.Base64.DEFAULT))
            "hex" -> hex(data.toByteArray())
            "uuid" -> java.util.UUID.randomUUID().toString()
            else -> error("unknown algorithm $algo")
        }
    }

    // ------------------------------------------------------------ Runtime

    private fun res(fn: String, args: List<JsonElement>, deadline: Long) = PResult.from(call(fn, args, deadline), p.id)

    override fun search(q: String, deadline: Long) = res("search", listOf(JsonPrimitive(q)), deadline)
    override fun home(deadline: Long) = res("home", emptyList(), deadline)
    override fun recommend(t: PTrack, deadline: Long) = res("recommend", listOf(t.json()), deadline)
    override fun playlists(deadline: Long): List<PCollection> {
        val r = call("playlists", emptyList(), deadline)
        return ((r as? JsonArray) ?: r["playlists"].arr()).orEmpty().mapNotNull { PCollection.from(it, p.id) }
    }
    override fun open(c: PCollection, deadline: Long) = res("open", listOf(c.raw), deadline)

    override fun resolve(t: PTrack, deadline: Long): PStream? = when (val r = call("resolve", listOf(t.json()), deadline)) {
        null -> null
        is JsonPrimitive -> r.text().takeIf { it.isNotEmpty() }?.let { PStream(it, Match.looksLikePage(it)) }
        is JsonObject -> r["url"].text().takeIf { it.isNotEmpty() }?.let { u ->
            PStream(u, r["page"].text().toBooleanStrictOrNull() ?: Match.looksLikePage(u), (r["headers"] as? JsonObject)?.mapValues { it.value.text() }.orEmpty())
        }
        else -> null
    }

    override fun lyrics(q: LQuery, deadline: Long): LyricsDoc? {
        val r = call("lyrics", listOf(q.json()), deadline) as? JsonObject ?: return null
        val source = r["credit"].text().ifBlank { p.name }
        val content = r["content"]
        return if (content != null) Match.parseLyrics(r["format"].text(), content.text(), source) else Match.structuredLyrics(r, source)
    }

    override fun artwork(q: LQuery, deadline: Long): String? = call("artwork", listOf(q.json()), deadline).text().ifEmpty { null }

    override fun event(name: String, payload: JsonElement, deadline: Long) { call("onEvent", listOf(JsonPrimitive(name), payload), deadline) }

    /** ykwim methods map to exports with natural arguments: suggest(query), artist(artist), link(url), track(track), account(). */
    override fun call(method: String, params: JsonObject, deadline: Long): JsonElement? {
        val args: List<JsonElement> = when (method) {
            "suggest" -> listOf(params["query"] ?: JsonPrimitive(""))
            "artist" -> listOf(params["artist"] ?: params)
            "link" -> listOf(params["url"] ?: JsonPrimitive(""))
            "track" -> listOf(params["track"] ?: params)
            "account" -> emptyList()
            "search" -> listOf(params["query"] ?: JsonPrimitive(""), params)
            "open" -> listOf(params["collection"] ?: params, params)
            "resolve" -> listOf(params["track"] ?: params, params)
            "recommend" -> listOf(params["track"] ?: params, params)
            else -> listOf(params)
        }
        return call(method, args, deadline)
    }

    /** Settings are frozen into the scope when it boots: boot again on the next call. */
    override fun settingsChanged() {
        runCatching { exec.execute { scope = null; bootError = null } }
    }

    override fun close() { exec.shutdownNow() }
}

/** The JS half of the bridge: globals, require() and the modules, built on __native. */
private const val PRELUDE = """
(function (g) {
  var N = g.__native, C = g.__compile;
  delete g.__native; delete g.__compile;
  function nat(op) {
    var r = JSON.parse(N(op, JSON.stringify(Array.prototype.slice.call(arguments, 1))));
    if (r.e !== undefined) throw new Error(r.e);
    return r.v;
  }
  g.settings = Object.freeze(JSON.parse(g.__settings));
  g.app = Object.freeze(JSON.parse(g.__app));
  delete g.__settings; delete g.__app;
  function fmt(a) {
    return Array.prototype.map.call(a, function (x) {
      if (typeof x === 'string') return x;
      if (x instanceof Error) return String(x.message || x);
      try { return JSON.stringify(x); } catch (e) { return String(x); }
    }).join(' ');
  }
  function logger(l) { return function () { nat('log', l, fmt(arguments)); }; }
  g.console = { log: logger('I'), info: logger('I'), debug: logger('D'), warn: logger('W'), error: logger('E') };

  function enc(o) {
    var p = [];
    for (var k in o) if (o[k] !== undefined && o[k] !== null) p.push(encodeURIComponent(k) + '=' + encodeURIComponent(String(o[k])));
    return p.join('&');
  }
  function withQuery(u, q) { if (!q) return u; var s = enc(q); return s ? u + (u.indexOf('?') < 0 ? '?' : '&') + s : u; }
  function wrap(r) {
    var j = null;
    try { j = JSON.parse(r.body); } catch (e) {}
    return { status: r.status, ok: r.status >= 200 && r.status < 300, headers: r.headers, body: r.body, url: r.url, json: j,
             text: function () { return r.body; } };
  }
  function request(o) {
    if (typeof o === 'string') o = { url: o };
    o = o || {};
    var body = o.body, ct = o.contentType;
    if (body !== undefined && body !== null && typeof body !== 'string') { body = JSON.stringify(body); ct = ct || 'application/json'; }
    return wrap(nat('http', { url: withQuery(String(o.url), o.query), method: o.method || (body != null ? 'POST' : 'GET'),
      headers: o.headers || {}, body: body == null ? null : body, contentType: ct || null, timeout: o.timeout || 0 }));
  }
  function opt(o, extra) { var r = {}; o = o || {}; for (var k in o) r[k] = o[k]; for (var k2 in extra) r[k2] = extra[k2]; return r; }
  var mods = {};
  mods.http = {
    request: request,
    get: function (u, o) { return request(opt(o, { url: u, method: 'GET' })); },
    getJSON: function (u, o) { return request(opt(o, { url: u, method: 'GET' })).json; },
    post: function (u, b, o) { return request(opt(o, { url: u, method: 'POST', body: b })); },
    postJSON: function (u, b, o) { return request(opt(o, { url: u, method: 'POST', body: b })).json; },
    put: function (u, b, o) { return request(opt(o, { url: u, method: 'PUT', body: b })); },
    del: function (u, o) { return request(opt(o, { url: u, method: 'DELETE' })); },
    encode: enc
  };
  function c(a) { return function (s, k) { return nat('crypto', a, s == null ? '' : String(s), k == null ? '' : String(k)); }; }
  mods.crypto = {
    md5: c('md5'), sha1: c('sha1'), sha256: c('sha256'), sha512: c('sha512'),
    hmacSha256: function (k, m) { return nat('crypto', 'hmac-sha256', String(m), String(k)); },
    hmacSha1: function (k, m) { return nat('crypto', 'hmac-sha1', String(m), String(k)); },
    hmac: function (alg, k, m) { return nat('crypto', 'hmac-' + String(alg).toLowerCase().replace('-', ''), String(m), String(k)); },
    base64Encode: c('b64e'), base64Decode: c('b64d'), base64: c('b64e'), hex: c('hex'),
    uuid: function () { return nat('crypto', 'uuid', '', ''); }
  };
  mods.storage = {
    get: function (k) { var v = nat('storage.get', String(k)); if (v == null) return null; try { return JSON.parse(v); } catch (e) { return v; } },
    set: function (k, v) { nat('storage.set', String(k), JSON.stringify(v === undefined ? null : v)); },
    remove: function (k) { nat('storage.remove', String(k)); },
    all: function () { var a = nat('storage.all'), o = {}; for (var k in a) { try { o[k] = JSON.parse(a[k]); } catch (e) { o[k] = a[k]; } } return o; }
  };
  mods.lyrics = {
    parse: function (f, t) { return nat('lyrics.parse', String(f || ''), String(t || '')); },
    cleanTitle: function (s) { return nat('lyrics.clean', String(s || '')); },
    primaryArtist: function (s) { return nat('lyrics.primary', String(s || '')); },
    matchScore: function (q, t, a, d) { q = q || {}; return nat('lyrics.score', q.title || '', q.artist || '', q.durationMs || 0, t || '', a || '', d || 0); },
    decodeKRC: function (b) { return nat('lyrics.krc', String(b)); }
  };
  mods.ytdlp = {
    available: function () { return true; },
    search: function (q, n, site) { return nat('ytdlp.search', String(q), n || 20, site || 'ytmusic'); },
    info: function (u) { return nat('ytdlp.info', String(u)); },
    streamUrl: function (u) { return nat('ytdlp.stream', String(u)); },
    playlist: function (u, n) { return nat('ytdlp.playlist', String(u), n || 50); }
  };
  mods.lavalink = { connect: function () { throw new Error('Lavalink is not available on Android'); } };

  var cache = {};
  function makeRequire(base, dir) {
    return function (name) {
      if (Object.prototype.hasOwnProperty.call(mods, name)) return mods[name];
      var r = nat('resolve', base, dir, String(name));
      if (cache[r.key]) return cache[r.key].exports;
      var module = { exports: {} };
      cache[r.key] = module;
      C(r.key).call(module.exports, module.exports, makeRequire(r.base, r.dir), module);
      return module.exports;
    };
  }
  var main = null;
  g.__boot = function (entry) { main = makeRequire('', '')('./' + entry); g.exports = main; };
  g.__call = function (name, args) {
    var f = main && main[name];
    if (typeof f !== 'function') return '{"missing":true}';
    var r = f.apply(main, JSON.parse(args));
    return JSON.stringify({ v: r === undefined ? null : r });
  };
})(this);
"""
