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

    @Volatile private var process: Process? = null
    @Volatile private var startupThread: Thread? = null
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
        if (process?.isAlive == true ||
            startupThread?.isAlive == true
        ) {
            publishStatus()
            return
        }

        val notification = buildNotification(
            "Preparing bundled OpenCode..."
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

        if (config == null || config.apiKey.isBlank()) {
            publishMessage("Save a valid provider configuration first.")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val rootfs = File(filesDir, UbuntuRootfsWorker.ROOTFS_DIR)

        if (!UbuntuRootfsWorker.isInstalled(this)) {
            publishMessage("Ubuntu rootfs is not installed.")
            stopForeground(STOP_FOREGROUND_REMOVE)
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
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val password = try {
            OpenCodeServerCredentialStore.getOrCreate(this)
        } catch (e: Exception) {
            publishMessage("Cannot load server credentials.")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        stopping.set(false)

        startupThread = Thread {
            try {
                publishMessage("Extracting bundled OpenCode ${BundledOpenCodeRuntime.VERSION}...")

                val binary = BundledOpenCodeRuntime.install(this, rootfs)

                if (stopping.get()) return@Thread

                publishMessage("Configuring Ubuntu runtime...")

                UbuntuRootfsPermissions.prepare(rootfs)
                UbuntuDnsConfig.configure(this, rootfs)

                OpenCodeConfigGenerator.writeToUbuntu(this)

                if (stopping.get()) return@Thread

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
                    "exec /usr/local/bin/opencode serve --hostname $HOST --port $PORT"
                )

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
                env[OpenCodeConfigGenerator.API_KEY_ENV] = config.apiKey
                env["OPENCODE_SERVER_PASSWORD"] = password

                if (stopping.get()) return@Thread

                serverReady = false
                val launched = builder.start()
                process = launched

                publishMessage("Bundled OpenCode launched; checking API readiness.")

                monitorThread = Thread {
                    val deadline = System.currentTimeMillis() + 30_000L
                    var ready = false

                    while (
                        !stopping.get() &&
                        launched.isAlive &&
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

                    if (ready && !stopping.get() && launched.isAlive) {
                        serverReady = true
                        publishMessage("OpenCode API ready at http://$HOST:$PORT")
                    } else if (!stopping.get() && launched.isAlive) {
                        publishMessage("OpenCode API readiness timeout; stopping server.")
                        launched.destroy()

                        try {
                            if (!launched.waitFor(
                                    3,
                                    java.util.concurrent.TimeUnit.SECONDS
                                )
                            ) {
                                launched.destroyForcibly()
                            }
                        } catch (_: InterruptedException) {
                            launched.destroyForcibly()
                            Thread.currentThread().interrupt()
                        }
                    }

                    val exitCode = try {
                        launched.waitFor()
                    } catch (_: InterruptedException) {
                        null
                    }

                    if (!stopping.get()) {
                        serverReady = false
                        process = null
                        publishMessage("OpenCode server exited. Code: $exitCode")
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

                if (!stopping.get()) {
                    publishMessage(
                        "Bundled OpenCode startup failed: ${e.javaClass.simpleName}: ${e.message}"
                    )
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            } finally {
                startupThread = null
            }
        }.apply {
            name = "OmniCodeBundledRuntimeSetup"
            start()
        }
    }

    @Synchronized
    private fun stopServer() {
        stopping.set(true)
        startupThread?.interrupt()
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
        startupThread?.interrupt()
        serverReady = false

        process?.destroyForcibly()
        process = null

        monitorThread?.interrupt()

        publishMessage("OpenCode server stopped.")

        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
