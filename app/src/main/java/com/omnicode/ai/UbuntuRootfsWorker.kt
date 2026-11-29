package com.omnicode.ai

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.security.MessageDigest

class UbuntuRootfsWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        val staging = File(context.filesDir, "$ROOTFS_DIR.installing")
        val rootfs = File(context.filesDir, ROOTFS_DIR)
        val archive = File(context.cacheDir, ARCHIVE_NAME)

        try {
            if (!Build.SUPPORTED_ABIS.contains("arm64-v8a")) {
                return@withContext Result.failure(workDataOf("error" to "This device is not ARM64 (arm64-v8a)."))
            }
            if (isInstalled(context)) return@withContext Result.success()
            val freeBytes = context.filesDir.usableSpace
            if (freeBytes < MIN_FREE_BYTES) {
                return@withContext Result.failure(workDataOf("error" to "At least 600 MB of free internal storage is required."))
            }

            setForeground(createForegroundInfo("Downloading Ubuntu Base"))
            staging.deleteRecursively()
            if (archive.exists() && sha256(archive) != EXPECTED_SHA256) archive.delete()
            if (!archive.exists()) downloadArchive(archive)

            setProgress(workDataOf("progress" to 38, "stage" to "Verifying Ubuntu archive"))
            val actualHash = sha256(archive)
            if (!actualHash.equals(EXPECTED_SHA256, ignoreCase = true)) {
                archive.delete()
                return@withContext Result.failure(workDataOf("error" to "SHA-256 verification failed. Download again."))
            }

            setProgress(workDataOf("progress" to 42, "stage" to "Extracting Ubuntu ARM64 filesystem"))
            staging.mkdirs()
            extractTarGz(archive, staging)

            val osRelease = File(staging, "etc/os-release")
            val bash = File(staging, "bin/bash")
            if (!osRelease.isFile || !bash.exists()) {
                staging.deleteRecursively()
                return@withContext Result.failure(workDataOf("error" to "Ubuntu archive extracted, but required system files are missing."))
            }
            File(staging, ".omnicode-rootfs-ready").writeText("Ubuntu 24.04.5 ARM64\n")
            if (rootfs.exists()) rootfs.deleteRecursively()
            if (!staging.renameTo(rootfs)) {
                staging.copyRecursively(rootfs, overwrite = true)
                staging.deleteRecursively()
            }
            archive.delete()
            setProgress(workDataOf("progress" to 100, "stage" to "Ubuntu root filesystem installed"))
            Result.success()
        } catch (cancelled: CancellationException) {
            staging.deleteRecursively()
            throw cancelled
        } catch (error: Exception) {
            staging.deleteRecursively()
            Result.failure(workDataOf("error" to (error.message ?: error.javaClass.simpleName)))
        }
    }

    private suspend fun downloadArchive(destination: File) {
        val connection = (URL(ARCHIVE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Ubuntu server returned HTTP ${connection.responseCode}.")
            }
            val total = connection.contentLengthLong
            val temp = File(destination.parentFile, "$ARCHIVE_NAME.part")
            temp.delete()
            connection.inputStream.use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                    var downloaded = 0L
                    var lastProgress = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        if (total > 0) {
                            val p = ((downloaded * 35L) / total).toInt().coerceIn(0, 35)
                            if (p != lastProgress) {
                                setProgress(workDataOf("progress" to p, "stage" to "Downloading Ubuntu Base"))
                                lastProgress = p
                            }
                        }
                    }
                    output.fd.sync()
                }
            }
            if (temp.length() < 1_000_000L) throw IllegalStateException("Ubuntu archive download was incomplete.")
            if (destination.exists()) destination.delete()
            if (!temp.renameTo(destination)) throw IllegalStateException("Could not save Ubuntu archive.")
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun extractTarGz(archive: File, destination: File) {
        val pendingLinks = mutableListOf<TarLink>()
        var entries = 0
        TarArchiveInputStream(
            GzipCompressorInputStream(BufferedInputStream(FileInputStream(archive)))
        ).use { tar ->
            while (true) {
                val entry = tar.nextTarEntry ?: break
                val relative = safeRelativePath(entry.name)
                val output = destination.toPath().resolve(relative).normalize()
                require(output.startsWith(destination.toPath().normalize())) { "Unsafe path in Ubuntu archive." }
                val outputFile = output.toFile()
                when {
                    entry.isDirectory -> outputFile.mkdirs()
                    entry.isSymbolicLink || entry.isLink -> pendingLinks += TarLink(relative.toString(), entry.linkName, entry.isLink)
                    entry.isFile -> {
                        outputFile.parentFile?.mkdirs()
                        FileOutputStream(outputFile).use { out ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                            while (true) {
                                val count = tar.read(buffer)
                                if (count < 0) break
                                out.write(buffer, 0, count)
                            }
                        }
                        applyMode(outputFile, entry.mode)
                    }
                }
                entries++
                if (entries % 100 == 0) {
                    val p = (45 + (entries / 100)).coerceAtMost(92)
                    setProgress(workDataOf("progress" to p, "stage" to "Extracting Ubuntu files ($entries entries)"))
                }
            }
        }

        // Create hard links before symlinks so archive paths cannot redirect extraction writes.
        pendingLinks.filter { it.hard }.forEach { link ->
            val linkPath = destination.toPath().resolve(safeRelativePath(link.path)).normalize()
            val targetPath = destination.toPath().resolve(safeRelativePath(link.target)).normalize()
            require(linkPath.startsWith(destination.toPath().normalize()) && targetPath.startsWith(destination.toPath().normalize()))
            Files.createDirectories(linkPath.parent)
            runCatching { Files.createLink(linkPath, targetPath) }
                .onFailure { if (targetPath.toFile().isFile) targetPath.toFile().copyTo(linkPath.toFile(), overwrite = true) }
        }
        pendingLinks.filterNot { it.hard }.forEach { link ->
            val linkPath = destination.toPath().resolve(safeRelativePath(link.path)).normalize()
            require(linkPath.startsWith(destination.toPath().normalize()))
            Files.createDirectories(linkPath.parent)
            Files.createSymbolicLink(linkPath, Paths.get(link.target))
        }
    }

    private fun safeRelativePath(name: String): Path {
        val cleaned = name.removePrefix("./")
        val path = Paths.get(cleaned).normalize()
        require(!path.isAbsolute && !path.startsWith("..")) { "Unsafe path in Ubuntu archive." }
        return path
    }

    private fun applyMode(file: File, mode: Int) {
        file.setReadable(true, false)
        file.setWritable((mode and 0b010010010) != 0, false)
        file.setExecutable((mode and 0b001001001) != 0, false)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun createForegroundInfo(message: String): ForegroundInfo {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Ubuntu setup", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("OmniCode AI")
            .setContentText(message)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private data class TarLink(val path: String, val target: String, val hard: Boolean)

    companion object {
        const val UNIQUE_WORK = "omnicode-ubuntu-rootfs-install"
        const val ROOTFS_DIR = "ubuntu-rootfs"
        private const val ARCHIVE_NAME = "ubuntu-base-24.04.5-base-arm64.tar.gz"
        private const val ARCHIVE_URL = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/$ARCHIVE_NAME"
        private const val EXPECTED_SHA256 = "a91d5a93010193712d346d761372b7c9db6dfcf093893161c64ca107f05914f2"
        private const val MIN_FREE_BYTES = 600L * 1024L * 1024L
        private const val CHANNEL_ID = "ubuntu_setup"
        private const val NOTIFICATION_ID = 2402

        fun isInstalled(context: Context): Boolean {
            val root = File(context.filesDir, ROOTFS_DIR)
            return File(root, ".omnicode-rootfs-ready").isFile &&
                File(root, "etc/os-release").isFile && File(root, "bin/bash").exists()
        }
    }
}
