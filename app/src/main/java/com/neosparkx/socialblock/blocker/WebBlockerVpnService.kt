package com.neosparkx.socialblock.blocker

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.neosparkx.socialblock.MainActivity
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.SocialBlockApplication
import com.neosparkx.socialblock.i18n.trCtx
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.text.NumberFormat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Local-only DNS-filtering VPN Service.
 * - Creates a local TUN interface routing only DNS (10.215.173.2) through this service.
 * - Matches queried domains against DomainFilter (47,600+ adult/pornography domains + Gambling,
 *   Gaming, Sports Betting presets + custom domains + adult TLD & pattern protection).
 * - Synthesizes instant RFC-compliant 0.0.0.0 / NXDOMAIN replies for blocked domains and browser
 *   DoH/DDR bypass canaries; immediately RSTs Private DNS port 853 TCP probes so netd uses local DNS.
 * - Forwards allowed queries via an 8-thread pool using VpnService.protect(DatagramSocket), using
 *   Cloudflare Family (1.1.1.3 / 1.0.0.3) + CleanBrowsing Adult DNS as an extra safety net when
 *   Adult Content blocking is active, or standard public DNS (1.1.1.1 / 8.8.8.8) otherwise.
 */
class WebBlockerVpnService : VpnService() {

    private var tunInterface: ParcelFileDescriptor? = null
    private var readerThread: Thread? = null
    private var forwardPool: ExecutorService? = null
    private val running = AtomicBoolean(false)
    private val writeLock = Any()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                if (SocialBlockApplication.isInitialized()) {
                    SocialBlockApplication.instance.settingsStore.update { it.copy(webBlockerEnabled = false) }
                }
                stopVpn()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RELOAD_RULES -> {
                reloadRules()
                if (!running.get()) {
                    startVpn()
                } else {
                    refreshForegroundNotification()
                }
                return START_STICKY
            }
            else -> {
                reloadRules()
                startVpn()
                return START_STICKY
            }
        }
    }

    private fun reloadRules() {
        if (!SocialBlockApplication.isInitialized()) return
        val app = SocialBlockApplication.instance
        val s = app.settingsStore.current
        app.domainFilter.updateActiveRules(s.webBlockerCategories, s.webBlockerCustomDomains)
    }

    private fun refreshForegroundNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildForegroundNotification())
    }

    private fun startVpn() {
        if (running.getAndSet(true)) return

        val notification = buildForegroundNotification()
        val fgStarted = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)
        if (!fgStarted) {
            running.set(false)
            _isRunning.value = false
            stopSelf()
            return
        }

        try {
            val builder = Builder()
                .setSession("SocialBlock DNS Shield")
                .addAddress(VPN_ADDRESS, 32)
                .addRoute(VPN_DNS, 32)
                .addDnsServer(VPN_DNS)
                .setMtu(1500)
                .setBlocking(true)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            runCatching { builder.addDisallowedApplication(packageName) }

            val pfd = builder.establish()
            if (pfd == null) {
                running.set(false)
                _isRunning.value = false
                stopSelf()
                return
            }

            tunInterface = pfd
            forwardPool = Executors.newFixedThreadPool(8)
            _isRunning.value = true
            runCatching { com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(applicationContext) }

            readerThread = Thread({ runPacketLoop(pfd) }, "SocialBlock-DNS-TUN").apply {
                isDaemon = true
                start()
            }
        } catch (_: Throwable) {
            stopVpn()
            stopSelf()
        }
    }

    private fun runPacketLoop(pfd: ParcelFileDescriptor) {
        // Ensure full 47,600+ adult blocklist finishes loading off the UI thread before filtering
        if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.domainFilter.awaitExtendedRulesLoaded()
            reloadRules()
            if (running.get()) {
                runCatching { refreshForegroundNotification() }
            }
        }

        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val buffer = ByteArray(4096)

        while (running.get()) {
            val length = try {
                input.read(buffer)
            } catch (_: Throwable) {
                break
            }
            if (length <= 0) continue

            val query = DnsPacketCodec.parseIpv4UdpDnsQuery(buffer, length)
            if (query == null) {
                // Fast-reject TCP SYN probes (e.g. Android Private DNS port 853) so netd uses local UDP 53 immediately
                val tcpRst = DnsPacketCodec.buildIpv4TcpRstResponse(buffer, length)
                if (tcpRst != null) {
                    writePacketSafe(output, tcpRst)
                }
                continue
            }

            // Signal browsers (Firefox / Chrome DDR) to respect the local DNS filter instead of bypassing via DoH
            val normalizedQueryDomain = DomainFilter.normalizeDomain(query.domain)
            if (normalizedQueryDomain != null && normalizedQueryDomain in DOH_CANARY_DOMAINS) {
                val nxDns = DnsPacketCodec.buildNxDomainDnsPayload(query.dnsPayload)
                val replyPacket = DnsPacketCodec.buildIpv4UdpResponsePacket(query, nxDns)
                writePacketSafe(output, replyPacket)
                continue
            }

            val domainFilter = if (SocialBlockApplication.isInitialized()) {
                SocialBlockApplication.instance.domainFilter
            } else null

            if (domainFilter != null && domainFilter.isBlocked(query.domain)) {
                val blockedDns = DnsPacketCodec.buildBlockedDnsPayload(query.dnsPayload, query.qType)
                val replyPacket = DnsPacketCodec.buildIpv4UdpResponsePacket(query, blockedDns)
                writePacketSafe(output, replyPacket)
                recordBlockedDomain(query.domain)
            } else {
                val useAdultSafeUpstream = domainFilter?.isAdultBlockingEnabled() == true
                forwardPool?.execute {
                    forwardDnsQuery(query, output, useAdultSafeUpstream)
                }
            }
        }
    }

    private fun recordBlockedDomain(domain: String) {
        val count = blockedCounter.incrementAndGet()
        _blockedCount.value = count
        if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.usageRepository.recordEventAsync(
                platformKey = domain,
                eventType = "app_blocked",
                value = 1
            )
        }
    }

    private fun forwardDnsQuery(
        query: DnsPacketCodec.ParsedDnsQuery,
        output: FileOutputStream,
        useAdultSafeUpstream: Boolean
    ) {
        val upstreams = if (useAdultSafeUpstream) {
            listOf(
                UPSTREAM_DNS_FAMILY,
                UPSTREAM_DNS_FAMILY_FALLBACK,
                UPSTREAM_DNS_CLEANBROWSING_ADULT,
                UPSTREAM_DNS_FALLBACK
            )
        } else {
            listOf(UPSTREAM_DNS, UPSTREAM_DNS_FALLBACK)
        }

        for (upstream in upstreams) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket()
                if (!protect(socket)) return
                socket.soTimeout = UPSTREAM_TIMEOUT_MS

                val upstreamAddr = InetAddress.getByName(upstream)
                val sendPacket = DatagramPacket(
                    query.dnsPayload,
                    query.dnsPayload.size,
                    upstreamAddr,
                    53
                )
                socket.send(sendPacket)

                val respBuf = ByteArray(4096)
                val recvPacket = DatagramPacket(respBuf, respBuf.size)
                socket.receive(recvPacket)

                val dnsResp = respBuf.copyOf(recvPacket.length)
                val replyPacket = DnsPacketCodec.buildIpv4UdpResponsePacket(query, dnsResp)
                writePacketSafe(output, replyPacket)

                if (useAdultSafeUpstream && DnsPacketCodec.isZeroSinkholeResponse(dnsResp)) {
                    recordBlockedDomain(query.domain)
                }
                return
            } catch (_: Throwable) {
                // Retry with fallback upstream DNS
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    private fun writePacketSafe(output: FileOutputStream, packet: ByteArray) {
        synchronized(writeLock) {
            if (!running.get()) return
            runCatching { output.write(packet) }
        }
    }

    private fun stopVpn() {
        running.set(false)
        _isRunning.value = false
        runCatching { tunInterface?.close() }
        tunInterface = null
        runCatching { readerThread?.interrupt() }
        readerThread = null
        runCatching { forwardPool?.shutdownNow() }
        forwardPool = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { com.neosparkx.socialblock.widget.refreshAllSocialBlockWidgets(applicationContext) }
    }

    override fun onRevoke() {
        stopVpn()
        if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.settingsStore.update { it.copy(webBlockerEnabled = false) }
        }
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun buildForegroundNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WebBlockerVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val activeCount = if (SocialBlockApplication.isInitialized()) {
            SocialBlockApplication.instance.domainFilter.getActiveDomainCount()
        } else 0
        val formattedCount = NumberFormat.getIntegerInstance().format(activeCount)

        return NotificationCompat.Builder(this, SocialBlockApplication.CHANNEL_VPN)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(trCtx(this, "SocialBlock DNS Shield Active"))
            .setContentText(trCtx(this, "Filtering $formattedCount domains locally on device"))
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, trCtx(this, "Pause"), stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.neosparkx.socialblock.VPN_START"
        const val ACTION_STOP = "com.neosparkx.socialblock.VPN_STOP"
        const val ACTION_RELOAD_RULES = "com.neosparkx.socialblock.VPN_RELOAD"

        private const val VPN_ADDRESS = "10.215.173.1"
        private const val VPN_DNS = "10.215.173.2"
        private const val UPSTREAM_DNS = "1.1.1.1"
        private const val UPSTREAM_DNS_FALLBACK = "8.8.8.8"
        private const val UPSTREAM_DNS_FAMILY = "1.1.1.3"
        private const val UPSTREAM_DNS_FAMILY_FALLBACK = "1.0.0.3"
        private const val UPSTREAM_DNS_CLEANBROWSING_ADULT = "185.228.168.10"
        private const val UPSTREAM_TIMEOUT_MS = 3000
        private const val NOTIFICATION_ID = 4101

        private val DOH_CANARY_DOMAINS = setOf(
            "use-application-dns.net",
            "_dns.resolver.arpa",
            "mask.icloud.com",
            "mask-h2.icloud.com"
        )

        private val blockedCounter = AtomicLong(0L)
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _blockedCount = MutableStateFlow(0L)
        val blockedCount: StateFlow<Long> = _blockedCount.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, WebBlockerVpnService::class.java).setAction(ACTION_START)
            // Android 12 (API 31+) throws ForegroundServiceStartNotAllowedException if launched
            // outside an allowed foreground/boot exemption window; catch safely.
            runCatching { context.startForegroundService(intent) }
        }

        fun reload(context: Context) {
            if (_isRunning.value) {
                val intent = Intent(context, WebBlockerVpnService::class.java).setAction(ACTION_RELOAD_RULES)
                runCatching { context.startService(intent) }
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, WebBlockerVpnService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}
