package io.github.georgexie2333.usque.hotspot

import java.io.BufferedReader
import java.io.File
import java.util.concurrent.TimeUnit

internal object RootShell {
    data class Result(val ok: Boolean, val exitCode: Int, val output: String)

    fun isAvailable(): Boolean {
        val su = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su").any { File(it).exists() } ||
            runCatching { Runtime.getRuntime().exec(arrayOf("which", "su")).waitFor() == 0 }.getOrDefault(false)
        if (!su) return false
        return run("id", timeoutMs = 4000).ok
    }

    fun run(command: String, timeoutMs: Long = 8000): Result = runScript(command, timeoutMs)

    fun runScript(script: String, timeoutMs: Long = 8000): Result {
        return try {
            val process = ProcessBuilder("su", "-c", script)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use(BufferedReader::readText).trim()
            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroy()
                Result(false, -1, output.ifBlank { "Root command timed out" })
            } else {
                val code = process.exitValue()
                Result(code == 0, code, output)
            }
        } catch (e: Exception) {
            Result(false, -1, e.message ?: e.javaClass.simpleName)
        }
    }
}
