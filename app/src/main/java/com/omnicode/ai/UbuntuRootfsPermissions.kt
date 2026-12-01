package com.omnicode.ai

import java.io.File
import java.io.IOException
import java.nio.file.Files

object UbuntuRootfsPermissions {

    fun prepare(rootfs: File) {
        val targets = listOf(
            "var/lib/dpkg",
            "var/lib/apt/lists",
            "var/cache/apt/archives"
        )

        for (relative in targets) {
            val target = File(rootfs, relative)

            if (!target.exists() || Files.isSymbolicLink(target.toPath())) {
                continue
            }

            makeWritable(target)
        }
    }

    private fun makeWritable(file: File) {
        if (Files.isSymbolicLink(file.toPath())) return

        file.setReadable(true, true)

        if (!file.setWritable(true, true) && !file.canWrite()) {
            throw IOException("Cannot make writable: ${file.absolutePath}")
        }

        if (file.isDirectory) {
            if (!file.setExecutable(true, true) && !file.canExecute()) {
                throw IOException("Cannot access directory: ${file.absolutePath}")
            }

            file.listFiles()?.forEach { child ->
                makeWritable(child)
            }
        }
    }
}
