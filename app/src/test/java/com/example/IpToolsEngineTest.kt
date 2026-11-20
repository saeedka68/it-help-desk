package com.example

import com.example.data.network.DnsRecordType
import com.example.data.network.IpToolsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IpToolsEngineTest {

    @Test
    fun `subnet calculator handles standard slash-24 CIDR accurately`() {
        val result = IpToolsEngine.calculateSubnet("192.168.10.25/24").getOrThrow()
        assertEquals("192.168.10.0", result.networkAddress)
        assertEquals("192.168.10.255", result.broadcastAddress)
        assertEquals("255.255.255.0", result.subnetMask)
        assertEquals("0.0.0.255", result.wildcardMask)
        assertEquals("192.168.10.1", result.firstUsableHost)
        assertEquals("192.168.10.254", result.lastUsableHost)
        assertEquals(256L, result.totalAddresses)
        assertEquals(254L, result.usableHosts)
        assertEquals("Class C", result.ipClass)
        assertTrue(result.addressTypeFa.contains("RFC 1918"))
        assertEquals("11111111.11111111.11111111.00000000", result.binaryMask)
    }

    @Test
    fun `subnet calculator handles separate IP and subnet mask as well as slash-31 and slash-32`() {
        val withMask = IpToolsEngine.calculateSubnet("10.20.30.40", "255.255.252.0").getOrThrow()
        assertEquals(22, withMask.cidrPrefix)
        assertEquals("10.20.28.0", withMask.networkAddress)
        assertEquals("10.20.31.255", withMask.broadcastAddress)
        assertEquals(1024L, withMask.totalAddresses)
        assertEquals(1022L, withMask.usableHosts)
        assertEquals("Class A", withMask.ipClass)

        val slash31 = IpToolsEngine.calculateSubnet("172.16.5.4/31").getOrThrow()
        assertEquals(2L, slash31.usableHosts)
        assertEquals("172.16.5.4", slash31.firstUsableHost)
        assertEquals("172.16.5.5", slash31.lastUsableHost)

        val slash32 = IpToolsEngine.calculateSubnet("8.8.8.8/32").getOrThrow()
        assertEquals(1L, slash32.usableHosts)
        assertEquals("8.8.8.8", slash32.networkAddress)
        assertEquals("8.8.8.8", slash32.firstUsableHost)
        assertEquals("8.8.8.8", slash32.lastUsableHost)
        assertTrue(slash32.addressTypeFa.contains("Public"))
    }

    @Test
    fun `subnet calculator rejects invalid IPs, prefixes, and non-contiguous masks`() {
        assertTrue(IpToolsEngine.calculateSubnet("999.1.1.1/24").isFailure)
        assertTrue(IpToolsEngine.calculateSubnet("192.168.1.1/33").isFailure)
        assertTrue(IpToolsEngine.calculateSubnet("192.168.1.1", "255.0.255.0").isFailure)
        assertTrue(IpToolsEngine.calculateSubnet("").isFailure)
        assertTrue(IpToolsEngine.calculateSubnet("192.168.1.1/24", "255.255.255.0").isFailure)
    }

    @Test
    fun `host validation blocks injection characters and validates domains and IPs`() {
        assertTrue(IpToolsEngine.isValidHostOrIp("8.8.8.8"))
        assertTrue(IpToolsEngine.isValidHostOrIp("api.github.com"))
        assertTrue(IpToolsEngine.isValidHostOrIp("192.168.1.1"))
        assertFalse(IpToolsEngine.isValidHostOrIp("8.8.8.8; rm -rf /"))
        assertFalse(IpToolsEngine.isValidHostOrIp("google.com && ls"))
        assertFalse(IpToolsEngine.isValidHostOrIp(""))
    }

    @Test
    fun `ping, doh, and traceroute parsers extract structured fields accurately`() {
        val pingLine = "64 bytes from 8.8.8.8: icmp_seq=2 ttl=118 time=14.6 ms"
        assertEquals(14.6, IpToolsEngine.parsePingRttMs(pingLine)!!, 0.01)
        assertEquals(2, IpToolsEngine.parsePingSeq(pingLine))

        val dohJson = """
            {
              "Status": 0,
              "Answer": [
                {"name": "example.com.", "type": 1, "TTL": 300, "data": "93.184.216.34"}
              ]
            }
        """.trimIndent()
        val parsedDns = IpToolsEngine.parseDohJsonResponse(
            rawJson = dohJson,
            fallbackQuery = "example.com",
            recordType = DnsRecordType.A,
            providerLabel = "Cloudflare DoH"
        )
        assertEquals(1, parsedDns.records.size)
        assertEquals("93.184.216.34", parsedDns.records.first().data)
        assertEquals(300, parsedDns.records.first().ttlSeconds)
        assertEquals("A", parsedDns.records.first().type)

        val hop1 = IpToolsEngine.parseTracerouteProbeOutput(
            ttl = 1,
            destIp = "1.1.1.1",
            lines = listOf("From 192.168.1.1 icmp_seq=1 Time to live exceeded"),
            fallbackRttMs = 4.2
        )
        assertFalse(hop1.isTimeout)
        assertFalse(hop1.isDestinationReached)
        assertEquals("192.168.1.1", hop1.hopIp)

        val hopDest = IpToolsEngine.parseTracerouteProbeOutput(
            ttl = 5,
            destIp = "1.1.1.1",
            lines = listOf("64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time=18.3 ms"),
            fallbackRttMs = 20.0
        )
        assertTrue(hopDest.isDestinationReached)
        assertEquals("1.1.1.1", hopDest.hopIp)
        assertEquals(18.3, hopDest.rttMs!!, 0.01)

        val hopTimeout = IpToolsEngine.parseTracerouteProbeOutput(
            ttl = 3,
            destIp = "1.1.1.1",
            lines = emptyList(),
            fallbackRttMs = 2000.0
        )
        assertTrue(hopTimeout.isTimeout)
        assertNull(hopTimeout.hopIp)

        assertNotNull(IpToolsEngine.toReverseArpaIfIp("8.8.4.4"))
        assertEquals("4.4.8.8.in-addr.arpa", IpToolsEngine.toReverseArpaIfIp("8.8.4.4"))
    }
}
