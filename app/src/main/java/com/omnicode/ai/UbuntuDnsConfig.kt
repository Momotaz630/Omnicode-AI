package com.omnicode.ai

import android.content.Context
import android.net.ConnectivityManager
import java.io.File
import java.nio.file.Files

object UbuntuDnsConfig {

    @Synchronized
    fun configure(context: Context, rootfs: File): List<String> {
        val connectivity = context.getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager

        val network = connectivity.activeNetwork

        val androidDns = network
            ?.let { connectivity.getLinkProperties(it) }
            ?.dnsServers
            ?.mapNotNull { it.hostAddress?.substringBefore("%") }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            .orEmpty()

        val dnsServers = androidDns.ifEmpty {
            listOf("1.1.1.1", "8.8.8.8")
        }

        val etc = File(rootfs, "etc")
        check(etc.isDirectory) {
            "Ubuntu /etc directory is missing."
        }

        val resolv = File(etc, "resolv.conf")

        if (Files.isSymbolicLink(resolv.toPath())) {
            Files.deleteIfExists(resolv.toPath())
        }

        val content = buildString {
            dnsServers.forEach { address ->
                append("nameserver ")
                append(address)
                append("\n")
            }
            append("options timeout:2 attempts:2\n")
        }

        resolv.writeText(content)

        return dnsServers
    }
}
