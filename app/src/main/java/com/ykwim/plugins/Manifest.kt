package com.ykwim.plugins

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * plugin.json, the same format meofishes uses (docs/plugins/README.md there).
 * Only the fields ykwim acts on are typed; everything else is ignored.
 */
@Serializable
data class Manifest(
    val id: String = "",
    val name: String = "",
    val version: String = "",
    val author: String = "",
    val description: String = "",
    val homepage: String = "",
    val types: List<String> = emptyList(),
    val runtime: String = "",
    val entry: String = "",
    val modules: List<String> = emptyList(),
    val hosts: List<String> = emptyList(),
    val match: Boolean = false,
    val requires: List<String> = emptyList(),
    val events: List<String> = emptyList(),
    val settings: List<SettingDef> = emptyList(),
    val source: DeclSource? = null,
    val lyrics: DeclLyrics? = null,
    val artwork: DeclArtwork? = null,
    val animations: String = "",
    val icons: String = "",
    val player: Boolean = false,
) {
    /** Types with the pre-0.2 names converted (source → fnt+src, lyrics → fnt, hook → evt). */
    val kinds: Set<String> by lazy {
        types.flatMap {
            when (it.lowercase()) {
                "source" -> listOf(T_FNT, T_SRC); "lyrics" -> listOf(T_FNT); "hook" -> listOf(T_EVT)
                else -> listOf(it.lowercase())
            }
        }.toSet()
    }

    val isDeclarative get() = runtime == "declarative" || (runtime.isEmpty() && (source != null || lyrics != null || artwork != null))
    val isScript get() = runtime == "script"

    /** Why this plugin cannot run here, or null when it can. */
    val unsupported: String? get() = when {
        runtime == "process" -> "Desktop only (process runtime)"
        player -> "Desktop only (player replacement)"
        kinds.isNotEmpty() && kinds.all { it == T_ANI || it == T_XTM } -> "Desktop only (${kinds.joinToString(" + ")})"
        !isDeclarative && !isScript && runtime.isNotEmpty() -> "Unknown runtime \"$runtime\""
        !isDeclarative && !isScript -> "Desktop only (asset plugin)"
        else -> null
    }

    fun validate(): String? = when {
        !Regex("^[a-z0-9][a-z0-9._-]{0,63}$").matches(id) -> "Invalid plugin id \"$id\""
        name.isBlank() -> "plugin.json has no name"
        isScript && entry.isBlank() -> "Script plugin without \"entry\""
        else -> null
    }

    companion object {
        const val T_FNT = "fnt"; const val T_SRC = "src"; const val T_EVT = "evt"
        const val T_DEP = "dep"; const val T_ANI = "ani"; const val T_XTM = "xtm"

        val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

        fun parse(text: String): Manifest = json.decodeFromString(serializer(), text)
    }
}

@Serializable
data class SettingDef(
    val key: String = "",
    val label: String = "",
    val type: String = "string",
    val default: JsonElement = JsonNull,
    val choices: List<String> = emptyList(),
    val options: List<JsonElement> = emptyList(),
    val description: String = "",
    val placeholder: String = "",
) {
    val defaultText: String get() = default.text()
    /** "choice"/"select" values: `choices` (meofishes) or `options` (strings or {value,label}). */
    val choiceList: List<Pair<String, String>> get() =
        choices.map { it to it } + options.map { o ->
            if (o is JsonObject) (o["value"].text()) to (o["label"]?.text()?.ifEmpty { null } ?: o["value"].text())
            else o.text() to o.text()
        }
    val kind: String get() = when (type.lowercase()) {
        "bool", "boolean", "toggle", "switch" -> "bool"
        "number", "int", "integer", "float" -> "number"
        "choice", "select", "enum", "dropdown" -> "choice"
        "password", "secret" -> "password"
        "list", "array" -> "list"
        "text", "textarea", "multiline" -> "text"
        else -> "string"
    }
}

@Serializable
data class Req(
    val method: String = "",
    val url: String = "",
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
)

@Serializable
data class Endpoint(
    val method: String = "",
    val url: String = "",
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
    val items: String = "",
    val map: Map<String, String> = emptyMap(),
) { val req get() = Req(method, url, headers, body) }

@Serializable
data class ResolveBlock(
    val method: String = "",
    val url: String = "",
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
    val path: String = "",
) { val req get() = Req(method, url, headers, body) }

@Serializable
data class DeclSource(
    val baseUrl: String = "",
    val headers: Map<String, String> = emptyMap(),
    val search: Endpoint? = null,
    val home: Endpoint? = null,
    val recommend: Endpoint? = null,
    val resolve: ResolveBlock? = null,
    val resolver: String = "direct",
)

@Serializable
data class DeclLyrics(
    val baseUrl: String = "",
    val headers: Map<String, String> = emptyMap(),
    val request: Req = Req(),
    val path: String = "",
    val format: String = "auto",
    val formatPath: String = "",
    val credit: String = "",
)

@Serializable
data class DeclArtwork(
    val baseUrl: String = "",
    val headers: Map<String, String> = emptyMap(),
    val request: Req = Req(),
    val path: String = "",
    val replace: List<String> = emptyList(),
)

/** A capability and the type that grants it. */
enum class Cap(val key: String, val type: String, val label: String) {
    SEARCH("search", Manifest.T_SRC, "Search"),
    HOME("home", Manifest.T_SRC, "Home"),
    RECOMMEND("recommend", Manifest.T_SRC, "Recommendations"),
    PLAYLISTS("playlists", Manifest.T_SRC, "Playlists"),
    OPEN("open", Manifest.T_SRC, "Open collections"),
    STREAM("resolve", Manifest.T_FNT, "Streams"),
    LYRICS("lyrics", Manifest.T_FNT, "Lyrics"),
    ARTWORK("artwork", Manifest.T_FNT, "Covers"),
    EVENTS("onEvent", Manifest.T_EVT, "Events"),
}

// ---------------------------------------------------------------- JSON helpers

/** Text of a JSON value the way meofishes' toString does it (numbers without ".0", objects as JSON). */
fun JsonElement?.text(): String = when (this) {
    null, JsonNull -> ""
    is JsonPrimitive -> if (isString) content else content.let { c ->
        c.toDoubleOrNull()?.let { d -> if (d == Math.floor(d) && !d.isInfinite() && kotlin.math.abs(d) < 1e15) d.toLong().toString() else c } ?: c
    }
    else -> toString()
}

fun JsonElement?.obj(): JsonObject? = this as? JsonObject
fun JsonElement?.arr(): JsonArray? = this as? JsonArray
operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)

private val pathTok = Regex("""[^.\[\]]+|\[(\d+)]""")

/** Walk "a.b[0].c" ("$" = root). Several paths joined with "||" are tried in order; 'x' is a literal. */
fun lookup(root: JsonElement?, path: String): JsonElement? {
    for (alt in path.split("||")) {
        val v = lookupOne(root, alt.trim())
        if (v != null && v != JsonNull && !(v is JsonPrimitive && v.isString && v.content.isEmpty())) return v
    }
    return null
}

private fun lookupOne(root: JsonElement?, path0: String): JsonElement? {
    if (path0.isEmpty() || path0 == "$") return root
    val path = path0.removePrefix("$").removePrefix(".")
    if (path.length >= 2 && path.startsWith("'") && path.endsWith("'")) return JsonPrimitive(path.trim('\''))
    var cur = root
    for (m in pathTok.findAll(path)) {
        if (cur == null) return null
        val idx = m.groupValues[1]
        cur = if (idx.isNotEmpty()) (cur as? JsonArray)?.getOrNull(idx.toInt())
        else when (cur) {
            is JsonObject -> cur[m.value]
            is JsonArray -> m.value.toIntOrNull()?.let { cur.getOrNull(it) }
            else -> null
        }
    }
    return cur
}

private val tmplRe = Regex("""\{\{\s*([^}|]+?)\s*(?:\|\s*([a-z]+)\s*)?\}\}""")

/** Go-compatible query escaping (url.QueryEscape). */
fun queryEscape(s: String): String =
    java.net.URLEncoder.encode(s, "UTF-8").replace("*", "%2A").replace("%7E", "~")

/** Expand {{path}} / {{path|filter}} (url, raw, json, lower, upper). In URLs values are escaped. */
fun render(tmpl: String, vars: JsonElement, escapeUrl: Boolean): String = tmplRe.replace(tmpl) { m ->
    val v = lookup(vars, m.groupValues[1])
    var s = v.text()
    when (m.groupValues[2]) {
        "url" -> return@replace queryEscape(s)
        "raw" -> return@replace s
        "json" -> return@replace (v ?: JsonNull).toString()
        "lower" -> s = s.lowercase()
        "upper" -> s = s.uppercase()
    }
    if (escapeUrl) queryEscape(s).replace("+", "%20") else s
}

/** Convert plain Kotlin values (maps, lists, numbers…) to JSON. */
fun toJson(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is JsonElement -> v
    is String -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is com.ykwim.data.Song -> Tracks.toJson(v)
    is Map<*, *> -> JsonObject(v.entries.associate { (k, x) -> k.toString() to toJson(x) })
    is Iterable<*> -> JsonArray(v.map { toJson(it) })
    is Array<*> -> JsonArray(v.map { toJson(it) })
    else -> JsonPrimitive(v.toString())
}
