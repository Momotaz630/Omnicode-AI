package com.omnicode.ai

import android.content.Context
import org.json.JSONObject
import java.io.File

object OpenCodeConfigGenerator {

    const val API_KEY_ENV = "OMNICODE_PROVIDER_API_KEY"

    fun generate(config: ProviderConfig): String {
        require(config.providerName.isNotBlank())
        require(
            config.baseUrl.startsWith("https://") ||
            config.baseUrl.startsWith("http://")
        )
        require(config.model.isNotBlank())

        val providerId = config.providerName
            .lowercase()
            .replace(Regex("[^a-z0-9-]+"), "-")
            .trim('-')
            .ifBlank { "custom-provider" }

        val model = JSONObject()
            .put("name", config.model)

        val models = JSONObject()
            .put(config.model, model)

        val options = JSONObject()
            .put("baseURL", config.baseUrl.trimEnd('/'))
            .put("apiKey", "{env:$API_KEY_ENV}")

        val provider = JSONObject()
            .put("npm", "@ai-sdk/openai-compatible")
            .put("name", config.providerName)
            .put("options", options)
            .put("models", models)

        val providers = JSONObject()
            .put(providerId, provider)

        return JSONObject()
            .put("\$schema", "https://opencode.ai/config.json")
            .put("model", "$providerId/${config.model}")
            .put("provider", providers)
            .toString(2)
    }

    fun writeToUbuntu(context: Context): File {
        val config = ProviderConfigStore.load(context)
            ?: throw IllegalStateException(
                "Save provider configuration first."
            )

        check(UbuntuRootfsWorker.isInstalled(context)) {
            "Ubuntu root filesystem is not installed."
        }

        val rootfs = File(
            context.filesDir,
            UbuntuRootfsWorker.ROOTFS_DIR
        )

        val directory = File(
            rootfs,
            "root/.config/opencode"
        )

        check(directory.mkdirs() || directory.isDirectory) {
            "Cannot create OpenCode configuration directory."
        }

        val file = File(directory, "opencode.json")
        file.writeText(generate(config), Charsets.UTF_8)

        file.setReadable(false, false)
        file.setWritable(false, false)
        file.setReadable(true, true)
        file.setWritable(true, true)

        return file
    }
}
