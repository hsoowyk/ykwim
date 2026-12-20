package com.ykwim.plugins

import android.content.Context
import android.net.Uri
import com.ykwim.data.Http
import kotlinx.serialization.json.JsonObject
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/** A plugin offered by a catalog index.json. */
data class CatalogEntry(
    val id: String, val name: String, val version: String, val author: String, val description: String,
    val types: List<String>, val runtime: String, val url: String, val catalog: String,
    /** Pre-selected in the first-run setup. */
    val recommended: Boolean = false,
    /** Plugin ids this one takes over (see [Manifest.replaces]). */
    val replaces: List<String> = emptyList(),
    /** What it can do, for the plugin list. */
    val capabilities: List<String> = emptyList(),
)

/** What a catalog entry does, in plugin-list words (old catalogs only list types). */
val CatalogEntry.labels: List<String> get() = capabilities.mapNotNull(Cap::of).groups().ifEmpty { types }

/**
 * Installs plugins from .yk packages, zips, plugin.json URLs, single .js files and repositories.
 * Nothing ships inside the app: the first-run setup installs from a repository.
 *
 * A `.ykp` package is ykwim's own plugin file (e.g. `youtube_music.ykp`): a zip with plugin.json
 * at the root. Older `.yk.TYPE` names (`.yk.src`, `.yk.fnt`…) are the same thing and still install.
 */
object Installer {
    /**
     * ykwim's default plugin repository: the `default/` folder of the `plugins` branch. Only this
     * address is in the app; publishing a plugin there is how its update reaches every phone.
     */
    const val DEFAULT_REPO = "https://raw.githubusercontent.com/hsoowyk/ykwim/plugins/default/index.json"
    /** Older addresses of the default repository, moved to [DEFAULT_REPO] when the state loads. */
    val OLD_DEFAULT_REPOS = setOf(
        "https://raw.githubusercontent.com/hsoowyk/ykwim/plugins/index.json",
        "https://raw.githubusercontent.com/hsoowyk/ykwim/HEAD/index.json",
    )
    private const val MAX_BYTES = 40L shl 20
    private val ykName = Regex("""^[A-Za-z0-9]+(?:_[A-Za-z0-9]+)*\.(?:ykp|yk\.[a-z]+)$""")

    /** Is this a ykwim plugin package name (.ykp, or an old .yk.TYPE)? */
    fun isPackage(name: String): Boolean = ykName.matches(name.substringAfterLast('/').substringBefore('?'))

    /** Turns what the user typed into a repository index URL (GitHub repo links work too). */
    fun repoUrl(input: String): String {
        val u = input.trim().removeSuffix("/").let { if (it.startsWith("http")) it else "https://$it" }
        val gh = Regex("""^https://github\.com/([^/]+)/([^/]+?)(?:\.git)?(?:/tree/([^/]+)(/.*)?)?$""").find(u)
        if (gh != null) {
            val (owner, repo, branch, path) = gh.destructured
            return "https://raw.githubusercontent.com/$owner/$repo/${branch.ifEmpty { "HEAD" }}${path}/index.json"
        }
        return if (u.endsWith(".json")) u else "$u/index.json"
    }

    private fun fetch(url: String): ByteArray {
        val call = Http.client.newCall(Request.Builder().url(url).header("User-Agent", Plugins.userAgent).build())
        call.timeout().timeout(30, TimeUnit.SECONDS)
        call.execute().use { r ->
            require(r.isSuccessful) { "HTTP ${r.code} for ${url.substringBefore('?')}" }
            val len = r.body.contentLength()
            require(len <= MAX_BYTES) { "file too big" }
            return r.body.byteStream().use { readCapped(it) }
        }
    }

    private fun readCapped(input: java.io.InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 shl 10)
        while (true) {
            val n = input.read(buf); if (n < 0) break
            out.write(buf, 0, n)
            require(out.size() <= MAX_BYTES) { "file too big" }
        }
        return out.toByteArray()
    }

    /** Install from a URL: a .zip, a plugin.json (its script entry is fetched next to it) or a .js with a manifest header. */
    fun fromUrl(url: String): Manifest {
        val u = url.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
        return fromBytes(fetch(u), u.substringAfterLast('/').substringBefore('?'), u)
    }

    /** Install from a file the user picked (Storage Access Framework). */
    fun fromUri(context: Context, uri: Uri): Manifest {
        val bytes = context.contentResolver.openInputStream(uri)?.use { readCapped(it) } ?: error("could not open the file")
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty()
        return fromBytes(bytes, name, null)
    }

    fun fromBytes(bytes: ByteArray, name: String, sourceUrl: String?): Manifest {
        val tmp = File(Plugins.dir, ".tmp-${System.nanoTime()}").apply { mkdirs() }
        try {
            val isZip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
            val root: File
            if (isZip) {
                unzip(bytes, tmp)
                root = findRoot(tmp) ?: error("no plugin.json in the zip")
            } else {
                val text = bytes.toString(Charsets.UTF_8)
                val trimmed = text.trimStart()
                if (trimmed.startsWith("{")) {
                    val obj = Manifest.json.parseToJsonElement(trimmed) as JsonObject
                    require(obj["entries"] == null) { "this is a catalog index — add it under Catalogs instead" }
                    val m = Manifest.json.decodeFromJsonElement(Manifest.serializer(), obj)
                    File(tmp, "plugin.json").writeText(trimmed)
                    if (m.isScript && m.entry.isNotBlank()) {
                        val base = sourceUrl?.substringBeforeLast('/') ?: error("a script plugin needs its .js too: install the zip or the plugin.json URL")
                        val entry = File(tmp, m.entry).canonicalFile
                        require(entry.path.startsWith(tmp.canonicalPath)) { "bad entry path" }
                        entry.parentFile?.mkdirs()
                        entry.writeBytes(fetch("$base/${m.entry}"))
                    }
                } else {
                    // A lone script: the manifest sits in a leading /* plugin.json {…} */ comment.
                    val header = Regex("""/\*+\s*(?:@?plugin(?:\.json)?:?)?\s*(\{[\s\S]*?\})\s*\*/""").find(text)?.groupValues?.get(1)
                        ?: error("not a zip, plugin.json or a .js with a /* plugin.json {…} */ header")
                    var m = Manifest.parse(header)
                    val entry = m.entry.ifBlank { name.ifBlank { "main.js" }.substringAfterLast('/') }
                    m = m.copy(runtime = "script", entry = entry)
                    File(tmp, "plugin.json").writeText(Manifest.json.encodeToString(Manifest.serializer(), m))
                    File(tmp, entry).writeText(text)
                }
                root = tmp
            }
            val m = place(root)
            return m
        } finally {
            tmp.deleteRecursively()
        }
    }

    private fun unzip(bytes: ByteArray, into: File) {
        val base = into.canonicalPath + File.separator
        var total = 0L
        ZipInputStream(bytes.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val f = File(into, e.name).canonicalFile
                require(f.path.startsWith(base)) { "zip entry outside the folder: ${e.name}" }
                if (e.isDirectory) { f.mkdirs(); continue }
                f.parentFile?.mkdirs()
                f.outputStream().use { out ->
                    val buf = ByteArray(16 shl 10)
                    while (true) {
                        val n = z.read(buf); if (n < 0) break
                        total += n
                        require(total < 64L shl 20) { "zip too big" }
                        out.write(buf, 0, n)
                    }
                }
            }
        }
    }

    /** plugin.json at the root or inside a single subfolder. */
    private fun findRoot(dir: File): File? {
        if (File(dir, "plugin.json").isFile) return dir
        val subs = dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith("__MACOSX") }.orEmpty()
        return subs.singleOrNull()?.takeIf { File(it, "plugin.json").isFile }
    }

    /** Validate and move a plugin folder into place (replacing an older copy). */
    private fun place(root: File): Manifest {
        val m = Manifest.parse(File(root, "plugin.json").readText())
        m.validate()?.let { error(it) }
        if (m.isScript) require(File(root, m.entry).isFile) { "entry file \"${m.entry}\" is missing" }
        if (m.isDex) require(File(root, m.entry.substringBefore(' ')).isFile) { "code file \"${m.entry}\" is missing" }
        val target = File(Plugins.dir, m.id)
        Plugins.unload(m.id)
        val old = File(Plugins.dir, ".old-${m.id}")
        old.deleteRecursively()
        if (target.exists()) target.renameTo(old)
        if (!root.renameTo(target)) { root.copyRecursively(target, overwrite = true) }
        old.deleteRecursively()
        return m
    }

    // ------------------------------------------------------------ catalogs

    fun catalog(url: String): Pair<String, List<CatalogEntry>> {
        val doc = Manifest.json.parseToJsonElement(fetch(url).toString(Charsets.UTF_8))
        val base = url.substringBefore('?').substringBeforeLast('/')
        val entries = doc["entries"].arr().orEmpty().mapNotNull { e ->
            if (e["kind"].text().ifEmpty { "plugin" } != "plugin") return@mapNotNull null
            val id = e["id"].text().ifEmpty { return@mapNotNull null }
            val raw = e["url"].text()
            val bundled = e["bundled"].text()
            val link = when {
                raw.startsWith("http://") || raw.startsWith("https://") -> raw
                raw.isNotEmpty() -> "$base/${raw.removePrefix("./")}"
                bundled.isNotEmpty() -> "$base/${bundled.trimEnd('/')}/plugin.json"
                else -> return@mapNotNull null
            }
            CatalogEntry(
                id, e["name"].text().ifEmpty { id }, e["version"].text(), e["author"].text(), e["description"].text(),
                e["types"].arr()?.map { it.text() }.orEmpty(), e["runtime"].text(), link, url,
                recommended = e["recommended"].text() == "true",
                replaces = e["replaces"].arr()?.map { it.text() }.orEmpty(),
                capabilities = e["capabilities"].arr()?.map { it.text() }.orEmpty(),
            )
        }
        return doc["name"].text().ifEmpty { url.substringAfter("://").substringBefore('/') } to entries
    }

    fun fromCatalog(e: CatalogEntry): Manifest = fromUrl(e.url)
}

