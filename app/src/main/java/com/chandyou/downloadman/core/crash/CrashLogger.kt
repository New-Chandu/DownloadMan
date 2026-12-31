package com.chandyou.downloadman.core.crash

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashLogger {
    private const val PREFS_NAME = "downloadman_crash"
    private const val KEY_PENDING_REPORT = "pending_crash_report"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(appContext, previous))
    }

    fun getPendingCrashReport(context: Context): String? =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PENDING_REPORT, null)
            ?.takeIf { it.isNotBlank() }

    fun clearPendingCrashReport(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit { remove(KEY_PENDING_REPORT) }
    }

    fun saveCrashReport(context: Context, report: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) { putString(KEY_PENDING_REPORT, report) }
    }

    private val SENSITIVE_QUERY_REGEX = Regex("([?&](?:token|key|api_key|apikey|auth|authorization|sig|signature|cookie|password|secret|access_token)=)[^&\\s]+", RegexOption.IGNORE_CASE)
    private val BEARER_REGEX = Regex("(Bearer\\s+)[A-Za-z0-9._~+/=-]+", RegexOption.IGNORE_CASE)

    fun redactSensitive(raw: String): String =
        raw.replace(SENSITIVE_QUERY_REGEX, "$1[REDACTED]")
            .replace(BEARER_REGEX, "$1[REDACTED]")

    fun formatCrashReport(
        appVersion: String,
        androidRelease: String,
        sdkInt: Int,
        deviceModel: String,
        threadName: String,
        timestampMs: Long,
        stackTrace: String
    ): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date(timestampMs))
        return buildString {
            appendLine("DownloadMan Crash Report")
            appendLine("App version: $appVersion")
            appendLine("Android: $androidRelease (API $sdkInt)")
            appendLine("Device: $deviceModel")
            appendLine("Thread: $threadName")
            appendLine("Time: $time")
            appendLine()
            append(redactSensitive(stackTrace.trimEnd()))
        }
    }

    private class Handler(
        private val appContext: Context,
        private val previous: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            runCatching {
                val pkgInfo = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
                val version = pkgInfo.versionName ?: "unknown"
                val report = formatCrashReport(
                    appVersion = version,
                    androidRelease = Build.VERSION.RELEASE ?: "unknown",
                    sdkInt = Build.VERSION.SDK_INT,
                    deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                    threadName = thread.name,
                    timestampMs = System.currentTimeMillis(),
                    stackTrace = Log.getStackTraceString(throwable)
                )
                saveCrashReport(appContext, report)
                Log.e("CRASH", "Uncaught exception on ${thread.name}", throwable)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
