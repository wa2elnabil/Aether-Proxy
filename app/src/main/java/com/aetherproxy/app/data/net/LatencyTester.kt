package com.aetherproxy.app.data.net

import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LatencyTester {
    suspend fun measure(host: String, port: Int, timeoutMs: Int = 3_000): Long? =
        withContext(Dispatchers.IO) {
            val started = System.nanoTime()
            try {
                Socket().use { socket ->
                    socket.tcpNoDelay = true
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                    (System.nanoTime() - started) / 1_000_000L
                }
            } catch (_: Exception) {
                null
            }
        }
}
