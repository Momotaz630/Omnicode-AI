package com.omnicode.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

data class UbuntuCommandResult(
    val command: String,
    val output: String,
    val exitCode: Int?,
    val timedOut: Boolean,
    val success: Boolean
)

object UbuntuCommandExecutor {

    suspend fun execute(
        context: Context,
        command: String,
        workingDirectory: String = "/root",
        timeoutMillis: Long = 120_000L
    ): UbuntuCommandResult = withContext(Dispatchers.IO) {

        require(command.isNotBlank()) { "Command cannot be empty." }
        require(workingDirectory.startsWith("/")) {
            "Working directory must be an absolute Ubuntu path."
        }
        require(workingDirectory.split("/").none { it == ".." }) {
            "Parent-directory traversal is not allowed."
        }

        val rootfs = File(
            context.filesDir,
            UbuntuRootfsWorker.ROOTFS_DIR
        )

        check(UbuntuRootfsWorker.isInstalled(context)) {
            "Ubuntu rootfs is not installed."
        }

        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val proot = File(nativeDir, "libproot.so")
        val loader = File(nativeDir, "libproot-loader.so")
        val loader32 = File(nativeDir, "libproot-loader32.so")

        listOf(proot, loader, loader32).forEach {
            check(it.isFile && it.canExecute()) {
                "Missing or non-executable PRoot binary: ${it.name}"
            }
        }

        val tmp = File(context.cacheDir, "proot-tmp")
        tmp.mkdirs()

        val log = File(
            context.cacheDir,
            "agent-${UUID.randomUUID()}.log"
        )

        val args = listOf(
            proot.absolutePath,
            "--rootfs=${rootfs.absolutePath}",
            "-0",
            "-w", workingDirectory,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "/bin/bash",
            "--noprofile",
            "--norc",
            "-lc",
            command
        )

        var process: Process? = null

        try {
            UbuntuRootfsPermissions.prepare(rootfs)
            val dnsServers = UbuntuDnsConfig.configure(context, rootfs)

            process = ProcessBuilder(args)
                .redirectErrorStream(true)
                .redirectOutput(log)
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

            val finished = process.waitFor(
                timeoutMillis,
                TimeUnit.MILLISECONDS
            )

            if (!finished) {
                process.destroyForcibly()
                process.waitFor(2, TimeUnit.SECONDS)
            }

            val commandOutput = if (log.isFile) {
                log.readText().takeLast(100_000)
            } else {
                "(No output)"
            }

            val output = "Ubuntu DNS: ${dnsServers.joinToString(", ")}\n$commandOutput"

            val code = if (finished) process.exitValue() else null

            UbuntuCommandResult(
                command = command,
                output = output,
                exitCode = code,
                timedOut = !finished,
                success = finished && code == 0
            )
        } catch (e: Exception) {
            UbuntuCommandResult(
                command = command,
                output = "${e.javaClass.simpleName}: ${e.message}",
                exitCode = null,
                timedOut = false,
                success = false
            )
        } finally {
            if (process?.isAlive == true) {
                process.destroyForcibly()
            }
            log.delete()
        }
    }
}
