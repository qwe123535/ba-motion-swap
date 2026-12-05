package com.qwe123535.bamotionswap

import android.app.Application
import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes crash reports and diagnostics next to the app's external files so they can be inspected
 * without adb: /sdcard/Android/data/<package>/files/logs/
 */
object Diagnostics {
    private var appContext: Context? = null

    fun install(context: Context) {
        appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                write("crash", "thread=${thread.name}\n" + stackTrace(throwable))
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun log(tag: String, message: String) {
        try {
            write("app", "[$tag] $message")
        } catch (_: Throwable) {
        }
    }

    fun logsDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(base, "logs")
        dir.mkdirs()
        return dir
    }

    private fun write(kind: String, text: String) {
        val ctx = appContext ?: return
        val dir = logsDir(ctx)
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "$kind-$stamp.txt")
        val header = buildString {
            append("time=").append(Date()).append('\n')
            append("device=").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" android=").append(Build.VERSION.RELEASE)
                .append(" sdk=").append(Build.VERSION.SDK_INT).append('\n')
        }
        file.writeText(header + text)
        // keep the log directory small
        val all = dir.listFiles()?.sortedByDescending { it.name } ?: return
        all.drop(20).forEach { it.delete() }
    }

    fun stackTrace(t: Throwable): String {
        val sw = StringWriter()
        PrintWriter(sw).use { t.printStackTrace(it) }
        return sw.toString()
    }

    fun readLatest(context: Context): String {
        val dir = logsDir(context)
        val files = dir.listFiles()?.sortedByDescending { it.name } ?: return "没有日志"
        return files.take(3).joinToString("\n\n=====\n\n") { "${it.name}\n${it.readText()}" }
    }
}

class BAApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Diagnostics.install(this)
        Diagnostics.log("app", "onCreate")
    }
}
