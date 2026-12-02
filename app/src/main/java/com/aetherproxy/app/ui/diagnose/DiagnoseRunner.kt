package com.aetherproxy.app.ui.diagnose

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.aetherproxy.app.data.model.ConnectionState
import com.aetherproxy.app.data.model.DnsMode
import com.aetherproxy.app.data.model.ProxyProfile
import com.aetherproxy.app.data.model.VpnSettings
import com.aetherproxy.app.data.net.LatencyTester
import com.aetherproxy.app.service.VpnController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL

/**
 * One-tap diagnostics: network, DNS, server reachability, TLS, proxy, exit IP, leak signals.
 */
class DiagnoseRunner(
    private val context: Context,
    private val vpnController: VpnController
) {
    private val latencyTester = LatencyTester()

    suspend fun run(
        profile: ProxyProfile?,
        settings: VpnSettings,
        onUpdate: (DiagnoseReport) -> Unit
    ): DiagnoseReport {
        val vpn = vpnController.status.value
        var report = DiagnoseReport(
            checks = listOf(
                DiagnoseCheck("network", "Network connectivity"),
                DiagnoseCheck("dns", "DNS resolution (${settings.dnsMode.name})"),
                DiagnoseCheck("server", "Server reachability"),
                DiagnoseCheck("tls", "TLS handshake"),
                DiagnoseCheck("proxy", "Proxy / tunnel"),
                DiagnoseCheck("exit", "Exit IP"),
                DiagnoseCheck("leak", "DNS leak signal")
            ),
            dnsMode = settings.dnsMode.name,
            intentMode = settings.intentMode.name,
            profileName = profile?.name ?: vpn.profileName,
            profileEndpoint = profile?.endpoint ?: vpn.server,
            connected = vpn.state == ConnectionState.CONNECTED,
            appVersion = runCatching { com.aetherproxy.app.BuildConfig.VERSION_NAME }.getOrNull(),
            xrayVersion = runCatching { com.aetherproxy.app.BuildConfig.XRAY_VERSION }.getOrNull(),
            recentErrors = listOfNotNull(vpn.error).filter { it.isNotBlank() }
        )
        onUpdate(report)

        report = step(report, "network", onUpdate) { checkNetwork() }
        report = step(report, "dns", onUpdate) { checkDns(settings) }
        report = step(report, "server", onUpdate) {
            if (profile == null) CheckResult(CheckStatus.SKIPPED, "No profile selected")
            else checkServer(profile)
        }
        report = step(report, "tls", onUpdate) {
            if (profile == null) CheckResult(CheckStatus.SKIPPED, "No profile selected")
            else checkTls(profile)
        }
        report = step(report, "proxy", onUpdate) { checkProxy() }
        report = step(report, "exit", onUpdate) {
            val exit = checkExitIp()
            report = report.copy(
                exitIp = exit.ip,
                exitCountry = exit.country
            )
            exit.result
        }
        onUpdate(report)
        report = step(report, "leak", onUpdate) {
            checkDnsLeak(settings, report.exitIp)
        }

        return report.copy(finishedAt = System.currentTimeMillis()).also { onUpdate(it) }
    }

    private data class CheckResult(val status: CheckStatus, val detail: String)

    private suspend fun step(
        report: DiagnoseReport,
        id: String,
        onUpdate: (DiagnoseReport) -> Unit,
        block: suspend () -> CheckResult
    ): DiagnoseReport {
        var next = report.withCheck(id) { it.copy(status = CheckStatus.RUNNING, detail = "Running…") }
        onUpdate(next)
        val result = runCatching { block() }.getOrElse {
            CheckResult(CheckStatus.FAIL, it.message ?: "Unexpected error")
        }
        next = next.withCheck(id) { it.copy(status = result.status, detail = result.detail) }
        onUpdate(next)
        return next
    }

    private fun DiagnoseReport.withCheck(id: String, transform: (DiagnoseCheck) -> DiagnoseCheck): DiagnoseReport =
        copy(checks = checks.map { if (it.id == id) transform(it) else it })

    private fun checkNetwork(): CheckResult {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
            ?: return CheckResult(CheckStatus.FAIL, "No active network")
        val caps = cm.getNetworkCapabilities(network)
            ?: return CheckResult(CheckStatus.FAIL, "No network capabilities")
        val transports = buildList {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi‑Fi")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Cellular")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN")
        }
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val status = if (validated) CheckStatus.PASS else CheckStatus.WARN
        return CheckResult(
            status,
            "Transports: ${transports.ifEmpty { listOf("unknown") }.joinToString(", ")}" +
                if (!validated) " • not validated" else ""
        )
    }

    private suspend fun checkDns(settings: VpnSettings): CheckResult = withContext(Dispatchers.IO) {
        val host = when (settings.dnsMode) {
            DnsMode.PLAIN -> settings.dns.trim().ifBlank { "1.1.1.1" }
                .removePrefix("udp://").removePrefix("tcp://").substringBefore("/")
            DnsMode.DOH -> {
                val raw = settings.dns.trim().ifBlank { "https://1.1.1.1/dns-query" }
                runCatching { URL(if (raw.startsWith("http")) raw else "https://$raw/dns-query").host }
                    .getOrDefault("1.1.1.1")
            }
            DnsMode.DOT -> settings.dns.trim().ifBlank { "tls://1.1.1.1" }
                .removePrefix("tls://").removePrefix("https://").substringBefore("/")
        }
        val start = System.currentTimeMillis()
        val addrs = runCatching { InetAddress.getAllByName("one.one.one.one") }.getOrNull()
        val ms = System.currentTimeMillis() - start
        if (addrs.isNullOrEmpty()) {
            CheckResult(CheckStatus.FAIL, "Could not resolve one.one.one.one (system DNS)")
        } else {
            CheckResult(
                CheckStatus.PASS,
                "Resolved one.one.one.one → ${addrs.first().hostAddress} in ${ms} ms; " +
                    "configured ${settings.dnsMode.name} server host=$host"
            )
        }
    }

    private suspend fun checkServer(profile: ProxyProfile): CheckResult = withContext(Dispatchers.IO) {
        val ms = latencyTester.measure(profile.server, profile.port, timeoutMs = 3_000)
        if (ms == null) {
            CheckResult(CheckStatus.FAIL, "TCP connect to ${profile.server}:${profile.port} timed out")
        } else {
            CheckResult(CheckStatus.PASS, "TCP ${profile.server}:${profile.port} in ${ms} ms")
        }
    }

    private suspend fun checkTls(profile: ProxyProfile): CheckResult = withContext(Dispatchers.IO) {
        val port = profile.port
        if (port != 443 && port != 8443) {
            return@withContext CheckResult(
                CheckStatus.SKIPPED,
                "Port $port is not a typical TLS port; protocol handles its own TLS"
            )
        }
        try {
            val start = System.currentTimeMillis()
            val socket = (javax.net.ssl.SSLSocketFactory.getDefault()
                .createSocket() as javax.net.ssl.SSLSocket)
            socket.soTimeout = 4_000
            socket.connect(InetSocketAddress(profile.server, port), 4_000)
            socket.startHandshake()
            val session = socket.session
            val protocol = session.protocol
            val cipher = session.cipherSuite
            socket.close()
            val ms = System.currentTimeMillis() - start
            CheckResult(CheckStatus.PASS, "TLS $protocol / $cipher in ${ms} ms")
        } catch (e: Exception) {
            CheckResult(
                CheckStatus.WARN,
                "System TLS handshake failed (${e.javaClass.simpleName}: ${e.message}). " +
                    "Normal for REALITY or pinned certs."
            )
        }
    }

    private fun checkProxy(): CheckResult {
        val status = vpnController.status.value
        return when (status.state) {
            ConnectionState.CONNECTED -> CheckResult(
                CheckStatus.PASS,
                "Connected as ${status.profileName ?: "unknown"} → ${status.server ?: "?"}"
            )
            ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> CheckResult(
                CheckStatus.WARN,
                "Tunnel is ${status.state.name.lowercase()}"
            )
            ConnectionState.ERROR -> CheckResult(
                CheckStatus.FAIL,
                status.error ?: "Tunnel error"
            )
            else -> CheckResult(CheckStatus.WARN, "Not connected — proxy path not exercised")
        }
    }

    private data class ExitInfo(val result: CheckResult, val ip: String?, val country: String?)

    private suspend fun checkExitIp(): ExitInfo = withContext(Dispatchers.IO) {
        val endpoints = listOf(
            "https://api.ipify.org",
            "https://ifconfig.me/ip"
        )
        for (url in endpoints) {
            val ip = runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                }
                conn.inputStream.bufferedReader().readText().trim().also { conn.disconnect() }
            }.getOrNull()?.takeIf { it.matches(Regex("""\d{1,3}(\.\d{1,3}){3}""")) || it.contains(":") }
            if (ip != null) {
                return@withContext ExitInfo(
                    CheckResult(CheckStatus.PASS, "Public IP $ip via $url"),
                    ip,
                    null
                )
            }
        }
        ExitInfo(CheckResult(CheckStatus.FAIL, "Could not determine public IP"), null, null)
    }

    private suspend fun checkDnsLeak(settings: VpnSettings, exitIp: String?): CheckResult =
        withContext(Dispatchers.IO) {
            val connected = vpnController.status.value.state == ConnectionState.CONNECTED
            if (!connected) {
                return@withContext CheckResult(
                    CheckStatus.SKIPPED,
                    "Connect first for a meaningful leak check"
                )
            }
            val resolved = runCatching {
                InetAddress.getAllByName("whoami.akamai.net").mapNotNull { it.hostAddress }
            }.getOrDefault(emptyList())
            val detail = buildString {
                append("Mode=${settings.dnsMode.name}, configured=${settings.dns}")
                if (exitIp != null) append("; exit=$exitIp")
                if (resolved.isNotEmpty()) append("; whoami.akamai.net → ${resolved.joinToString()}")
                append(". For a full report open dnsleaktest.com while connected.")
            }
            CheckResult(CheckStatus.PASS, detail)
        }
}
