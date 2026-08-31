package com.hypostasis.cat.hypomux.mobile.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypostasis.cat.hypomux.mobile.core.model.RouteAction
import com.hypostasis.cat.hypomux.mobile.core.model.RoutingRule
import com.hypostasis.cat.hypomux.mobile.ui.components.SectionHeader
import com.hypostasis.cat.hypomux.mobile.ui.state.EngineViewModel
import com.hypostasis.cat.hypomux.mobile.ui.util.routeActionLabel

@Composable
fun RoutingScreen(
    viewModel: EngineViewModel,
    contentPadding: PaddingValues,
) {
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<RoutingRule?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().padding(contentPadding)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SectionHeader(
                    title = "分流规则",
                    trailing = {
                        ExtendedFloatingActionButton(
                            onClick = { showEditor = true; editing = null },
                            icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                            text = { Text("新建") },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                )
            }
            if (rules.isEmpty()) {
                item { EmptyHint("暂无规则。所有流量将按聚合策略分配到活动网卡。") }
            } else {
                items(rules, key = { it.id }) { rule ->
                    RuleCard(
                        rule = rule,
                        onToggle = { viewModel.toggleRule(rule.id, it) },
                        onEdit = { editing = rule; showEditor = true },
                        onDelete = { viewModel.deleteRule(rule.id) },
                    )
                }
            }
        }
    }

    if (showEditor) {
        RuleEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false; editing = null },
            onSave = { rule ->
                viewModel.upsertRule(rule)
                showEditor = false; editing = null
            },
        )
    }
}

@Composable
private fun RuleCard(
    rule: RoutingRule,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onEdit() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(rule.name.ifEmpty { "未命名规则" }, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${matchTypeLabel(rule.matchType)} · ${rule.pattern}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = rule.enabled, onCheckedChange = onToggle)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = true,
                    onClick = {},
                    label = { Text(routeActionLabel(rule.action)) },
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, contentDescription = "删除规则", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun RuleEditorDialog(
    initial: RoutingRule?,
    onDismiss: () -> Unit,
    onSave: (RoutingRule) -> Unit,
) {
    val isEdit = initial != null
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var pattern by remember { mutableStateOf(initial?.pattern ?: "") }
    var matchType by remember { mutableStateOf(initial?.matchType ?: RoutingRule.MatchType.DOMAIN_SUFFIX) }
    var action by remember { mutableStateOf(initial?.action ?: RouteAction.AGGREGATE) }
    var priority by remember { mutableStateOf((initial?.priority ?: 100).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "编辑规则" else "新建规则") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RoutingRule.MatchType.entries.forEach { mt ->
                        FilterChip(
                            selected = matchType == mt,
                            onClick = { matchType = mt },
                            label = { Text(matchTypeLabel(mt)) },
                        )
                    }
                }
                OutlinedTextField(value = pattern, onValueChange = { pattern = it }, label = {
                    Text(when (matchType) {
                        RoutingRule.MatchType.DOMAIN_SUFFIX -> "域名，如 example.com"
                        RoutingRule.MatchType.CIDR -> "CIDR，如 10.0.0.0/8"
                        RoutingRule.MatchType.APP_PACKAGE -> "应用包名，如 com.x"
                    })
                }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RouteAction.entries.forEach { act ->
                        FilterChip(selected = action == act, onClick = { action = act }, label = { Text(routeActionLabel(act)) })
                    }
                }
                OutlinedTextField(value = priority, onValueChange = { priority = it.filter { c -> c.isDigit() } }, label = { Text("优先级（小=先匹配）") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val rule = RoutingRule(
                    id = initial?.id ?: "rule-${System.currentTimeMillis()}",
                    name = name.trim(),
                    matchType = matchType,
                    pattern = pattern.trim(),
                    action = action,
                    priority = priority.toIntOrNull() ?: 100,
                    enabled = initial?.enabled ?: true,
                    preferredAdapterId = initial?.preferredAdapterId,
                )
                onSave(rule)
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun matchTypeLabel(mt: RoutingRule.MatchType): String = when (mt) {
    RoutingRule.MatchType.DOMAIN_SUFFIX -> "域名"
    RoutingRule.MatchType.CIDR -> "CIDR"
    RoutingRule.MatchType.APP_PACKAGE -> "应用"
}
