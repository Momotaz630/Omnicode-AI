package com.omnicode.ai

import android.content.Context
import java.io.File
import java.io.FileOutputStream

object BundledOmniRouteRuntime {

    const val VERSION = "3.8.53"

    private const val NODE_ASSET = "runtime/runtime/node"
    private const val APP_ASSET = "runtime/runtime/omniroute"

    private const val INSTALL_DIR = "/opt/omniroute"
    private const val MARKER = ".omnicode-omniroute-version"

    fun node(rootfs: File) =
        File(rootfs, "$INSTALL_DIR/node/bin/node")

    fun server(rootfs: File) =
        File(rootfs, "$INSTALL_DIR/app/server.js")

    fun isInstalled(rootfs: File): Boolean {
        val marker = File(rootfs, "$INSTALL_DIR/$MARKER")
        return node(rootfs).isFile &&
            node(rootfs).length() > 0 &&
            node(rootfs).canExecute() &&
            server(rootfs).isFile &&
            marker.isFile &&
            marker.readText().trim() == VERSION
    }

    @Synchronized
    fun install(context: Context, rootfs: File): File {
        if (isInstalled(rootfs)) return server(rootfs)

        val installDir = File(rootfs, INSTALL_DIR)
        val staging = File(rootfs, "$INSTALL_DIR.installing")

        staging.deleteRecursively()

        try {
            val nodeDir = File(staging, "node")
            val appDir = File(staging, "app")

            copyAssetTree(context, NODE_ASSET, nodeDir)
            copyAssetTree(context, APP_ASSET, appDir)

            val nodeBinary = File(nodeDir, "bin/node")
            val serverFile = File(appDir, "server.js")

            check(nodeBinary.isFile && nodeBinary.length() > 10_000_000L) {
                "Bundled Node.js ARM64 binary is missing or incomplete"
            }

            check(serverFile.isFile && serverFile.length() > 0L) {
                "Bundled OmniRoute server.js is missing"
            }

            check(nodeBinary.setReadable(true, true) &&
                nodeBinary.setExecutable(true, true)) {
                "Cannot set Node.js executable permissions"
            }

            File(staging, MARKER).writeText("$VERSION\n")

            if (installDir.exists() && !installDir.deleteRecursively()) {
                error("Cannot replace previous OmniRoute runtime")
            }

            if (!staging.renameTo(installDir)) {
                staging.copyRecursively(installDir, overwrite = true)
                staging.deleteRecursively()
            }

            check(isInstalled(rootfs)) {
                "OmniRoute runtime installation verification failed"
            }

            return server(rootfs)
        } catch (e: Exception) {
            staging.deleteRecursively()
            throw e
        }
    }

    private fun copyAssetTree(
        context: Context,
        assetPath: String,
        destination: File
    ) {
        val children = context.assets.list(assetPath) ?: emptyArray()

        if (children.isNotEmpty()) {
            if (!destination.exists() && !destination.mkdirs()) {
                error("Cannot create runtime directory: ${destination.path}")
            }

            for (child in children) {
                copyAssetTree(
                    context,
                    "$assetPath/$child",
                    File(destination, child)
                )
            }
            return
        }

        destination.parentFile?.mkdirs()

        context.assets.open(assetPath).use { input ->
            FileOutputStream(destination).use { output ->
                input.copyTo(output)
                output.fd.sync()
            }
        }

        destination.setReadable(true, true)
        destination.setWritable(true, true)
    }
}
