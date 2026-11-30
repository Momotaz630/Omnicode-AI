package com.omnicode.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

object UbuntuRuntime {

    suspend fun test(context: Context): String =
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

            val log = File(context.cacheDir, "proot-test.log")
            log.delete()

            if (!UbuntuRootfsWorker.isInstalled(context)) {
                return@withContext "ERROR: Ubuntu rootfs is not installed."
            }

            val binaries = listOf(proot, loader, loader32)

            for (binary in binaries) {
                if (!binary.isFile || !binary.canExecute()) {
                    return@withContext "ERROR: Missing or non-executable binary: ${binary.absolutePath}"
                }
            }

            val command = listOf(
                proot.absolutePath,
                "--rootfs=${rootfs.absolutePath}",
                "-0",
                "-w", "/root",
                "-b", "/dev",
                "-b", "/proc",
                "-b", "/sys",
                "/bin/bash",
                "-lc",
                "echo OMNICODE_PROOT_OK; id; uname -m; head -n 2 /etc/os-release"
            )

            try {
                val process = ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(log)
                    .apply {
                        environment()["PROOT_LOADER"] = loader.absolutePath
                        environment()["PROOT_LOADER_32"] = loader32.absolutePath
                        environment()["PROOT_TMP_DIR"] = tmp.absolutePath
                        environment()["HOME"] = "/root"
                        environment()["PATH"] =
                            "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
                    }
                    .start()

                if (!process.waitFor(30, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                    process.waitFor(2, TimeUnit.SECONDS)
                    return@withContext "ERROR: PRoot test timed out."
                }

                val output = if (log.isFile) log.readText() else "(No output)"

                "Exit code: ${process.exitValue()}\n$output"

            } catch (e: Exception) {
                "ERROR: ${e.javaClass.simpleName}: ${e.message}"
            }
        }
}
