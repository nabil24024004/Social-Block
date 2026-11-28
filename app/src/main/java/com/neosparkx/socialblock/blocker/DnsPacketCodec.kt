package com.neosparkx.socialblock.blocker

/**
 * Pure Kotlin IPv4 + UDP + DNS packet parser & synthesizer.
 * - Parses QNAME & QTYPE from incoming IPv4 UDP DNS query packets (including EDNS0 queries).
 * - Synthesizes RFC-compliant blocked 0.0.0.0 (A) or NXDOMAIN (AAAA/HTTPS/SVCB/etc.) DNS reply
 *   packets with trailing EDNS0/Additional sections properly stripped before Answer RR insertion.
 * - Synthesizes IPv4 TCP RST+ACK replies for Private DNS (port 853) / TCP DNS SYN probes so
 *   Android netd falls back to local UDP 53 instantaneously without stalling.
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
        if (udpLen < 20) return null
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
     * Finds the byte offset immediately after the first DNS Question entry (QNAME + QTYPE + QCLASS),
     * excluding any trailing EDNS0 OPT / Additional records sent by Android's DnsResolver.
     */
    fun findQuestionEnd(dns: ByteArray): Int {
        if (dns.size < 13) return dns.size
        var offset = 12
        var guard = 0
        while (offset < dns.size && guard++ < 128) {
            val len = dns[offset].toInt() and 0xFF
            if (len == 0) {
                offset += 1
                break
            }
            if ((len and 0xC0) != 0) {
                offset += 2
                break
            }
            offset += 1 + len
        }
        val end = offset + 4 // QTYPE (2) + QCLASS (2)
        return if (end in 12..dns.size) end else dns.size
    }

    /**
     * Builds an RFC-compliant DNS NXDOMAIN response payload for a blocked domain,
     * stripping any EDNS0 OPT additional records cleanly.
     */
    fun buildNxDomainDnsPayload(queryDns: ByteArray): ByteArray {
        if (queryDns.size < 12) return queryDns.copyOf()
        val questionEnd = findQuestionEnd(queryDns)
        val response = queryDns.copyOf(questionEnd)
        // QR=1 (response), OPCODE=0, AA=0, TC=0, RD=copied, RA=1, RCODE=3 (NXDOMAIN)
        val rdBit = queryDns[2].toInt() and 0x01
        response[2] = (0x80 or rdBit).toByte()
        response[3] = 0x83.toByte() // RA=1, RCODE=3 (NXDOMAIN)
        // QDCOUNT = 1, ANCOUNT = 0, NSCOUNT = 0, ARCOUNT = 0
        response[4] = 0
        response[5] = 1
        response[6] = 0
        response[7] = 0
        response[8] = 0
        response[9] = 0
        response[10] = 0
        response[11] = 0
        return response
    }

    /**
     * Builds an RFC-compliant DNS A-record 0.0.0.0 sinkhole response payload when QTYPE == A (1),
     * or NXDOMAIN otherwise (AAAA, HTTPS, SVCB, etc.). Strips any trailing EDNS0 OPT record
     * before appending the Answer RR so Android 12-16 netd never rejects the response as FORMERR.
     */
    fun buildBlockedDnsPayload(queryDns: ByteArray, qType: Int): ByteArray {
        if (qType != 1) return buildNxDomainDnsPayload(queryDns)
        if (queryDns.size < 12) return queryDns.copyOf()
        val questionEnd = findQuestionEnd(queryDns)
        val out = ByteArray(questionEnd + 16)
        System.arraycopy(queryDns, 0, out, 0, questionEnd)
        val rdBit = queryDns[2].toInt() and 0x01
        out[2] = (0x80 or rdBit).toByte()
        out[3] = 0x80.toByte() // RA=1, NOERROR
        // QDCOUNT = 1, ANCOUNT = 1, NSCOUNT = 0, ARCOUNT = 0
        out[4] = 0
        out[5] = 1
        out[6] = 0
        out[7] = 1
        out[8] = 0
        out[9] = 0
        out[10] = 0
        out[11] = 0
        // Answer RR pointing to QNAME at offset 12 (0xC00C)
        val p = questionEnd
        out[p] = 0xC0.toByte()
        out[p + 1] = 0x0C.toByte()
        // TYPE A (0x0001)
        out[p + 2] = 0x00
        out[p + 3] = 0x01
        // CLASS IN (0x0001)
        out[p + 4] = 0x00
        out[p + 5] = 0x01
        // TTL = 5 seconds (fast recovery if user pauses blocker or removes domain)
        out[p + 6] = 0x00
        out[p + 7] = 0x00
        out[p + 8] = 0x00
        out[p + 9] = 0x05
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
     * Checks whether an upstream DNS response (e.g. from Cloudflare 1.1.1.3 Family DNS)
     * returned an explicit 0.0.0.0 (A) or :: (AAAA) sinkhole answer.
     */
    fun isZeroSinkholeResponse(dnsResponse: ByteArray): Boolean {
        if (dnsResponse.size < 12) return false
        val anCount = readU16(dnsResponse, 6)
        if (anCount < 1) return false
        var offset = findQuestionEnd(dnsResponse)
        for (i in 0 until anCount) {
            if (offset >= dnsResponse.size) return false
            // Skip NAME (either pointer 0xC0xx or label sequence)
            var guard = 0
            while (offset < dnsResponse.size && guard++ < 128) {
                val len = dnsResponse[offset].toInt() and 0xFF
                if (len == 0) {
                    offset += 1
                    break
                }
                if ((len and 0xC0) == 0xC0) {
                    offset += 2
                    break
                }
                offset += 1 + len
            }
            if (offset + 10 > dnsResponse.size) return false
            val rType = readU16(dnsResponse, offset)
            val rdLength = readU16(dnsResponse, offset + 8)
            val rDataOffset = offset + 10
            if (rDataOffset + rdLength > dnsResponse.size) return false
            if (rType == 1 && rdLength == 4) {
                if (dnsResponse[rDataOffset] == 0.toByte() &&
                    dnsResponse[rDataOffset + 1] == 0.toByte() &&
                    dnsResponse[rDataOffset + 2] == 0.toByte() &&
                    dnsResponse[rDataOffset + 3] == 0.toByte()
                ) {
                    return true
                }
            } else if (rType == 28 && rdLength == 16) {
                var allZero = true
                for (b in 0 until 16) {
                    if (dnsResponse[rDataOffset + b] != 0.toByte()) {
                        allZero = false
                        break
                    }
                }
                if (allZero) return true
            }
            offset = rDataOffset + rdLength
        }
        return false
    }

    /**
     * Synthesizes an IPv4 TCP RST+ACK reply for incoming TCP SYN probes destined for the local
     * VPN DNS IP (such as Android Private DNS automatic mode probing TCP port 853).
     * Returns null if the packet is not an IPv4 TCP SYN.
     */
    fun buildIpv4TcpRstResponse(packet: ByteArray, length: Int = packet.size): ByteArray? {
        if (length < 40) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 20) return null
        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 6) return null // TCP only

        val tcpFlags = packet[ihl + 13].toInt() and 0xFF
        val isSynOnly = (tcpFlags and 0x02) != 0 && (tcpFlags and 0x10) == 0
        if (!isSynOnly) return null

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val srcPort = readU16(packet, ihl)
        val dstPort = readU16(packet, ihl + 2)
        val clientSeq = readU32(packet, ihl + 4)

        val ipHeaderLen = 20
        val tcpHeaderLen = 20
        val totalLen = ipHeaderLen + tcpHeaderLen
        val resp = ByteArray(totalLen)

        // IPv4 Header
        resp[0] = 0x45.toByte()
        resp[1] = 0x00
        writeU16(resp, 2, totalLen)
        writeU16(resp, 4, (clientSeq and 0xFFFF).toInt())
        resp[6] = 0x40.toByte() // Don't fragment
        resp[7] = 0x00
        resp[8] = 64.toByte()
        resp[9] = 6.toByte() // TCP
        System.arraycopy(dstIp, 0, resp, 12, 4) // Src = original Dst
        System.arraycopy(srcIp, 0, resp, 16, 4) // Dst = original Src
        writeU16(resp, 10, computeIpv4HeaderChecksum(resp, 0, ipHeaderLen))

        // TCP Header
        writeU16(resp, ipHeaderLen, dstPort)
        writeU16(resp, ipHeaderLen + 2, srcPort)
        writeU32(resp, ipHeaderLen + 4, 0L)
        writeU32(resp, ipHeaderLen + 8, (clientSeq + 1L) and 0xFFFFFFFFL)
        resp[ipHeaderLen + 12] = 0x50.toByte() // Data offset = 5 (20 bytes)
        resp[ipHeaderLen + 13] = 0x14.toByte() // RST | ACK
        writeU16(resp, ipHeaderLen + 14, 0) // Window = 0
        writeU16(resp, ipHeaderLen + 16, 0) // Checksum placeholder
        writeU16(resp, ipHeaderLen + 18, 0) // Urgent pointer

        val tcpChecksum = computeTcpChecksum(resp, dstIp, srcIp, ipHeaderLen, tcpHeaderLen)
        writeU16(resp, ipHeaderLen + 16, tcpChecksum)
        return resp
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

    fun computeTcpChecksum(
        packet: ByteArray,
        srcIp: ByteArray,
        dstIp: ByteArray,
        tcpOffset: Int,
        tcpLen: Int
    ): Int {
        var sum = 0
        sum += readU16(srcIp, 0) + readU16(srcIp, 2)
        sum += readU16(dstIp, 0) + readU16(dstIp, 2)
        sum += 6 // TCP protocol
        sum += tcpLen

        var i = 0
        while (i + 1 < tcpLen) {
            if (i != 16) {
                sum += readU16(packet, tcpOffset + i)
            }
            i += 2
        }
        if (tcpLen % 2 != 0) {
            sum += (packet[tcpOffset + tcpLen - 1].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }

    private fun readU16(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    private fun readU32(buf: ByteArray, offset: Int): Long =
        ((buf[offset].toLong() and 0xFF) shl 24) or
            ((buf[offset + 1].toLong() and 0xFF) shl 16) or
            ((buf[offset + 2].toLong() and 0xFF) shl 8) or
            (buf[offset + 3].toLong() and 0xFF)

    private fun writeU16(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }

    private fun writeU32(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = ((value ushr 24) and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 3] = (value and 0xFF).toByte()
    }
}
