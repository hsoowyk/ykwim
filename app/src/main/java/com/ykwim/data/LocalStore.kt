package com.ykwim.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json

/** Tiny on-device store: listening history and ykwim-only favorites. */
object LocalStore {
    private lateinit var prefs: SharedPreferences
    private val json = Json { ignoreUnknownKeys = true }

    private val _history = MutableStateFlow<List<Song>>(emptyList())
    val history: StateFlow<List<Song>> = _history
    private val _favorites = MutableStateFlow<List<Song>>(emptyList())
    val favorites: StateFlow<List<Song>> = _favorites

    fun init(context: Context) {
        prefs = context.getSharedPreferences("ykwim", Context.MODE_PRIVATE)
        _history.value = read("history")
        _favorites.value = read("favorites")
    }

    fun addToHistory(song: Song) {
        val list = (listOf(song) + _history.value.filterNot { it.id == song.id }).take(40)
        _history.value = list
        write("history", list)
    }

    fun isFavorite(id: String) = _favorites.value.any { it.id == id }

    fun toggleFavorite(song: Song) {
        val list = if (isFavorite(song.id)) _favorites.value.filterNot { it.id == song.id }
        else listOf(song) + _favorites.value
        _favorites.value = list
        write("favorites", list)
        com.ykwim.plugins.Plugins.emit("track.like", mapOf("track" to song, "liked" to isFavorite(song.id)))
    }

    fun clearHistory() { _history.value = emptyList(); write("history", emptyList()) }

    fun restore(history: List<Song>, favorites: List<Song>) {
        _history.value = history; write("history", history)
        _favorites.value = favorites; write("favorites", favorites)
    }

    /** Adds songs from another app without dropping what is already here. */
    fun merge(history: List<Song>, favorites: List<Song>) {
        val h = (_history.value + history).distinctBy { it.id }.take(40)
        val f = (_favorites.value + favorites).distinctBy { it.id }
        restore(h, f)
    }

    private fun read(key: String): List<Song> =
        prefs.getString(key, null)?.let { runCatching { json.decodeFromString<List<Song>>(it) }.getOrNull() }.orEmpty()

    private fun write(key: String, list: List<Song>) {
        prefs.edit().putString(key, json.encodeToString(list)).apply()
    }
}
