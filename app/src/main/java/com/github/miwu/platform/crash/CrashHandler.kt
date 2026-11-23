package com.github.miwu.platform.crash

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import miwu.dispatchers.IoDispatcher
import com.github.miwu.domain.repository.CrashLogRepository
import com.github.miwu.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.io.IOException
import java.io.PrintWriter
import java.lang.reflect.InvocationTargetException
import org.koin.core.annotation.Provided
import org.koin.core.annotation.Singleton

@Singleton
class CrashHandler(
    @Provided context: Context,
    private val settingsRepository: SettingsRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : Thread.UncaughtExceptionHandler, CrashLogRepository {
    private val appContext = context.applicationContext
    private var defaultHandler: Thread.UncaughtExceptionHandler? = null

    override val path: String by lazy {
        val root = appContext.getExternalFilesDir(null) ?: appContext.filesDir
        root.resolve(CRASH_DIRECTORY).path + File.separator
    }

    fun install() {
        if (Thread.getDefaultUncaughtExceptionHandler() === this) return
        defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(this)
    }

    override suspend fun readLatest(): String = withContext(ioDispatcher) {
        try {
            File(path)
                .listFiles { file -> file.isFile && file.extension == LOG_EXTENSION }
                ?.maxByOrNull(File::lastModified)
                ?.readText()
                .orEmpty()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            ""
        }
    }

    override fun uncaughtException(thread: Thread, error: Throwable) {
        val saved = runCatching {
            settingsRepository.hasPendingCrash = true
            dumpException(error)
        }.isSuccess
        if (!saved) {
            defaultHandler
                ?.takeUnless { it === this }
                ?.let { handler -> runCatching { handler.uncaughtException(thread, error) } }
        }
        Process.killProcess(Process.myPid())
    }

    @SuppressLint("SimpleDateFormat")
    @Throws(IOException::class)
    private fun dumpException(error: Throwable) {
        val directory = File(path).apply { mkdirs() }
        val file = directory.resolve("${System.currentTimeMillis()}.$LOG_EXTENSION")
        PrintWriter(BufferedWriter(FileWriter(file))).use { writer ->
            writer.println(error::class.java.name)
            writer.println("----------------")
            dumpPhoneInfo(writer)
            writer.println("----------------")
            error.printStackTrace(writer)
            if (error is InvocationTargetException) {
                writer.println("----------------")
                error.cause?.printStackTrace(writer)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun dumpPhoneInfo(writer: PrintWriter) {
        val packageInfo = appContext.packageManager.getPackageInfo(
            appContext.packageName,
            PackageManager.GET_ACTIVITIES,
        )
        writer.apply {
            println("App Version: ${packageInfo.versionName}_${packageInfo.versionCode}")
            println("OS Version: ${Build.VERSION.RELEASE}_${Build.VERSION.SDK_INT}")
            println("Vendor: ${Build.MANUFACTURER}")
            println("Model: ${Build.MODEL}")
            println("CPU ABI: ${Build.SUPPORTED_ABIS.contentToString()}")
        }
    }

    private companion object {
        const val CRASH_DIRECTORY = "Crash"
        const val LOG_EXTENSION = "log"
    }
}
