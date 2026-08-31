package com.hypostasis.cat.hypomux.mobile.data

import android.content.Context
import com.hypostasis.cat.hypomux.mobile.core.model.RoutingRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Stores user routing rules as a JSON file in the app's private storage.
 * The [RuleMatcher] reads via [snapshot] so rule changes apply live.
 */
class RoutingRuleStore(context: Context) {

    private val file = File(context.filesDir, "routing_rules.json")
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val _rules = MutableStateFlow<List<RoutingRule>>(emptyList())
    val rules = _rules.asStateFlow()

    init { load() }

    private fun load() {
        _rules.value = runCatching {
            if (!file.exists()) return@runCatching defaultRules()
            json.decodeFromString(ListSerializer(RoutingRule.serializer()), file.readText())
        }.getOrDefault(defaultRules())
    }

    fun snapshot(): List<RoutingRule> = _rules.value

    private suspend fun persist(rules: List<RoutingRule>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            file.writeText(json.encodeToString(ListSerializer(RoutingRule.serializer()), rules))
        }
    }

    suspend fun upsert(rule: RoutingRule) {
        val updated = _rules.value.toMutableList().apply {
            val idx = indexOfFirst { it.id == rule.id }
            if (idx >= 0) this[idx] = rule else add(rule)
        }.sortedBy { it.priority }
        _rules.value = updated
        persist(updated)
    }

    suspend fun delete(id: String) {
        val updated = _rules.value.filterNot { it.id == id }
        _rules.value = updated
        persist(updated)
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        val updated = _rules.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        _rules.value = updated
        persist(updated)
    }

    private fun defaultRules(): List<RoutingRule> = listOf(
        RoutingRule(
            id = "rule-direct-local",
            name = "局域网直连",
            matchType = RoutingRule.MatchType.CIDR,
            pattern = "192.168.0.0/16",
            action = com.hypostasis.cat.hypomux.mobile.core.model.RouteAction.DIRECT,
            priority = 10,
        ),
        RoutingRule(
            id = "rule-direct-loopback",
            name = "回环直连",
            matchType = RoutingRule.MatchType.CIDR,
            pattern = "127.0.0.0/8",
            action = com.hypostasis.cat.hypomux.mobile.core.model.RouteAction.DIRECT,
            priority = 5,
        ),
    )
}
