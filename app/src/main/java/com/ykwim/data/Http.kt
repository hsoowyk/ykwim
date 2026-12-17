package com.ykwim.data

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.util.concurrent.TimeUnit

object Http {
    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(NetLog)
            .build()
    }
}

/** Bridges NewPipe Extractor's HTTP calls to the shared OkHttp client. */
object NewPipeDownloader : Downloader() {
    override fun execute(request: Request): Response {
        val body = request.dataToSend()?.toRequestBody()
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), body)
            .header("User-Agent", Http.USER_AGENT)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        Http.client.newCall(builder.build()).execute().use { res ->
            if (res.code == 429) throw ReCaptchaException("reCaptcha challenge requested", request.url())
            return Response(
                res.code,
                res.message,
                res.headers.toMultimap(),
                res.body.string(),
                res.request.url.toString(),
            )
        }
    }
}

/** Logs every request: method, host + path (no query, so no tokens), status, time and size. */
object NetLog : okhttp3.Interceptor {
    override fun intercept(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
        val req = chain.request()
        val where = req.url.host + req.url.encodedPath.take(80)
        val start = System.nanoTime()
        return try {
            chain.proceed(req).also { res ->
                val ms = (System.nanoTime() - start) / 1_000_000
                val size = res.body.contentLength().let { if (it >= 0) " · ${it / 1024} KB" else "" }
                val msg = "${req.method} $where → ${res.code} · $ms ms$size"
                if (res.isSuccessful || res.code == 304) com.ykwim.util.Log.d("net", msg) else com.ykwim.util.Log.w("net", msg)
            }
        } catch (t: java.io.IOException) {
            com.ykwim.util.Log.w("net", "${req.method} $where failed after ${(System.nanoTime() - start) / 1_000_000} ms", t)
            throw t
        }
    }
}
