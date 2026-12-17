package com.ykwim

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.ykwim.data.Http
import com.ykwim.data.LocalStore
import com.ykwim.data.Prefs
import com.ykwim.data.NewPipeDownloader
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.util.Locale

class App : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        com.ykwim.util.Log.init(this)
        Prefs.init(this)
        com.ykwim.data.Account.init(this)
        LocalStore.init(this)
        com.ykwim.data.Brain.init(this)
        com.ykwim.lyrics.Lyrics.init(this)
        com.ykwim.playback.Downloads.init(this)
        com.ykwim.playback.Discord.init(this)
        com.ykwim.plugins.Plugins.init(this)
        val country = Locale.getDefault().country.ifBlank { "US" }
        NewPipe.init(NewPipeDownloader, Localization("en", country), ContentCountry(country))
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { Http.client })) }
            .crossfade(220)
            .build()
}
