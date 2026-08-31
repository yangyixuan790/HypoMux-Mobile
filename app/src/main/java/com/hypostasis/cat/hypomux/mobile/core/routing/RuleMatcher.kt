package com.hypostasis.cat.hypomux.mobile.core.routing

import com.hypostasis.cat.hypomux.mobile.core.model.RouteAction
import com.hypostasis.cat.hypomux.mobile.core.model.RoutingRule
import java.net.InetAddress

/**
 * Result of matching a connection against the rule set.
 */
data class RouteDecision(
    val action: RouteAction,
    val preferredAdapterId: String? = null,
    val matchedRuleId: String? = null,
) {
    companion object {
        val DEFAULT = RouteDecision(RouteAction.AGGREGATE)
    }
}

/**
 * Evaluates a [RoutingRule] list against a connection's attributes.
 *
 * Rules are evaluated in priority order (lower number first); the first enabled
 * match wins. Domains match by suffix with leading-dot semantics, CIDRs match
 * the resolved destination IP, and app rules match the source package name.
 *
 * Hostname-only attributes (no IP yet) are matched against DOMAIN_SUFFIX rules;
 * CIDR rules are only consulted when [destinationIp] is known.
 */
class RuleMatcher(private val rules: () -> List<RoutingRule>) {

    fun match(
        host: String?,
        destinationIp: InetAddress?,
        appPackage: String?,
    ): RouteDecision {
        val hostNorm = host?.trim()?.lowercase()?.removeSuffix(".")
        for (rule in rules().filter { it.enabled }.sortedBy { it.priority }) {
            if (matches(rule, hostNorm, destinationIp, appPackage)) {
                return RouteDecision(
                    action = rule.action,
                    preferredAdapterId = rule.preferredAdapterId,
                    matchedRuleId = rule.id,
                )
            }
        }
        return RouteDecision.DEFAULT
    }

    private fun matches(
        rule: RoutingRule,
        host: String?,
        ip: InetAddress?,
        appPackage: String?,
    ): Boolean {
        val pattern = rule.pattern.trim()
        if (pattern.isEmpty()) return false
        return when (rule.matchType) {
            RoutingRule.MatchType.DOMAIN_SUFFIX -> {
                if (host.isNullOrEmpty()) return false
                val p = pattern.lowercase().removeSuffix(".")
                p == host || host.endsWith(".$p")
            }
            RoutingRule.MatchType.CIDR -> {
                if (ip == null) return false
                val cidr = CidrMatcher.parse(pattern) ?: return false
                cidr.contains(ip)
            }
            RoutingRule.MatchType.APP_PACKAGE -> {
                !appPackage.isNullOrEmpty() && appPackage == pattern
            }
        }
    }
}
