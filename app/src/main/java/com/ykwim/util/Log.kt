package com.ykwim.util

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The app's log: a ring buffer the Logs screen reads live, mirrored to a file that survives
 * restarts, plus crash capture. Every subsystem logs here with a short tag
 * (play, stream, net, lyrics, plugin, together, ui…).
 */
object Log {
    enum class Level(val ch: Char) { D('D'), I('I'), W('W'), E('E') }
    data class Entry(val time: Long, val level: Level, val tag: String, val msg: String)

    private const val MAX = 3000
    private val buffer = ArrayDeque<Entry>(MAX)
    private val _version = MutableStateFlow(0L)
    /** Bumps on every new entry; the Logs screen watches it. */
    val version: StateFlow<Long> = _version
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "ykwim-log").apply { isDaemon = true } }
    private var file: File? = null
    private var dir: File? = null
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    fun init(context: Context) {
        dir = File(context.filesDir, "logs").apply { mkdirs() }
        file = File(dir, "ykwim.log").also { f -> if (f.length() > 1_500_000) f.renameTo(File(dir, "ykwim.old.log")) }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, err ->
            runCatching { crash(thread, err) }
            previous?.uncaughtException(thread, err)
        }
        i("app", "Started ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    }

    fun d(tag: String, msg: String) = add(Level.D, tag, msg)
    fun i(tag: String, msg: String) = add(Level.I, tag, msg)
    fun w(tag: String, msg: String, t: Throwable? = null) = add(Level.W, tag, if (t == null) msg else "$msg: ${t.short()}")
    fun e(tag: String, msg: String, t: Throwable? = null) = add(Level.E, tag, if (t == null) msg else "$msg: ${t.short()}\n${t.stack(12)}")

    /** Measure a block and log how long it took (and whether it failed). */
    inline fun <T> timed(tag: String, what: String, block: () -> T): T {
        val start = System.nanoTime()
        return try {
            block().also { i(tag, "$what · ${(System.nanoTime() - start) / 1_000_000} ms") }
        } catch (t: Throwable) {
            w(tag, "$what failed after ${(System.nanoTime() - start) / 1_000_000} ms", t)
            throw t
        }
    }

    fun entries(): List<Entry> = synchronized(buffer) { buffer.toList() }

    fun format(e: Entry) = "${fmt.format(Date(e.time))} ${e.level.ch} ${e.tag.padEnd(8)} ${e.msg}"

    fun text(last: Int = MAX): String = entries().takeLast(last).joinToString("\n") { format(it) }

    fun clear() { synchronized(buffer) { buffer.clear() }; _version.value++; writer.execute { runCatching { file?.writeText("") } } }

    /** Crash reports from previous runs, newest first. */
    fun crashes(): List<File> = dir?.listFiles { f -> f.name.startsWith("crash-") }?.sortedByDescending { it.name }.orEmpty()

    fun dismissCrashes() { crashes().forEach { it.renameTo(File(it.parentFile, "seen-" + it.name)) } }

    private fun add(level: Level, tag: String, msg: String) {
        val e = Entry(System.currentTimeMillis(), level, tag, msg)
        synchronized(buffer) {
            if (buffer.size >= MAX) buffer.removeFirst()
            buffer.addLast(e)
        }
        _version.value++
        val line = format(e)
        android.util.Log.println(
            when (level) { Level.D -> android.util.Log.DEBUG; Level.I -> android.util.Log.INFO; Level.W -> android.util.Log.WARN; Level.E -> android.util.Log.ERROR },
            "ykwim/$tag", msg,
        )
        writer.execute { runCatching { file?.appendText(line + "\n") } }
    }

    private fun crash(thread: Thread, err: Throwable) {
        val report = buildString {
            appendLine("ykwim crash · ${fmt.format(Date())} · thread ${thread.name}")
            appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine()
            appendLine(err.stack(80))
            appendLine()
            appendLine("---- last log lines ----")
            appendLine(text(300))
        }
        File(dir, "crash-${System.currentTimeMillis()}.txt").writeText(report)
        file?.appendText("CRASH ${err.short()}\n")
    }

    private fun Throwable.short() = "${javaClass.simpleName}: ${message ?: ""}".take(400)
    private fun Throwable.stack(lines: Int): String {
        val sw = StringWriter(); printStackTrace(PrintWriter(sw))
        return sw.toString().lineSequence().take(lines).joinToString("\n")
    }
}
