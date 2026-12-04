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
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

class OmniRouteServerService : Service() {

    companion object {
        const val ACTION_START = "com.omnicode.ai.OMNIROUTE_START"
        const val ACTION_STOP = "com.omnicode.ai.OMNIROUTE_STOP"
        const val ACTION_STATUS = "com.omnicode.ai.OMNIROUTE_STATUS"

        const val EXTRA_RUNNING = "running"
        const val EXTRA_MESSAGE = "message"

        const val HOST = "127.0.0.1"
        const val PORT = 20128

        private const val CHANNEL_ID = "omniroute_server"
        private const val NOTIFICATION_ID = 4200
    }

    @Volatile private var process: Process? = null
    @Volatile private var startupThread: Thread? = null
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

        val notification = buildNotification("Preparing OmniRoute...")

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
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

        stopping.set(false)

        startupThread = Thread {
            try {
                publishMessage("Installing bundled OmniRoute ${BundledOmniRouteRuntime.VERSION}...")

                BundledOmniRouteRuntime.install(this, rootfs)

                if (stopping.get()) return@Thread

                UbuntuRootfsPermissions.prepare(rootfs)
                UbuntuDnsConfig.configure(this, rootfs)

                val tmp = File(cacheDir, "proot-tmp")
                tmp.mkdirs()

                val log = File(cacheDir, "omniroute-server.log")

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
                    "mkdir -p /root/.omnicode/omniroute-data && " +
                        "exec /opt/omniroute/node/bin/node " +
                        "/opt/omniroute/app/server.js"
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
                    "/opt/omniroute/node/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
                env["TERM"] = "dumb"

                env["NODE_ENV"] = "production"
                env["PORT"] = PORT.toString()
                env["HOSTNAME"] = HOST
                env["NEXT_PUBLIC_BASE_URL"] = "http://$HOST:$PORT"
                env["DATA_DIR"] = "/root/.omnicode/omniroute-data"

                if (stopping.get()) return@Thread

                serverReady = false
                val launched = builder.start()
                process = launched

                publishMessage("OmniRoute launched; checking API readiness.")

                val deadline = System.currentTimeMillis() + 90_000L
                var ready = false

                while (
                    !stopping.get() &&
                    launched.isAlive &&
                    System.currentTimeMillis() < deadline &&
                    !ready
                ) {
                    ready = checkHealth()

                    if (!ready) {
                        try {
                            Thread.sleep(1000)
                        } catch (_: InterruptedException) {
                            break
                        }
                    }
                }

                if (ready && !stopping.get() && launched.isAlive) {
                    serverReady = true
                    publishMessage("OmniRoute ready at http://$HOST:$PORT")
                } else if (!stopping.get() && launched.isAlive) {
                    publishMessage("OmniRoute readiness timeout. Check server log.")
                    launched.destroy()

                    if (!launched.waitFor(
                            3,
                            java.util.concurrent.TimeUnit.SECONDS
                        )
                    ) {
                        launched.destroyForcibly()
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
                    publishMessage("OmniRoute exited. Code: $exitCode")
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            } catch (e: Exception) {
                process?.destroyForcibly()
                process = null

                if (!stopping.get()) {
                    publishMessage(
                        "OmniRoute startup failed: ${e.javaClass.simpleName}. Check server log."
                    )
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            } finally {
                startupThread = null
            }
        }.apply {
            name = "OmniRouteRuntimeSetup"
            start()
        }
    }

    private fun checkHealth(): Boolean {
        return try {
            val connection = URL("http://$HOST:$PORT/api/health")
                .openConnection() as HttpURLConnection

            connection.connectTimeout = 1500
            connection.readTimeout = 1500
            connection.requestMethod = "GET"

            try {
                connection.responseCode in 200..299
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            false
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

                if (!it.waitFor(
                        3,
                        java.util.concurrent.TimeUnit.SECONDS
                    )
                ) {
                    it.destroyForcibly()
                }
            }
        }

        process = null
        publishMessage("OmniRoute stopped.")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun publishStatus() {
        publishMessage(
            if (serverReady && process?.isAlive == true) {
                "OmniRoute API is ready at http://$HOST:$PORT"
            } else {
                "OmniRoute is stopped."
            }
        )
    }

    private fun publishMessage(message: String) {
        val running = serverReady && process?.isAlive == true

        getSharedPreferences("omniroute_server_runtime", MODE_PRIVATE)
            .edit()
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
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "OmniRoute Server",
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
        }
    }

    private fun buildNotification(message: String): Notification {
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

        publishMessage("OmniRoute stopped.")
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
