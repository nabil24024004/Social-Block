package com.neosparkx.socialblock

import com.neosparkx.socialblock.blocker.DnsPacketCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsPacketCodecTest {

    private fun buildSampleIpv4UdpDnsQuery(
        domain: String,
        qType: Int = 1,
        txId: Int = 0x1234,
        includeEdns0Opt: Boolean = false
    ): ByteArray {
        val dnsOut = ArrayList<Byte>()
        // Header (12 bytes)
        dnsOut.add(((txId ushr 8) and 0xFF).toByte())
        dnsOut.add((txId and 0xFF).toByte())
        dnsOut.add(0x01) // RD = 1
        dnsOut.add(0x00)
        dnsOut.add(0x00); dnsOut.add(0x01) // QDCOUNT = 1
        dnsOut.add(0x00); dnsOut.add(0x00) // ANCOUNT
        dnsOut.add(0x00); dnsOut.add(0x00) // NSCOUNT
        dnsOut.add(0x00); dnsOut.add(if (includeEdns0Opt) 0x01 else 0x00) // ARCOUNT
        // QNAME
        for (label in domain.split('.')) {
            dnsOut.add(label.length.toByte())
            for (ch in label) dnsOut.add(ch.code.toByte())
        }
        dnsOut.add(0x00)
        // QTYPE + QCLASS (IN = 1)
        dnsOut.add(((qType ushr 8) and 0xFF).toByte())
        dnsOut.add((qType and 0xFF).toByte())
        dnsOut.add(0x00); dnsOut.add(0x01)

        // Optional 11-byte EDNS0 OPT pseudo-RR (sent by Android 12-16 netd)
        if (includeEdns0Opt) {
            dnsOut.add(0x00) // Root name
            dnsOut.add(0x00); dnsOut.add(0x29) // TYPE = OPT (41)
            dnsOut.add(0x10); dnsOut.add(0x00) // UDP payload size = 4096
            dnsOut.add(0x00); dnsOut.add(0x00); dnsOut.add(0x00); dnsOut.add(0x00) // Extended RCODE & flags
            dnsOut.add(0x00); dnsOut.add(0x00) // RDLENGTH = 0
        }

        val dnsBytes = dnsOut.toByteArray()
        val udpLen = 8 + dnsBytes.size
        val totalLen = 20 + udpLen
        val pkt = ByteArray(totalLen)
        pkt[0] = 0x45.toByte()
        pkt[2] = ((totalLen ushr 8) and 0xFF).toByte()
        pkt[3] = (totalLen and 0xFF).toByte()
        pkt[8] = 64
        pkt[9] = 17 // UDP
        // Src IP: 10.215.173.1
        pkt[12] = 10; pkt[13] = 215.toByte(); pkt[14] = 173.toByte(); pkt[15] = 1
        // Dst IP: 10.215.173.2
        pkt[16] = 10; pkt[17] = 215.toByte(); pkt[18] = 173.toByte(); pkt[19] = 2
        // Src Port 54321 -> Dst Port 53
        pkt[20] = ((54321 ushr 8) and 0xFF).toByte()
        pkt[21] = (54321 and 0xFF).toByte()
        pkt[22] = 0; pkt[23] = 53
        pkt[24] = ((udpLen ushr 8) and 0xFF).toByte()
        pkt[25] = (udpLen and 0xFF).toByte()
        System.arraycopy(dnsBytes, 0, pkt, 28, dnsBytes.size)
        return pkt
    }

    @Test
    fun parseAndSynthesizeBlockedARecord() {
        val raw = buildSampleIpv4UdpDnsQuery("www.pornhub.com", qType = 1, txId = 0xABCD)
        val parsed = DnsPacketCodec.parseIpv4UdpDnsQuery(raw)
        assertNotNull(parsed)
        parsed!!
        assertEquals("www.pornhub.com", parsed.domain)
        assertEquals(1, parsed.qType)
        assertEquals(0xABCD, parsed.transactionId)
        assertEquals(54321, parsed.srcPort)
        assertEquals(53, parsed.dstPort)

        val blockedDns = DnsPacketCodec.buildBlockedDnsPayload(parsed.dnsPayload, parsed.qType)
        // Response flag set (QR=1), ANCOUNT=1, trailing 4 bytes = 0.0.0.0
        assertTrue((blockedDns[2].toInt() and 0x80) != 0)
        assertEquals(1, blockedDns[7].toInt() and 0xFF)
        assertArrayEquals(byteArrayOf(0, 0, 0, 0), blockedDns.copyOfRange(blockedDns.size - 4, blockedDns.size))
        assertTrue(DnsPacketCodec.isZeroSinkholeResponse(blockedDns))

        val respPkt = DnsPacketCodec.buildIpv4UdpResponsePacket(parsed, blockedDns)
        // Swapped IPs & Ports
        assertArrayEquals(parsed.dstIp, respPkt.copyOfRange(12, 16))
        assertArrayEquals(parsed.srcIp, respPkt.copyOfRange(16, 20))
        val respSrcPort = ((respPkt[20].toInt() and 0xFF) shl 8) or (respPkt[21].toInt() and 0xFF)
        val respDstPort = ((respPkt[22].toInt() and 0xFF) shl 8) or (respPkt[23].toInt() and 0xFF)
        assertEquals(53, respSrcPort)
        assertEquals(54321, respDstPort)

        // Verify IPv4 checksum recomputation matches embedded header checksum
        val embedded = ((respPkt[10].toInt() and 0xFF) shl 8) or (respPkt[11].toInt() and 0xFF)
        val recomputed = DnsPacketCodec.computeIpv4HeaderChecksum(respPkt, 0, 20)
        assertEquals(recomputed, embedded)
    }

    @Test
    fun stripsEdns0OptRecordWhenSynthesizingBlockedResponses() {
        val rawA = buildSampleIpv4UdpDnsQuery("www.xvideos.com", qType = 1, txId = 0x2222, includeEdns0Opt = true)
        val parsedA = DnsPacketCodec.parseIpv4UdpDnsQuery(rawA)!!
        val questionEnd = DnsPacketCodec.findQuestionEnd(parsedA.dnsPayload)
        // Query has 11 extra EDNS0 OPT bytes beyond questionEnd
        assertEquals(parsedA.dnsPayload.size - 11, questionEnd)

        val blockedA = DnsPacketCodec.buildBlockedDnsPayload(parsedA.dnsPayload, parsedA.qType)
        // Blocked A response MUST be questionEnd + 16 (no OPT garbage before the Answer RR!)
        assertEquals(questionEnd + 16, blockedA.size)
        assertEquals(0xC0.toByte(), blockedA[questionEnd])
        assertEquals(0x0C.toByte(), blockedA[questionEnd + 1])
        assertEquals(0, blockedA[11].toInt() and 0xFF) // ARCOUNT = 0
        assertTrue(DnsPacketCodec.isZeroSinkholeResponse(blockedA))

        val rawHttps = buildSampleIpv4UdpDnsQuery("www.xvideos.com", qType = 65, txId = 0x3333, includeEdns0Opt = true)
        val parsedHttps = DnsPacketCodec.parseIpv4UdpDnsQuery(rawHttps)!!
        val blockedHttps = DnsPacketCodec.buildBlockedDnsPayload(parsedHttps.dnsPayload, parsedHttps.qType)
        assertEquals(questionEnd, blockedHttps.size)
        assertEquals(3, blockedHttps[3].toInt() and 0x0F) // RCODE = NXDOMAIN
        assertEquals(0, blockedHttps[11].toInt() and 0xFF) // ARCOUNT = 0
        assertFalse(DnsPacketCodec.isZeroSinkholeResponse(blockedHttps))
    }

    @Test
    fun synthesizeNxDomainForAAAA() {
        val raw = buildSampleIpv4UdpDnsQuery("xhamster.com", qType = 28)
        val parsed = DnsPacketCodec.parseIpv4UdpDnsQuery(raw)!!
        val nx = DnsPacketCodec.buildBlockedDnsPayload(parsed.dnsPayload, parsed.qType)
        // RCODE = 3 (NXDOMAIN)
        assertEquals(3, nx[3].toInt() and 0x0F)
        assertEquals(0, nx[7].toInt() and 0xFF)
    }

    @Test
    fun synthesizesTcpRstForPrivateDnsSynProbe() {
        val syn = ByteArray(40)
        syn[0] = 0x45.toByte()
        syn[2] = 0; syn[3] = 40
        syn[8] = 64
        syn[9] = 6 // TCP
        syn[12] = 10; syn[13] = 215.toByte(); syn[14] = 173.toByte(); syn[15] = 1
        syn[16] = 10; syn[17] = 215.toByte(); syn[18] = 173.toByte(); syn[19] = 2
        // Src port 45000 -> Dst port 853 (DoT)
        syn[20] = ((45000 ushr 8) and 0xFF).toByte(); syn[21] = (45000 and 0xFF).toByte()
        syn[22] = ((853 ushr 8) and 0xFF).toByte(); syn[23] = (853 and 0xFF).toByte()
        // Client SEQ = 100
        syn[27] = 100
        syn[32] = 0x50.toByte()
        syn[33] = 0x02 // SYN

        val rst = DnsPacketCodec.buildIpv4TcpRstResponse(syn)
        assertNotNull(rst)
        rst!!
        assertEquals(40, rst.size)
        assertEquals(6, rst[9].toInt() and 0xFF)
        // Src port 853 -> Dst port 45000
        assertEquals(853, ((rst[20].toInt() and 0xFF) shl 8) or (rst[21].toInt() and 0xFF))
        assertEquals(45000, ((rst[22].toInt() and 0xFF) shl 8) or (rst[23].toInt() and 0xFF))
        // ACK = 101, Flags = RST | ACK (0x14)
        assertEquals(101, rst[31].toInt() and 0xFF)
        assertEquals(0x14, rst[33].toInt() and 0xFF)
        // Valid IPv4 checksum
        val ipSum = ((rst[10].toInt() and 0xFF) shl 8) or (rst[11].toInt() and 0xFF)
        assertEquals(DnsPacketCodec.computeIpv4HeaderChecksum(rst, 0, 20), ipSum)
    }
}
