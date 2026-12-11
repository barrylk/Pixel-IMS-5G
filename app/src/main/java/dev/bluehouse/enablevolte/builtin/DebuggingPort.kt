package dev.bluehouse.enablevolte.builtin

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import java.net.NetworkInterface
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Finds the port of this phone's Wireless debugging. It changes every time debugging is switched on
 * and apps may not read it directly, but the phone announces it on the local network. For a while
 * the announcement can still carry the port from before, so a port counts only once it has answered.
 */
internal object DebuggingPort {
    private const val TAG = "DebuggingPort"
    private const val SERVICE = "_adb-tls-connect._tcp"
    private const val ROUND_MS = 2_500L

    /** Gives [attempt] each announced port until one works or the time is up. Blocking. */
    fun tryEach(context: Context, timeoutMs: Long, attempt: (Int) -> Boolean): Boolean {
        val end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        fun left() = TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime())
        while (left() > 0) {
            // A new search each round: a running one does not report a port that changed.
            if (round(context, minOf(left(), ROUND_MS), attempt)) return true
        }
        return false
    }

    private fun round(context: Context, timeoutMs: Long, attempt: (Int) -> Boolean): Boolean {
        val nsd = context.getSystemService(NsdManager::class.java)
        val ports = LinkedBlockingQueue<Int>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit

            override fun onDiscoveryStopped(type: String) = Unit

            override fun onStartDiscoveryFailed(type: String, error: Int) {
                Log.w(TAG, "Discovery did not start: $error")
            }

            override fun onStopDiscoveryFailed(type: String, error: Int) = Unit

            override fun onServiceFound(info: NsdServiceInfo) = resolve(nsd, info, ports)

            override fun onServiceLost(info: NsdServiceInfo) = Unit
        }
        nsd.discoverServices(SERVICE, NsdManager.PROTOCOL_DNS_SD, listener)
        try {
            val end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            val tried = mutableSetOf<Int>()
            while (true) {
                val port = ports.poll(end - System.nanoTime(), TimeUnit.NANOSECONDS) ?: return false
                if (tried.add(port) && attempt(port)) return true
            }
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }
        }
    }

    @Suppress("DEPRECATION") // Its replacement needs API 34.
    private fun resolve(nsd: NsdManager, info: NsdServiceInfo, ports: LinkedBlockingQueue<Int>) {
        nsd.resolveService(
            info,
            object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) {
                    Log.w(TAG, "Could not resolve the debugging service: $error")
                }

                override fun onServiceResolved(info: NsdServiceInfo) {
                    if (isThisPhone(info)) ports.offer(info.port)
                }
            },
        )
    }

    /** Other phones on the same Wi-Fi may be announcing theirs. */
    @Suppress("DEPRECATION")
    fun isThisPhone(info: NsdServiceInfo): Boolean {
        val host = info.host ?: return false
        return runCatching {
            NetworkInterface.getNetworkInterfaces().asSequence().any { nic -> nic.inetAddresses.asSequence().any { it == host } }
        }.getOrDefault(false)
    }
}
