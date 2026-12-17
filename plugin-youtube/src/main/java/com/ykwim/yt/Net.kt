package com.ykwim.yt

import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/** Plain HttpURLConnection: Android's is OkHttp underneath, with pooling and HTTP/2. */
object Net {
    const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    class Resp(val code: Int, val message: String, val headers: Map<String, List<String>>, val body: String, val url: String)

    fun request(method: String, url: String, headers: Map<String, List<String>>, body: ByteArray?): Resp {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 12_000; c.readTimeout = 20_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept-Encoding", "gzip")
            headers.forEach { (k, vs) -> vs.forEachIndexed { i, v -> if (i == 0) c.setRequestProperty(k, v) else c.addRequestProperty(k, v) } }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body) } }
            val code = c.responseCode
            val raw = (if (code >= 400) c.errorStream else c.inputStream) ?: return Resp(code, c.responseMessage.orEmpty(), emptyMap(), "", c.url.toString())
            val input = if (c.contentEncoding.equals("gzip", true)) GZIPInputStream(raw) else raw
            val text = input.use { it.readBytes().toString(Charsets.UTF_8) }
            val hs = c.headerFields.filterKeys { it != null }.mapKeys { it.key!! }
            return Resp(code, c.responseMessage.orEmpty(), hs, text, c.url.toString())
        } finally {
            c.disconnect()
        }
    }

    fun post(url: String, json: String, headers: Map<String, String>): Resp =
        request("POST", url, headers.mapValues { listOf(it.value) } + ("Content-Type" to listOf("application/json")), json.toByteArray())

    fun get(url: String, headers: Map<String, String> = emptyMap()): Resp = request("GET", url, headers.mapValues { listOf(it.value) }, null)
}

/** NewPipe Extractor's HTTP goes through [Net]. */
object PipeDownloader : Downloader() {
    override fun execute(request: Request): Response {
        val r = Net.request(request.httpMethod(), request.url(), request.headers(), request.dataToSend())
        if (r.code == 429) throw ReCaptchaException("reCaptcha challenge requested", request.url())
        return Response(r.code, r.message, r.headers, r.body, r.url)
    }
}
