package com.hypostasis.cat.hypomux.mobile.core.routing

import com.hypostasis.cat.hypomux.mobile.core.model.RouteAction
import com.hypostasis.cat.hypomux.mobile.core.model.RoutingRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetAddress

class RuleMatcherTest {

    private fun matcher(rules: List<RoutingRule>) = RuleMatcher { rules }

    private val rules = listOf(
        RoutingRule("loopback", "回环直连", RoutingRule.MatchType.CIDR,
            "127.0.0.0/8", RouteAction.DIRECT, priority = 5),
        RoutingRule("lan", "局域网直连", RoutingRule.MatchType.CIDR,
            "192.168.0.0/16", RouteAction.DIRECT, priority = 10),
        RoutingRule("google", "Google 走聚合", RoutingRule.MatchType.DOMAIN_SUFFIX,
            "google.com", RouteAction.AGGREGATE, priority = 20),
        RoutingRule("steam", "Steam 指定网卡", RoutingRule.MatchType.DOMAIN_SUFFIX,
            "steamcontent.com", RouteAction.PREFERRED_ADAPTER,
            preferredAdapterId = "net-cellular", priority = 30),
        RoutingRule("app", "某 App 直连", RoutingRule.MatchType.APP_PACKAGE,
            "com.example.app", RouteAction.DIRECT, priority = 15),
    )

    private val m = matcher(rules)

    @Test
    fun `default action is aggregate when no match`() {
        val decision = m.match(host = "example.org", destinationIp = null, appPackage = null)
        assertEquals(RouteAction.AGGREGATE, decision.action)
        assertNull(decision.matchedRuleId)
    }

    @Test
    fun `domain suffix matches exact host`() {
        val decision = m.match(host = "google.com", destinationIp = null, appPackage = null)
        assertEquals(RouteAction.AGGREGATE, decision.action)
        assertEquals("google", decision.matchedRuleId)
    }

    @Test
    fun `domain suffix matches subdomain`() {
        val decision = m.match(host = "mail.google.com", destinationIp = null, appPackage = null)
        assertEquals("google", decision.matchedRuleId)
    }

    @Test
    fun `domain suffix does not match partial suffix`() {
        // "evilgoogle.com" should NOT match "google.com"
        val decision = m.match(host = "evilgoogle.com", destinationIp = null, appPackage = null)
        assertEquals(RouteAction.AGGREGATE, decision.action)
        assertNull(decision.matchedRuleId)
    }

    @Test
    fun `domain matching is case-insensitive`() {
        val decision = m.match(host = "MAP.Google.COM", destinationIp = null, appPackage = null)
        assertEquals("google", decision.matchedRuleId)
    }

    @Test
    fun `trailing dot on host is stripped`() {
        val decision = m.match(host = "google.com.", destinationIp = null, appPackage = null)
        assertEquals("google", decision.matchedRuleId)
    }

    @Test
    fun `CIDR matches resolved IP`() {
        val ip = InetAddress.getByName("192.168.1.50")
        val decision = m.match(host = "router.lan", destinationIp = ip, appPackage = null)
        assertEquals("lan", decision.matchedRuleId)
        assertEquals(RouteAction.DIRECT, decision.action)
    }

    @Test
    fun `CIDR rule ignored when IP is null`() {
        // Host-only match: CIDR rule should not fire even if listed first
        val decision = m.match(host = "router.lan", destinationIp = null, appPackage = null)
        // No domain rule for router.lan → default aggregate
        assertEquals(RouteAction.AGGREGATE, decision.action)
    }

    @Test
    fun `priority order — lower number wins`() {
        // loopback (priority 5) < lan (priority 10): IP in both ranges? 127.0.0.1 only in loopback
        val ip = InetAddress.getByName("127.0.0.1")
        val decision = m.match(host = null, destinationIp = ip, appPackage = null)
        assertEquals("loopback", decision.matchedRuleId)
    }

    @Test
    fun `app package matches exactly`() {
        val decision = m.match(host = null, destinationIp = null, appPackage = "com.example.app")
        assertEquals("app", decision.matchedRuleId)
        assertEquals(RouteAction.DIRECT, decision.action)
    }

    @Test
    fun `app package does not match partially`() {
        val decision = m.match(host = null, destinationIp = null, appPackage = "com.example.app.evil")
        assertNull(decision.matchedRuleId)
    }

    @Test
    fun `preferred adapter is carried through`() {
        val decision = m.match(host = "cdn.steamcontent.com", destinationIp = null, appPackage = null)
        assertEquals("steam", decision.matchedRuleId)
        assertEquals(RouteAction.PREFERRED_ADAPTER, decision.action)
        assertEquals("net-cellular", decision.preferredAdapterId)
    }

    @Test
    fun `disabled rules are skipped`() {
        val disabledRules = rules.map {
            if (it.id == "google") it.copy(enabled = false) else it
        }
        val dm = matcher(disabledRules)
        val decision = dm.match(host = "google.com", destinationIp = null, appPackage = null)
        assertNull(decision.matchedRuleId) // google rule disabled, no other match
    }

    @Test
    fun `empty pattern never matches`() {
        val emptyRule = listOf(
            RoutingRule("empty", "空", RoutingRule.MatchType.DOMAIN_SUFFIX,
                "", RouteAction.DIRECT, priority = 1),
        )
        val em = matcher(emptyRule)
        val decision = em.match(host = "anything.com", destinationIp = null, appPackage = null)
        assertEquals(RouteAction.AGGREGATE, decision.action)
    }

    @Test
    fun `null host does not match domain rules`() {
        val decision = m.match(host = null, destinationIp = null, appPackage = null)
        assertEquals(RouteAction.AGGREGATE, decision.action)
    }
}
