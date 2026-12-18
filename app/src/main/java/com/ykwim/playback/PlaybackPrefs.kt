package com.ykwim.playback

import com.ykwim.data.Prefs

/** Settings for queues, radio, sleep, pause rules, data use and downloads. */
object PlaybackPrefs {
    // Queues & song menu
    val insertInOrder = Prefs.pref("playback.insertInOrder", true)   // several "Play next" keep their order
    val multiQueue = Prefs.pref("playback.multiQueue", true)         // a new album/playlist starts a new queue
    // Shuffle (ShuffleModes.MODES)
    val shuffleMode = Prefs.pref("playback.shuffleMode", 0)
    // Content filters (radio, autoplay, Co-DJ, the new radios; never the album you picked)
    val noCovers = Prefs.pref("playback.noCovers", false)
    val noRemixes = Prefs.pref("playback.noRemixes", false)
    val noLive = Prefs.pref("playback.noLive", false)
    val explicitMode = Prefs.pref("playback.explicitMode", 0)        // 0 any, 1 clean only, 2 explicit only
    // Co-DJ (CoDj.MODES)
    val coDj = Prefs.pref("playback.coDj", 0)
    // Sleep
    val shakeToExtend = Prefs.pref("playback.shake", false)
    val bedtimeAt = Prefs.pref("playback.bedtimeAt", -1)             // minutes after midnight, -1 off
    val bedtimeTimer = Prefs.pref("playback.bedtimeTimer", 30)       // sleep timer minutes it starts
    // Pause rules
    val pauseOnUnplug = Prefs.pref("playback.pauseOnUnplug", true)
    val audioFocus = Prefs.pref("playback.audioFocus", true)          // pause on calls, duck on notifications
    val pauseAtZero = Prefs.pref("playback.pauseAtZero", false)
    val resumeOnConnect = Prefs.pref("playback.resumeOnConnect", false)
    // SponsorBlock: "category=skip|ask|mark,…" (missing = skip)
    val sbActions = Prefs.pref("playback.sbActions", "")
    // Data use
    val wifiQuality = Prefs.pref("playback.wifiQuality", "high")      // high | normal | low
    val mobileQuality = Prefs.pref("playback.mobileQuality", "normal")
    val dataSaver = Prefs.pref("playback.dataSaver", false)
    val codec = Prefs.pref("playback.codec", "auto")                  // auto | opus | aac
    val lossless = Prefs.pref("playback.lossless", false)
    val precacheNext = Prefs.pref("playback.precacheNext", 0)         // songs ahead kept in the cache
    val precacheOnMobile = Prefs.pref("playback.precacheMobile", false)
    // Downloads
    val dlQuality = Prefs.pref("playback.dlQuality", "high")          // high | normal | low
    val dlWifiOnly = Prefs.pref("playback.dlWifiOnly", false)
    val dlAutoLiked = Prefs.pref("playback.dlAutoLiked", false)
    val dlSmartGb = Prefs.pref("playback.dlSmartGb", 0f)              // 0 = smart downloads off
}
