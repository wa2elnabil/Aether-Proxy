package com.aetherproxy.app.core

import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Reads the SHA-256 fingerprint of the certificate a server presents so it can be pinned.
 * The handshake accepts any certificate on purpose (we only read it, no data is sent),
 * so confirm the fingerprint over a network you trust before pinning it.
 */
object CertFingerprint {
    private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    fun fetch(host: String, port: Int, sni: String?): String {
        val readOnly = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val context = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(readOnly), SecureRandom())
        }
        val name = sni?.takeIf { it.isNotBlank() } ?: host
        val raw = Socket()
        raw.connect(InetSocketAddress(host, port), 8_000)
        raw.soTimeout = 8_000
        val socket = context.socketFactory.createSocket(raw, name, port, true) as SSLSocket
        try {
            if (!IPV4.matches(name) && ':' !in name) {
                val params = socket.sslParameters
                params.serverNames = listOf(SNIHostName(name))
                socket.sslParameters = params
            }
            socket.startHandshake()
            val cert = socket.session.peerCertificates.first() as X509Certificate
            return MessageDigest.getInstance("SHA-256").digest(cert.encoded)
                .joinToString("") { "%02x".format(it) }
        } finally {
            runCatching { socket.close() }
        }
    }
}
