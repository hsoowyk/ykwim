package com.ykwim.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** One JSON file with settings, favorites, history, playlists and listening stats. */
object Backup {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    suspend fun write(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val root = buildJsonObject {
            put("app", "ykwim"); put("version", 1)
            put("prefs", JsonObject(Prefs.export().mapValues { (_, v) ->
                when (v) { is Boolean -> JsonPrimitive(v); is Number -> JsonPrimitive(v); null -> JsonNull; else -> JsonPrimitive(v.toString()) }
            }))
            put("favorites", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(Song.serializer()), LocalStore.favorites.value))
            put("history", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(Song.serializer()), LocalStore.history.value))
            // Stats, playlists, hidden songs, blocked artists, per-song memory.
            put("brain", json.parseToJsonElement(Brain.export()))
        }
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.encodeToString(JsonElement.serializer(), root).toByteArray()) }
    }

    suspend fun read(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        val root = json.parseToJsonElement(text).jsonObject
        require(root["app"]?.let { (it as? JsonPrimitive)?.content } == "ykwim") { "Not a ykwim backup" }
        val prefs = root["prefs"]?.jsonObject.orEmpty().mapValues { (_, v) ->
            val p = v as? JsonPrimitive
            when {
                p == null || v is JsonNull -> null
                p.isString -> p.content
                p.booleanOrNull != null -> p.booleanOrNull
                else -> p.doubleOrNull
            }
        }
        val favs = root["favorites"]?.let { json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(Song.serializer()), it) }.orEmpty()
        val hist = root["history"]?.let { json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(Song.serializer()), it) }.orEmpty()
        withContext(Dispatchers.Main) {
            Prefs.import(prefs)
            LocalStore.restore(hist, favs)
            root["brain"]?.let { Brain.import(it.toString()) }
        }
    }
}
