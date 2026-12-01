package com.omnicode.ai

import android.content.Context
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream

object BundledOpenCodeRuntime {

    const val VERSION = "1.19.5"

    private const val ASSET =
        "runtime/opencode-linux-arm64.tar.gz"

    fun isInstalled(rootfs: File): Boolean {
        val binary = File(rootfs, "usr/local/bin/opencode")
        val marker = File(rootfs, "usr/local/bin/.omnicode-opencode-version")

        return binary.isFile &&
            binary.length() > 0L &&
            binary.canExecute() &&
            marker.isFile &&
            marker.readText().trim() == VERSION
    }

    fun install(context: Context, rootfs: File): File {
        if (isInstalled(rootfs)) {
            return File(rootfs, "usr/local/bin/opencode")
        }

        val binDir = File(rootfs, "usr/local/bin")

        if (!binDir.exists() && !binDir.mkdirs()) {
            error("Cannot create Ubuntu /usr/local/bin")
        }

        val target = File(binDir, "opencode")
        val temporary = File(binDir, "opencode.tmp")

        temporary.delete()

        var extracted = false

        context.assets.open(ASSET).use { asset ->
            BufferedInputStream(asset).use { buffered ->
                GZIPInputStream(buffered).use { gzip ->
                    TarArchiveInputStream(gzip).use { tar ->

                        var entry = tar.nextTarEntry

                        while (entry != null) {
                            if (!entry.isDirectory &&
                                entry.name.trimStart('.', '/') == "opencode"
                            ) {
                                FileOutputStream(temporary).use { output ->
                                    tar.copyTo(output)
                                    output.fd.sync()
                                }

                                extracted = true
                                break
                            }

                            entry = tar.nextTarEntry
                        }
                    }
                }
            }
        }

        if (!extracted || !temporary.isFile || temporary.length() < 100_000_000L) {
            temporary.delete()
            error("Bundled OpenCode archive is invalid or incomplete")
        }

        temporary.inputStream().use { input ->
            val header = ByteArray(20)
            var offset = 0

            while (offset < header.size) {
                val count = input.read(header, offset, header.size - offset)
                if (count < 0) break
                offset += count
            }

            if (offset != header.size ||
                header[0] != 0x7f.toByte() ||
                header[1] != 'E'.code.toByte() ||
                header[2] != 'L'.code.toByte() ||
                header[3] != 'F'.code.toByte() ||
                header[4] != 2.toByte() ||
                header[5] != 1.toByte() ||
                header[18] != 183.toByte() ||
                header[19] != 0.toByte()
            ) {
                temporary.delete()
                error("Bundled executable is not Linux ARM64 ELF")
            }
        }

        if (target.exists() && !target.delete()) {
            temporary.delete()
            error("Cannot replace previous OpenCode binary")
        }

        if (!temporary.renameTo(target)) {
            temporary.copyTo(target, overwrite = true)
            temporary.delete()
        }

        if (!target.setReadable(true, true) ||
            !target.setExecutable(true, true)
        ) {
            error("Cannot set OpenCode executable permissions")
        }

        File(binDir, ".omnicode-opencode-version")
            .writeText(VERSION)

        return target
    }
}
