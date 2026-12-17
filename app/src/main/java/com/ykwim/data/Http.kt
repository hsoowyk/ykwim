package com.ykwim.data

import okhttp3.OkHttpClient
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
