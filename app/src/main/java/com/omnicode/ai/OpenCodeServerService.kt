package com.omnicode.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

class OpenCodeServerService : Service() {

    companion object {
        const val ACTION_START =
            "com.omnicode.ai.OPENCODE_SERVER_START"

        const val ACTION_STOP =
            "com.omnicode.ai.OPENCODE_SERVER_STOP"

        const val ACTION_STATUS =
            "com.omnicode.ai.OPENCODE_SERVER_STATUS"

        const val EXTRA_RUNNING = "running"
        const val EXTRA_MESSAGE = "message"

        const val PORT = 4096
        const val HOST = "127.0.0.1"

        private const val CHANNEL_ID = "opencode_server"
        private const val NOTIFICATION_ID = 4100
    }

    private var process: Process? = null
    private var monitorThread: Thread? = null
    @Volatile private var serverReady = false

    private val stopping = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        when (intent?.action) {
            ACTION_START -> startServer()
            ACTION_STOP -> stopServer()
            ACTION_STATUS -> publishStatus()
        }

        return START_NOT_STICKY
    }

    @Synchronized
    private fun startServer() {
        if (process?.isAlive == true) {
            publishStatus()
            return
        }

        val notification = buildNotification(
            "Starting OpenCode server..."
        )

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val config = ProviderConfigStore.load(this)

        if (config == null) {
            publishMessage(
                "Save provider configuration first."
            )
            stopSelf()
            return
        }

        if (config.apiKey.isBlank()) {
            publishMessage("Provider API key is empty.")
            stopSelf()
            return
        }

        val rootfs = File(
            filesDir,
            UbuntuRootfsWorker.ROOTFS_DIR
        )

        if (!UbuntuRootfsWorker.isInstalled(this)) {
            publishMessage("Ubuntu rootfs is not installed.")
            stopSelf()
            return
        }

        val nativeDir = File(applicationInfo.nativeLibraryDir)

        val proot = File(nativeDir, "libproot.so")
        val loader = File(nativeDir, "libproot-loader.so")
        val loader32 = File(nativeDir, "libproot-loader32.so")

        if (!listOf(proot, loader, loader32).all {
                it.isFile && it.canExecute()
            }) {
            publishMessage("PRoot binaries are missing.")
            stopSelf()
            return
        }

        val password = try {
            OpenCodeServerCredentialStore.getOrCreate(this)
        } catch (e: Exception) {
            publishMessage("Cannot load server credentials.")
            stopSelf()
            return
        }

        try {
            UbuntuRootfsPermissions.prepare(rootfs)
            UbuntuDnsConfig.configure(this, rootfs)
        } catch (e: Exception) {
            publishMessage("Cannot configure Ubuntu DNS: ${e.message}")
            stopSelf()
            return
        }

        try {
            OpenCodeConfigGenerator.writeToUbuntu(this)
        } catch (e: Exception) {
            publishMessage("Cannot generate OpenCode config: ${e.message}")
            stopSelf()
            return
        }

        val tmp = File(cacheDir, "proot-tmp")
        tmp.mkdirs()

        val log = File(cacheDir, "opencode-server.log")

        val command = listOf(
            proot.absolutePath,
            "--rootfs=${rootfs.absolutePath}",
            "-0",
            "-w", "/root",
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "/bin/bash",
            "--noprofile",
            "--norc",
            "-lc",
            "exec opencode serve --hostname $HOST --port $PORT"
        )

        try {
            stopping.set(false)

            val builder = ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(log)

            val env = builder.environment()

            env["PROOT_LOADER"] = loader.absolutePath
            env["PROOT_LOADER_32"] = loader32.absolutePath
            env["PROOT_TMP_DIR"] = tmp.absolutePath
            env["HOME"] = "/root"
            env["PATH"] =
                "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
            env["TERM"] = "dumb"

            env[OpenCodeConfigGenerator.API_KEY_ENV] =
                config.apiKey

            env["OPENCODE_SERVER_PASSWORD"] = password

            serverReady = false
            process = builder.start()

            publishMessage("OpenCode process launched; checking API readiness.")

            val current = process

            monitorThread = Thread {
                val deadline = System.currentTimeMillis() + 30_000L
                var ready = false

                while (
                    !stopping.get() &&
                    current?.isAlive == true &&
                    System.currentTimeMillis() < deadline &&
                    !ready
                ) {
                    try {
                        Socket().use { socket ->
                            socket.connect(
                                InetSocketAddress(HOST, PORT),
                                500
                            )
                        }
                        ready = true
                    } catch (_: Exception) {
                        try {
                            Thread.sleep(500)
                        } catch (_: InterruptedException) {
                            break
                        }
                    }
                }

                if (ready && !stopping.get() && current?.isAlive == true) {
                    serverReady = true
                    publishMessage("OpenCode API ready at http://$HOST:$PORT")
                } else if (!stopping.get() && current?.isAlive == true) {
                    publishMessage("OpenCode API readiness timeout; stopping server process.")
                    current.destroy()

                    try {
                        if (!current.waitFor(
                                3,
                                java.util.concurrent.TimeUnit.SECONDS
                            )
                        ) {
                            current.destroyForcibly()
                        }
                    } catch (_: InterruptedException) {
                        current.destroyForcibly()
                        Thread.currentThread().interrupt()
                    }
                }

                val exitCode = try {
                    current?.waitFor()
                } catch (_: InterruptedException) {
                    null
                }

                if (!stopping.get()) {
                    serverReady = false
                    process = null

                    publishMessage(
                        "OpenCode server exited. Code: $exitCode"
                    )

                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }.apply {
                name = "OpenCodeServerMonitor"
                start()
            }
        } catch (e: Exception) {
            process?.destroyForcibly()
            process = null

            publishMessage(
                "Server start failed: ${e.javaClass.simpleName}"
            )

            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    @Synchronized
    private fun stopServer() {
        stopping.set(true)
        serverReady = false

        process?.let {
            if (it.isAlive) {
                it.destroy()

                if (!it.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                    it.destroyForcibly()
                }
            }
        }

        process = null
        serverReady = false

        publishMessage("OpenCode server stopped.")

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun publishStatus() {
        publishMessage(
            if (serverReady && process?.isAlive == true) {
                "OpenCode API is ready."
            } else {
                "OpenCode server is stopped."
            }
        )
    }

    private fun publishMessage(message: String) {
        val running = serverReady && process?.isAlive == true

        getSharedPreferences(
            "opencode_server_runtime",
            MODE_PRIVATE
        ).edit()
            .putBoolean("running", running)
            .putString("message", message)
            .apply()

        sendBroadcast(
            Intent(ACTION_STATUS)
                .setPackage(packageName)
                .putExtra(EXTRA_RUNNING, running)
                .putExtra(EXTRA_MESSAGE, message)
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "OpenCode Server",
                NotificationManager.IMPORTANCE_LOW
            )

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        message: String
    ): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("OmniCode AI")
            .setContentText(message)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopping.set(true)
        serverReady = false

        process?.destroyForcibly()
        process = null

        monitorThread?.interrupt()

        publishMessage("OpenCode server stopped.")

        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
