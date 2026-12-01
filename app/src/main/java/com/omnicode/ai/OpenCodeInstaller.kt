package com.omnicode.ai

import android.content.Context

object OpenCodeInstaller {

    const val REQUIRED_VERSION = "1.19.5"

    suspend fun install(context: Context): UbuntuCommandResult {
        val command = """
            set -e
            export DEBIAN_FRONTEND=noninteractive

            echo "===== REPAIRING PACKAGE DATABASE ====="
            dpkg --configure -a || true
            apt-get -f install -y
            dpkg --configure -a

            echo "===== UPDATING PACKAGE LISTS ====="
            apt-get update

            echo "===== INSTALLING NODE.JS AND NPM ====="
            apt-get install -y --no-install-recommends \
                nodejs npm ca-certificates

            npm install --global --no-audit --no-fund \
                opencode-ai@$REQUIRED_VERSION

            hash -r

            echo "===== OPENCODE VERSION ====="
            opencode --version

            ACTUAL_VERSION="${'$'}(opencode --version | tail -n 1 | tr -d '[:space:]')"
            test "${'$'}ACTUAL_VERSION" = "$REQUIRED_VERSION"

            echo "OPENCODE_INSTALL_VERIFIED"
        """.trimIndent()

        return UbuntuCommandExecutor.execute(
            context = context,
            command = command,
            workingDirectory = "/root",
            timeoutMillis = 900_000L
        )
    }

    suspend fun check(context: Context): UbuntuCommandResult {
        return UbuntuCommandExecutor.execute(
            context = context,
            command = """
                if command -v opencode >/dev/null 2>&1; then
                    opencode --version
                else
                    echo "OPENCODE_NOT_INSTALLED"
                    exit 1
                fi
            """.trimIndent(),
            workingDirectory = "/root",
            timeoutMillis = 30_000L
        )
    }
}
