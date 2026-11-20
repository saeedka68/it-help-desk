package com.example

import com.example.data.network.BlacklistSourceStatus
import com.example.data.network.DnsRecordType
import com.example.data.network.IpToolsEngine
import kotlinx.coroutines.runBlocking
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

    @Test
    fun `whois RDAP and raw WHOIS parsers extract registrar, dates, nameservers, IP range and ASN`() {
        val domainRdap = """
            {
              "ldhName": "github.com",
              "status": ["client delete prohibited", "client transfer prohibited"],
              "events": [
                {"eventAction": "registration", "eventDate": "2007-10-09T18:20:50Z"},
                {"eventAction": "expiration", "eventDate": "2026-10-09T18:20:50Z"}
              ],
              "nameservers": [
                {"ldhName": "DNS1.P08.NSONE.NET"},
                {"ldhName": "DNS2.P08.NSONE.NET"}
              ],
              "secureDNS": {"delegationSigned": false},
              "entities": [
                {
                  "roles": ["registrar"],
                  "vcardArray": ["vcard", [["fn", {}, "text", "MarkMonitor Inc."]]]
                },
                {
                  "roles": ["abuse"],
                  "vcardArray": ["vcard", [["email", {}, "text", "abuse@markmonitor.com"]]]
                }
              ]
            }
        """.trimIndent()
        val parsedDomain = IpToolsEngine.parseRdapJsonResponse(domainRdap, "github.com", isIpQuery = false)
        assertEquals("MarkMonitor Inc.", parsedDomain.registrarOrOrg)
        assertEquals("2007-10-09 18:20:50", parsedDomain.createdDate)
        assertEquals("2026-10-09 18:20:50", parsedDomain.expiresDate)
        assertEquals(listOf("dns1.p08.nsone.net", "dns2.p08.nsone.net"), parsedDomain.nameServers)
        assertEquals(false, parsedDomain.dnssecSigned)
        assertEquals("abuse@markmonitor.com", parsedDomain.abuseContact)

        val ipRdap = """
            {
              "name": "GOGL",
              "country": "US",
              "startAddress": "8.8.8.0",
              "endAddress": "8.8.8.255",
              "cidr0_cidrs": [{"v4prefix": "8.8.8.0", "length": 24}],
              "arin_originas0_originautnums": [15169],
              "entities": [
                {
                  "roles": ["registrant"],
                  "vcardArray": ["vcard", [["fn", {}, "text", "Google LLC"]]]
                }
              ]
            }
        """.trimIndent()
        val parsedIp = IpToolsEngine.parseRdapJsonResponse(ipRdap, "8.8.8.8", isIpQuery = true)
        assertEquals("Google LLC", parsedIp.registrarOrOrg)
        assertEquals("GOGL", parsedIp.networkName)
        assertEquals("AS15169", parsedIp.asn)
        assertEquals("US", parsedIp.country)
        assertTrue(parsedIp.ipRangeOrCidr!!.contains("8.8.8.0/24"))

        val rawIrWhois = """
            domain:         example.ir
            nserver:        ns1.example.ir
            nserver:        ns2.example.ir
            last-updated:   2024-05-01
            expire-date:    2027-05-01
            org:            Example Tech Co
        """.trimIndent()
        val parsedRaw = IpToolsEngine.parseRawWhoisText(rawIrWhois, "example.ir", isIpQuery = false, "WHOIS (whois.nic.ir)")
        assertEquals("Example Tech Co", parsedRaw.registrarOrOrg)
        assertEquals("2024-05-01", parsedRaw.updatedDate)
        assertEquals("2027-05-01", parsedRaw.expiresDate)
        assertEquals(listOf("ns1.example.ir", "ns2.example.ir"), parsedRaw.nameServers)
    }

    @Test
    fun `blacklist parsers detect clean, listed, and Spamhaus rate-limit codes without leaking tokens`() {
        val cleanDnsbl = """{"Status": 3}"""
        val cleanRes = IpToolsEngine.parseDnsblDohResponse(cleanDnsbl, "Spamhaus ZEN", "DNSBL")
        assertEquals(BlacklistSourceStatus.CLEAN, cleanRes.status)

        val listedDnsbl = """{"Status": 0, "Answer": [{"type": 1, "data": "127.0.0.2"}]}"""
        val listedRes = IpToolsEngine.parseDnsblDohResponse(listedDnsbl, "Spamhaus ZEN", "DNSBL")
        assertEquals(BlacklistSourceStatus.LISTED, listedRes.status)
        assertEquals("127.0.0.2", listedRes.detail)

        val rateLimitDnsbl = """{"Status": 0, "Answer": [{"type": 1, "data": "127.255.255.254"}]}"""
        val rateLimitRes = IpToolsEngine.parseDnsblDohResponse(rateLimitDnsbl, "Spamhaus ZEN", "DNSBL")
        assertEquals(BlacklistSourceStatus.RATE_LIMITED, rateLimitRes.status)

        val sfsListed = """{"success": 1, "ip": {"appears": 1, "frequency": 14, "confidence": 87.5}}"""
        val sfsRes = IpToolsEngine.parseStopForumSpamJson(sfsListed)
        assertEquals(BlacklistSourceStatus.LISTED, sfsRes.status)
        assertTrue(sfsRes.summaryFa.contains("14"))

        val internetDbRisky = """{"ip": "1.2.3.4", "ports": [22, 80], "tags": ["honeypot"], "vulns": ["CVE-2023-0001"]}"""
        val idbRes = IpToolsEngine.parseInternetDbJson(internetDbRisky)
        assertEquals(BlacklistSourceStatus.LISTED, idbRes.status)
        assertTrue(idbRes.summaryFa.contains("honeypot"))

        val sanitized = IpToolsEngine.sanitizeNetworkErrorMessage(
            "Request failed with Bearer abc123secret api_key=my_secret_99 github_pat_123456"
        )
        assertFalse(sanitized.contains("abc123secret"))
        assertFalse(sanitized.contains("my_secret_99"))
        assertFalse(sanitized.contains("123456"))
    }

    @Test
    fun `whois and blacklist validate inputs and reject private IPs safely offline`() = runBlocking {
        assertEquals("github.com", IpToolsEngine.normalizeDomainOrIpInput("https://github.com/saeedka68"))
        assertTrue(IpToolsEngine.runWhoisLookup("invalid host; ls").isFailure)
        assertTrue(IpToolsEngine.runWhoisLookup("192.168.1.1").isFailure)
        assertTrue(IpToolsEngine.runIpBlacklistCheck("not-an-ip").isFailure)
        assertTrue(IpToolsEngine.runIpBlacklistCheck("10.0.0.5").isFailure)
        assertTrue(IpToolsEngine.runIpBlacklistCheck("127.0.0.1").isFailure)

        val v4Rev = IpToolsEngine.toDnsblReverseLabels("1.2.3.4")
        assertEquals("4.3.2.1" to false, v4Rev)
        val v6Rev = IpToolsEngine.toDnsblReverseLabels("2001:4860:4860::8888")
        assertNotNull(v6Rev)
        assertTrue(v6Rev!!.second)
        assertTrue(v6Rev.first.startsWith("8.8.8.8."))
    }
}
