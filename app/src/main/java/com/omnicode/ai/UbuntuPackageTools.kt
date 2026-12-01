package com.omnicode.ai

import android.content.Context

object UbuntuPackageTools {

    private val aptName = Regex("^[a-z0-9][a-z0-9.+:-]*$")
    private val pipName = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]*(==[A-Za-z0-9_.+-]+)?$")
    private val npmName = Regex("^(@[A-Za-z0-9._-]+/)?[A-Za-z0-9._-]+(@[A-Za-z0-9._-]+)?$")

    suspend fun installApt(
        context: Context,
        packages: List<String>
    ): UbuntuCommandResult {
        require(packages.isNotEmpty()) { "No packages specified." }
        require(packages.all { aptName.matches(it) }) {
            "Invalid Ubuntu package name."
        }

        val packageList = packages.joinToString(" ")

        return UbuntuCommandExecutor.execute(
            context = context,
            command = "apt-get update && apt-get install -y --no-install-recommends $packageList",
            timeoutMillis = 600_000L
        )
    }

    suspend fun installPip(
        context: Context,
        packages: List<String>
    ): UbuntuCommandResult {
        require(packages.isNotEmpty()) { "No Python packages specified." }
        require(packages.all { pipName.matches(it) }) {
            "Invalid Python package name."
        }

        val packageList = packages.joinToString(" ")

        val command = """
            set -e
            if ! command -v python3 >/dev/null 2>&1; then
                apt-get update
                apt-get install -y python3 python3-venv
            elif ! python3 -m venv --help >/dev/null 2>&1; then
                apt-get update
                apt-get install -y python3-venv
            fi
            mkdir -p /root/.omnicode
            python3 -m venv /root/.omnicode/python-env
            /root/.omnicode/python-env/bin/pip install $packageList
        """.trimIndent()

        return UbuntuCommandExecutor.execute(
            context = context,
            command = command,
            timeoutMillis = 600_000L
        )
    }

    suspend fun installNpm(
        context: Context,
        packages: List<String>,
        workingDirectory: String = "/root"
    ): UbuntuCommandResult {
        require(packages.isNotEmpty()) { "No npm packages specified." }
        require(packages.all { npmName.matches(it) }) {
            "Invalid npm package name."
        }

        val packageList = packages.joinToString(" ")

        val command = """
            set -e
            if ! command -v npm >/dev/null 2>&1; then
                apt-get update
                apt-get install -y nodejs npm
            fi
            npm install --save $packageList
        """.trimIndent()

        return UbuntuCommandExecutor.execute(
            context = context,
            command = command,
            workingDirectory = workingDirectory,
            timeoutMillis = 600_000L
        )
    }
}
