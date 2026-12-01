package com.omnicode.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

class UbuntuTerminalSession private constructor(
    private val process: Process,
    private val reader: BufferedReader,
    private val writer: BufferedWriter
) {
    companion object {
        const val READY_MARKER = "__OMNICODE_READY__"
        const val PROMPT_MARKER = "__OMNICODE_PROMPT__"

        suspend fun start(context: Context): UbuntuTerminalSession =
            withContext(Dispatchers.IO) {
                val rootfs = File(
                    context.filesDir,
                    UbuntuRootfsWorker.ROOTFS_DIR
                )

                val nativeDir = File(context.applicationInfo.nativeLibraryDir)
                val proot = File(nativeDir, "libproot.so")
                val loader = File(nativeDir, "libproot-loader.so")
                val loader32 = File(nativeDir, "libproot-loader32.so")

                val tmp = File(context.cacheDir, "proot-tmp")
                tmp.mkdirs()

                check(UbuntuRootfsWorker.isInstalled(context)) {
                    "Ubuntu rootfs is not installed."
                }

                listOf(proot, loader, loader32).forEach { binary ->
                    check(binary.isFile && binary.canExecute()) {
                        "Missing or non-executable binary: ${binary.absolutePath}"
                    }
                }

                val shellScript = """
                    printf '%s\n' '$READY_MARKER'
                    while IFS= read -r line; do
                        eval "${'$'}line"
                        status=${'$'}?
                        printf '\n%s\n' '$PROMPT_MARKER'
                    done
                """.trimIndent()

                val command = listOf(
                    proot.absolutePath,
                    "--rootfs=${rootfs.absolutePath}",
                    "-0",
                    "-w", "/root",
                    "-b", "/dev",
                    "-b", "/proc",
                    "-b", "/sys",
                    "/bin/bash",
                    "--noprofile",
                    "--norc",
                    "-c",
                    shellScript
                )

                val process = ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .apply {
                        environment()["PROOT_LOADER"] = loader.absolutePath
                        environment()["PROOT_LOADER_32"] = loader32.absolutePath
                        environment()["PROOT_TMP_DIR"] = tmp.absolutePath
                        environment()["HOME"] = "/root"
                        environment()["PATH"] =
                            "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
                        environment()["TERM"] = "dumb"
                    }
                    .start()

                UbuntuTerminalSession(
                    process,
                    BufferedReader(InputStreamReader(process.inputStream)),
                    BufferedWriter(OutputStreamWriter(process.outputStream))
                )
            }
    }

    suspend fun readLine(): String? = withContext(Dispatchers.IO) {
        reader.readLine()
    }

    suspend fun sendCommand(command: String) = withContext(Dispatchers.IO) {
        check(process.isAlive) { "Ubuntu shell is not running." }
        writer.write(command)
        writer.newLine()
        writer.flush()
    }

    fun isAlive(): Boolean = process.isAlive

    suspend fun exitCode(): Int = withContext(Dispatchers.IO) {
        process.waitFor()
    }

    fun stop() {
        runCatching { writer.close() }
        runCatching { reader.close() }
        if (process.isAlive) {
            process.destroy()
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
