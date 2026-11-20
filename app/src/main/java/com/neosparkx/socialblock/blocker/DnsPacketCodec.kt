package com.neosparkx.socialblock.blocker

/**
 * Pure Kotlin IPv4 + UDP + DNS packet parser & synthesizer (reconstructed from Lie/jb; & WebBlockerVpnService).
 * - Parses QNAME & QTYPE from incoming IPv4 UDP DNS query packets.
 * - Synthesizes blocked NXDOMAIN or 0.0.0.0 DNS reply packets with valid IPv4 header checksums.
 * - Wraps forwarded upstream DNS responses back into swapped IPv4/UDP packets for the TUN interface.
 */
object DnsPacketCodec {

    data class ParsedDnsQuery(
        val ipHeaderLen: Int,
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val dnsPayload: ByteArray,
        val transactionId: Int,
        val domain: String,
        val qType: Int
    )

    fun parseIpv4UdpDnsQuery(packet: ByteArray, length: Int = packet.size): ParsedDnsQuery? {
        if (length < 28) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null

        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8 + 12) return null

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return null // UDP only

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val srcPort = readU16(packet, ihl)
        val dstPort = readU16(packet, ihl + 2)
        if (dstPort != 53) return null

        val udpLen = readU16(packet, ihl + 4)
        val dnsStart = ihl + 8
        val dnsLen = minOf(udpLen - 8, length - dnsStart)
        if (dnsLen < 12) return null

        val dnsPayload = packet.copyOfRange(dnsStart, dnsStart + dnsLen)
        val txId = readU16(dnsPayload, 0)
        val parsed = extractQuestion(dnsPayload) ?: return null

        return ParsedDnsQuery(
            ipHeaderLen = ihl,
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = srcPort,
            dstPort = dstPort,
            dnsPayload = dnsPayload,
            transactionId = txId,
            domain = parsed.first,
            qType = parsed.second
        )
    }

    /**
     * Parses DNS QNAME & QTYPE starting at offset 12 of a DNS message.
     */
    fun extractQuestion(dns: ByteArray): Pair<String, Int>? {
        if (dns.size < 13) return null
        val qdCount = readU16(dns, 4)
        if (qdCount < 1) return null

        val labels = StringBuilder()
        var offset = 12
        var guard = 0
        while (offset < dns.size && guard++ < 128) {
            val len = dns[offset].toInt() and 0xFF
            if (len == 0) {
                offset += 1
                break
            }
            if ((len and 0xC0) != 0) return null // compression pointer unexpected in single query
            offset += 1
            if (offset + len > dns.size) return null
            if (labels.isNotEmpty()) labels.append('.')
            for (i in 0 until len) {
                labels.append((dns[offset + i].toInt() and 0xFF).toChar())
            }
            offset += len
        }
        if (labels.isEmpty() || offset + 4 > dns.size) return null
        val qType = readU16(dns, offset)
        return labels.toString().lowercase() to qType
    }

    /**
     * Builds a DNS NXDOMAIN response payload for a blocked domain.
     */
    fun buildNxDomainDnsPayload(queryDns: ByteArray): ByteArray {
        val response = queryDns.copyOf()
        if (response.size < 12) return response
        // QR=1 (response), OPCODE=0, AA=0, TC=0, RD=copied, RA=1, RCODE=3 (NXDOMAIN)
        val rdBit = queryDns[2].toInt() and 0x01
        response[2] = (0x80 or rdBit).toByte()
        response[3] = 0x83.toByte() // RA=1, RCODE=3 (NXDOMAIN)
        // ANCOUNT = 0, NSCOUNT = 0, ARCOUNT = 0
        response[6] = 0
        response[7] = 0
        response[8] = 0
        response[9] = 0
        response[10] = 0
        response[11] = 0
        return response
    }

    /**
     * Builds a DNS A-record 0.0.0.0 sinkhole response payload when QTYPE == A (1),
     * or NXDOMAIN otherwise.
     */
    fun buildBlockedDnsPayload(queryDns: ByteArray, qType: Int): ByteArray {
        if (qType != 1) return buildNxDomainDnsPayload(queryDns)
        val out = ByteArray(queryDns.size + 16)
        System.arraycopy(queryDns, 0, out, 0, queryDns.size)
        val rdBit = queryDns[2].toInt() and 0x01
        out[2] = (0x80 or rdBit).toByte()
        out[3] = 0x80.toByte() // RA=1, NOERROR
        // ANCOUNT = 1
        out[6] = 0
        out[7] = 1
        out[8] = 0
        out[9] = 0
        out[10] = 0
        out[11] = 0
        // Answer RR pointing to QNAME at offset 12 (0xC00C)
        val p = queryDns.size
        out[p] = 0xC0.toByte()
        out[p + 1] = 0x0C.toByte()
        // TYPE A (0x0001)
        out[p + 2] = 0x00
        out[p + 3] = 0x01
        // CLASS IN (0x0001)
        out[p + 4] = 0x00
        out[p + 5] = 0x01
        // TTL = 60 seconds
        out[p + 6] = 0x00
        out[p + 7] = 0x00
        out[p + 8] = 0x00
        out[p + 9] = 0x3C
        // RDLENGTH = 4
        out[p + 10] = 0x00
        out[p + 11] = 0x04
        // RDATA = 0.0.0.0
        out[p + 12] = 0
        out[p + 13] = 0
        out[p + 14] = 0
        out[p + 15] = 0
        return out
    }

    /**
     * Wraps a DNS response payload into a complete IPv4+UDP packet with source/destination swapped
     * relative to the original query, and computes valid IPv4 & UDP checksums.
     */
    fun buildIpv4UdpResponsePacket(query: ParsedDnsQuery, dnsResponse: ByteArray): ByteArray {
        val ipHeaderLen = 20
        val udpLen = 8 + dnsResponse.size
        val totalLen = ipHeaderLen + udpLen
        val packet = ByteArray(totalLen)

        // IPv4 Header
        packet[0] = 0x45.toByte() // Version 4, IHL 5 (20 bytes)
        packet[1] = 0x00
        writeU16(packet, 2, totalLen)
        writeU16(packet, 4, query.transactionId)
        packet[6] = 0x40.toByte() // Don't fragment
        packet[7] = 0x00
        packet[8] = 64.toByte() // TTL
        packet[9] = 17.toByte() // Protocol UDP
        // Checksum initially 0 at bytes 10..11
        System.arraycopy(query.dstIp, 0, packet, 12, 4) // Src = original Dst
        System.arraycopy(query.srcIp, 0, packet, 16, 4) // Dst = original Src

        val ipChecksum = computeIpv4HeaderChecksum(packet, 0, ipHeaderLen)
        writeU16(packet, 10, ipChecksum)

        // UDP Header
        writeU16(packet, ipHeaderLen, query.dstPort)     // Src port = 53
        writeU16(packet, ipHeaderLen + 2, query.srcPort) // Dst port = client port
        writeU16(packet, ipHeaderLen + 4, udpLen)
        writeU16(packet, ipHeaderLen + 6, 0) // Checksum calculated below

        System.arraycopy(dnsResponse, 0, packet, ipHeaderLen + 8, dnsResponse.size)

        val udpChecksum = computeUdpChecksum(packet, query.dstIp, query.srcIp, ipHeaderLen, udpLen)
        writeU16(packet, ipHeaderLen + 6, udpChecksum)

        return packet
    }

    fun computeIpv4HeaderChecksum(buf: ByteArray, offset: Int, length: Int): Int {
        var sum = 0
        var i = offset
        while (i < offset + length) {
            if (i != offset + 10) {
                sum += readU16(buf, i)
            }
            i += 2
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }

    fun computeUdpChecksum(
        packet: ByteArray,
        srcIp: ByteArray,
        dstIp: ByteArray,
        udpOffset: Int,
        udpLen: Int
    ): Int {
        var sum = 0
        // Pseudo-header
        sum += readU16(srcIp, 0) + readU16(srcIp, 2)
        sum += readU16(dstIp, 0) + readU16(dstIp, 2)
        sum += 17 // UDP protocol
        sum += udpLen

        var i = 0
        while (i + 1 < udpLen) {
            if (i != 6) {
                sum += readU16(packet, udpOffset + i)
            }
            i += 2
        }
        if (udpLen % 2 != 0) {
            sum += (packet[udpOffset + udpLen - 1].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val res = sum.inv() and 0xFFFF
        return if (res == 0) 0xFFFF else res
    }

    private fun readU16(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    private fun writeU16(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }
}
