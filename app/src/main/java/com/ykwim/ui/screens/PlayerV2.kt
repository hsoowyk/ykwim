package com.ykwim.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.LocalStore
import com.ykwim.data.Song
import com.ykwim.data.formatTime
import com.ykwim.playback.PlayerConnection
import com.ykwim.playback.PlayerUi
import com.ykwim.ui.components.Cover
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.MarqueeText
import com.ykwim.ui.components.Motion
import com.ykwim.ui.components.SnakeWaves
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.components.rememberCoverTint
import com.ykwim.ui.theme.Brand
import com.ykwim.ui.theme.BrandDeep
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.launch

/**
 * The design v2 player: a plain dark page, the cover as a spinning disc with the title written
 * around it, the facts row (quality, output, lyrics, sound, like), title, artist and album,
 * and the orange deck with the waves and the controls.
 */
@Composable
fun CoverDiscPlayerScreen(ui: PlayerUi, motion: Motion, onClose: () -> Unit, onOpenMore: () -> Unit, onOpenLyrics: () -> Unit, onOpenQueue: () -> Unit, onOpenSound: () -> Unit = onOpenMore) {
    val c = Yk.colors
    val song = ui.current ?: return
    val tint by rememberCoverTint(song.thumb)
    val density = LocalDensity.current
    var dragY by remember { mutableFloatStateOf(0f) }
    val settle by animateFloatAsState(dragY, spring(dampingRatio = 0.8f), label = "drag")

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = settle.coerceAtLeast(0f) }
            .background(c.playerBg)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { if (dragY > 160 * density.density) onClose(); dragY = 0f },
                    onDragCancel = { dragY = 0f },
                ) { _, d -> dragY = (dragY + d).coerceAtLeast(0f) }
            }
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val disc = minOf(maxWidth - 64.dp, maxHeight * 0.4f)
            Column(Modifier.fillMaxSize()) {
                // Grab handle: tap or pull down to shrink back to the mini player.
                Box(Modifier.fillMaxWidth().height(36.dp).press(scaleTo = 1f, onClick = onClose), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(72.dp, 5.dp).clip(CircleShape).background(c.text.copy(alpha = 0.75f)))
                }
                Spacer(Modifier.weight(0.5f))
                CoverDisc(song, tint.primary, motion, disc, Modifier.align(Alignment.CenterHorizontally), onOpenLyrics)
                Spacer(Modifier.weight(0.6f))
                Meta(song, onOpenLyrics, onOpenSound, Modifier.padding(horizontal = 24.dp))
                Spacer(Modifier.weight(0.5f))
                Deck(ui, motion, onOpenMore, onOpenQueue, Modifier.padding(horizontal = 22.dp))
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/** The cover as a record: darkened ring with the title around it, a hole in the middle, a soft glow behind. */
@Composable
private fun CoverDisc(song: Song, glow: Color, motion: Motion, size: Dp, modifier: Modifier, onLyrics: () -> Unit) {
    val ctx = LocalContext.current
    val c = Yk.colors
    val arc = remember(song.id) { (song.title + " · " + song.artist + " · ").uppercase() }
    val face = remember {
        runCatching { androidx.core.content.res.ResourcesCompat.getFont(ctx, com.ykwim.R.font.bricolage) }.getOrNull()
    }
    var swipe by remember { mutableFloatStateOf(0f) }
    Box(
        modifier.size(size + 80.dp)
            .drawBehind {
                // Cover-coloured glow, a radial gradient (no blur pass).
                drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.38f), glow.copy(alpha = 0f)), center, this.size.minDimension / 2), this.size.minDimension / 2)
            }
            .pointerInput(Unit) {
                // Swipe the disc sideways: lyrics.
                detectHorizontalDragGestures(onDragEnd = { if (kotlin.math.abs(swipe) > 80 * density) onLyrics(); swipe = 0f }, onDragCancel = { swipe = 0f }) { _, a -> swipe += a }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size)
                .graphicsLayer { rotationZ = motion.rotation; translationX = swipe / 4f; shadowElevation = 36f; shape = CircleShape; clip = true },
            contentAlignment = Alignment.Center,
        ) {
            Cover(song.thumb, CircleShape, size)
            Box(
                Modifier.fillMaxSize().drawWithCache {
                    val r = this.size.minDimension / 2
                    // The ring the title sits on (33 %–49 % of the width, like the mockup).
                    val ringIn = r * 0.664f
                    val ringOut = r * 0.984f
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE
                        typeface = face
                        runCatching { fontVariationSettings = "'wght' 800" }
                        textSize = r * 2 * 0.0886f
                        letterSpacing = 0.05f
                    }
                    val baseR = r * 0.811f
                    val circumference = (2 * Math.PI * baseR).toFloat()
                    // Fill the whole circle: repeat short titles, shrink long ones.
                    var text = arc
                    val w = paint.measureText(text)
                    if (w > circumference) paint.textSize *= circumference / w * 0.98f
                    else {
                        val k = (circumference / w).toInt().coerceAtLeast(1)
                        text = arc.repeat(k)
                        val scale = (circumference / (w * k)).coerceAtMost(1.25f) * 0.985f
                        paint.textSize *= scale
                    }
                    val path = android.graphics.Path().apply { addCircle(r, r, baseR, android.graphics.Path.Direction.CW) }
                    onDrawBehind {
                        drawCircle(Color.Black.copy(alpha = 0.42f), radius = (ringIn + ringOut) / 2, style = Stroke(ringOut - ringIn))
                        drawIntoCanvas { it.nativeCanvas.drawTextOnPath(text, path, 0f, 0f, paint) }
                    }
                }
            )
            Box(Modifier.size(size * 0.063f).clip(CircleShape).background(c.playerBg).border(3.dp, Color.White.copy(alpha = 0.15f), CircleShape))
        }
    }
}

/** Facts row, title, artist (tap → artist page) and album. */
@Composable
private fun Meta(song: Song, onLyrics: () -> Unit, onSound: () -> Unit, modifier: Modifier) {
    val c = Yk.colors
    val ctx = LocalContext.current
    val view = LocalView.current
    val favorites by LocalStore.favorites.collectAsState()
    val liked = favorites.any { it.id == song.id }
    val fmt by com.ykwim.playback.NowFormat.info.collectAsState()
    val output by produceState<String?>(null, song.id) { value = bluetoothOutput(ctx) }
    var pickArtist by remember(song.id) { mutableStateOf(false) }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Only what the decoder really reports; nothing when it doesn't know yet.
            fmt?.let { f ->
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(Brush.verticalGradient(listOf(Color(0xFF636363), Color(0xFF262626))))
                        .press(scaleTo = 0.95f) { com.ykwim.ui.Nav.open("sound-path") }.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (f.lossless) Color(0xFFC6A6FF) else Brand))
                    Spacer(Modifier.width(6.dp))
                    Txt(f.detail, size = 11.sp, weight = FontWeight.Bold)
                }
            }
            output?.let { name ->
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.12f)).press(scaleTo = 0.95f) { openOutputSwitcher(ctx) }.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(YkIcons.cast, c.text, size = 13.dp)
                    Spacer(Modifier.width(5.dp))
                    Txt(name, size = 11.sp, weight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.weight(1f))
            IconBtn(YkIcons.lyrics, "Lyrics", c.text, onLyrics)
            IconBtn(YkIcons.tune, "Sound", c.text, onSound)
            IconBtn(if (liked) YkIcons.heartFilled else YkIcons.heart, if (liked) "Liked" else "Like", if (liked) Color(0xFFFF7A5C) else c.text) {
                LocalStore.toggleFavorite(song)
                if (com.ykwim.data.Account.signedIn) com.ykwim.data.Repo.like(song, LocalStore.isFavorite(song.id))
                if (com.ykwim.data.Prefs.haptics.value) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                if (LocalStore.isFavorite(song.id)) com.ykwim.ui.components.Sounds.chime()
            }
        }
        Spacer(Modifier.height(8.dp))
        MarqueeText(song.title, 30.sp, Modifier.fillMaxWidth(), weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display)
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            val artists = remember(song.artist) { splitArtists(song.artist) }
            Box(Modifier.weight(1f)) {
                androidx.compose.foundation.text.BasicText(
                    song.artist,
                    Modifier.press(scaleTo = 0.97f) { if (artists.size > 1) pickArtist = true else openArtist(ctx, artists.firstOrNull() ?: song.artist) },
                    style = TextStyle(color = c.text, fontSize = 19.sp, fontFamily = com.ykwim.ui.theme.Body, fontWeight = FontWeight.Normal, textDecoration = TextDecoration.Underline),
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            if (song.album.isNotBlank()) {
                Spacer(Modifier.width(12.dp))
                Txt(song.album, size = 16.sp, weight = FontWeight.Normal, color = c.text.copy(alpha = 0.85f), modifier = Modifier.weight(0.8f, fill = false))
            }
        }
        if (pickArtist) {
            // Several artists: pick one.
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                splitArtists(song.artist).forEach { a -> com.ykwim.ui.components.Chip(a, icon = YkIcons.artist) { pickArtist = false; openArtist(ctx, a) } }
            }
        }
    }
}

/** The orange deck: the same waves as always (they don't react to effects), times, controls. */
@Composable
private fun Deck(ui: PlayerUi, motion: Motion, onMore: () -> Unit, onQueue: () -> Unit, modifier: Modifier) {
    val c = Yk.colors
    val durMs = ui.durationMs.coerceAtLeast(1)
    val clock = com.ykwim.ui.components.rememberClock(periodMs = 250)
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFrac by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    fun frac(): Float { clock.ms; return if (scrubbing) scrubFrac else (PlayerConnection.positionMs.toFloat() / durMs).coerceIn(0f, 1f) }
    val shape = RoundedCornerShape(34.dp)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.verticalGradient(listOf(Brand.copy(alpha = 0.12f), BrandDeep.copy(alpha = 0.85f))))
            .border(2.dp, BrandDeep, shape)
            .padding(bottom = 10.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().padding(top = 14.dp).height(44.dp)
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(Unit) { detectTapGestures { o -> PlayerConnection.seekTo((o.x / widthPx * durMs).toLong()) } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> scrubbing = true; scrubFrac = (o.x / widthPx).coerceIn(0f, 1f) },
                        onDragEnd = { PlayerConnection.seekTo((scrubFrac * durMs).toLong()); scrubbing = false },
                        onDragCancel = { scrubbing = false },
                    ) { ch, _ -> scrubFrac = (ch.position.x / widthPx).coerceIn(0f, 1f) }
                }
        ) {
            SnakeWaves(motion, progress = { frac() }, played = listOf(Color(0xFFFFD0C4), Color(0xFFFFB3A0), Color.White), rest = Color.White.copy(alpha = 0.35f), modifier = Modifier.fillMaxSize())
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            val sec by remember { derivedStateOf { (if (scrubbing) (scrubFrac * durMs).toLong() else clock.ms) / 1000 } }
            Txt(sec.formatTime(), size = 11.sp, weight = FontWeight.SemiBold, color = c.text.copy(alpha = 0.8f))
            Spacer(Modifier.weight(1f))
            Txt("-" + ((durMs / 1000) - sec).coerceAtLeast(0).formatTime(), size = 11.sp, weight = FontWeight.SemiBold, color = c.text.copy(alpha = 0.8f))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { IconBtn(YkIcons.up, "Queue", c.text, onQueue) }
            Row(
                Modifier.height(68.dp).clip(CircleShape).background(Brand).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconBtn(YkIcons.prev, "Previous", Color.White) { PlayerConnection.previous() }
                Box(
                    Modifier.size(58.dp).clip(CircleShape).background(BrandDeep).press(scaleTo = 0.86f) { com.ykwim.ui.components.Sounds.pop(); PlayerConnection.toggle() },
                    contentAlignment = Alignment.Center,
                ) { Icon(if (ui.playing) YkIcons.pause else YkIcons.play, Color.White, size = 26.dp, contentDescription = if (ui.playing) "Pause" else "Play") }
                IconBtn(YkIcons.next, "Next", Color.White) { PlayerConnection.next() }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                // A dot when something is switched on in there (shuffle, repeat, sleep timer).
                val sleeping by com.ykwim.playback.SleepTimer.endsAt.collectAsState()
                val busy = ui.shuffle || ui.repeat != androidx.media3.common.Player.REPEAT_MODE_OFF || sleeping > 0
                Box {
                    IconBtn(YkIcons.more, "Player actions", c.text, onMore)
                    if (busy) Box(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 4.dp).size(7.dp).clip(CircleShape).background(Color(0xFFFFB3A0)))
                }
            }
        }
    }
}

@Composable
private fun IconBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).press(scaleTo = 0.85f, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, tint, size = 24.dp, contentDescription = label)
    }
}

private val artistSep = Regex("""\s*(?:,|&| x | feat\.? | ft\.? | featuring | with )\s*""", RegexOption.IGNORE_CASE)
private fun splitArtists(s: String) = s.split(artistSep).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

/** Finds the artist by name and opens their page (the player closes on its own). */
private fun openArtist(ctx: android.content.Context, name: String) {
    kotlinx.coroutines.MainScope().launch {
        val a = runCatching { com.ykwim.data.Repo.findArtist(name) }.getOrNull()
        if (a != null) com.ykwim.ui.Nav.open(com.ykwim.ui.Page.ArtistP(a))
        else android.widget.Toast.makeText(ctx, "Couldn't find $name", android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** Name of the Bluetooth headphones playing right now, if any. */
private fun bluetoothOutput(ctx: android.content.Context): String? = runCatching {
    val am = ctx.getSystemService(android.media.AudioManager::class.java)
    am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
        it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || (android.os.Build.VERSION.SDK_INT >= 31 && it.type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET)
    }?.productName?.toString()?.takeIf { it.isNotBlank() }
}.getOrNull()

/** Sound path (tap the quality chip): where the audio comes from and everything it goes through. */
@Composable
fun SoundPathScreen(ctx: com.ykwim.ui.RouteCtx) {
    val c = Yk.colors
    val context = LocalContext.current
    val ui by PlayerConnection.ui.collectAsState()
    val song = ui.current
    val fmt by com.ykwim.playback.NowFormat.info.collectAsState()
    val p = com.ykwim.data.Prefs
    val output = remember(song?.id) { bluetoothOutput(context) ?: "This phone" }
    val source = song?.let { com.ykwim.plugins.Tracks.parse(it.id)?.first?.let { id -> com.ykwim.plugins.Plugins.find0(id)?.name } } ?: "—"
    val effects = buildList {
        if (p.eqOn.value) add("Equalizer")
        if (p.preampDb.value != 0f) add("Preamp %+.1f dB".format(p.preampDb.value))
        if (p.bassBoost.value > 0f) add("Bass boost ${(p.bassBoost.value * 100).toInt()}%")
        if (p.reverb.value > 0f) add("Reverb")
        if (p.normalize.value) add("Loudness normalization")
        if (p.speed.value != 1f) add("Speed %.2fx".format(p.speed.value))
        if (p.pitch.value != 1f) add("Pitch %.2fx".format(p.pitch.value))
        if (p.mono.value) add("Mono")
        if (p.balance.value != 0f) add("Balance")
        if (p.crossfeed.value) add("Crossfeed")
        if (p.skipSilence.value) add("Skip silence")
    }
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = ctx.bottomPad),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item { Header("sound path", ctx.back) }
        val steps = listOf(
            Triple(YkIcons.plugin, "Source", source),
            Triple(YkIcons.wave, "Stream", fmt?.detail ?: "Waiting for the decoder…"),
            Triple(YkIcons.tune, "Effects", if (effects.isEmpty()) "None: bit-perfect up to Android's mixer" else effects.joinToString(" · ")),
            Triple(YkIcons.cast, "Output", output),
        )
        steps.forEachIndexed { i, (icon, title, text) ->
            item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Brand.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) { Icon(icon, Brand, size = 20.dp) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(title, size = 15.sp, weight = FontWeight.Bold)
                        Txt(text, size = 12.5.sp, weight = FontWeight.Normal, color = c.text.copy(alpha = 0.75f), maxLines = 4)
                    }
                }
            }
            if (i < steps.lastIndex) item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Icon(YkIcons.down, c.muted, size = 16.dp) } }
        }
        item {
            Txt("Quality shows only what the decoder reports. Lossless needs a lossless source (a plugin that serves FLAC or ALAC).",
                size = 12.sp, weight = FontWeight.Normal, color = c.muted, maxLines = 4, modifier = Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp))
        }
    }
}
