package com.yiqiu.shirohaquiz.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.sync.lan.DiscoveredLanPeer
import com.yiqiu.shirohaquiz.sync.lan.LanSyncManager
import com.yiqiu.shirohaquiz.ui.components.ActionPillButton
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.NoticeCard
import com.yiqiu.shirohaquiz.ui.components.ShirohaHeader
import com.yiqiu.shirohaquiz.ui.components.StatusChip
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun LanSyncScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val manager = remember { LanSyncManager.getInstance(context) }

    DisposableEffect(manager) {
        manager.setScreenOpen(true)
        onDispose { manager.setScreenOpen(false) }
    }

    val localAddress by manager.localAddress.collectAsState()
    val serverPort by manager.serverPort.collectAsState()
    val activePin by manager.activePin.collectAsState()
    val autoSyncEnabled by manager.autoSyncEnabled.collectAsState()
    val pairedPeers by manager.pairedPeers.collectAsState()
    val discoveredPeers by manager.discoveredPeers.collectAsState()
    val status by manager.status.collectAsState()

    var manualHost by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf("") }
    var manualPin by remember { mutableStateOf("") }
    var pairingTarget by remember { mutableStateOf<DiscoveredLanPeer?>(null) }
    var targetPin by remember { mutableStateOf("") }

    pairingTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pairingTarget = null },
            title = { Text("配对 ${target.deviceName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${target.host}:${target.port}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = targetPin,
                        onValueChange = { targetPin = it.filter(Char::isDigit).take(6) },
                        label = { Text("输入对方显示的 6 位配对码") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = targetPin.length == 6,
                    onClick = {
                        manager.pairWith(target.host, target.port, targetPin)
                        pairingTarget = null
                        targetPin = ""
                    }
                ) { Text("配对并同步") }
            },
            dismissButton = {
                TextButton(onClick = { pairingTarget = null }) { Text("取消") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ShirohaSpacing.Xl, vertical = ShirohaSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
    ) {
        item {
            ShirohaHeader(
                kicker = "LAN Sync",
                title = "局域网同步",
                subtitle = "无需服务器 · 首次配对后同网段自动双向合并"
            )
        }

        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("同网段自动同步", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "两台设备连接同一 Wi-Fi 并打开应用时，会自动检测变更并合并题库、错题、收藏与笔记。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoSyncEnabled,
                        onCheckedChange = manager::setAutoSyncEnabled
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (localAddress.isNotBlank() && serverPort > 0) {
                        "本机地址：$localAddress:$serverPort"
                    } else {
                        "正在获取本机局域网地址…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "本机配对码：${if (activePin.length == 6) activePin else "------"}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = manager::regeneratePin) { Text("刷新配对码") }
                }
                if (status.message.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    NoticeCard(status.message, warning = status.isError)
                }
            }
        }

        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("已配对设备 (${pairedPeers.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = manager::refreshDiscovery) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新发现")
                    }
                }
                if (pairedPeers.isEmpty()) {
                    NoticeCard("暂无已配对设备。在下方选择发现的设备或手动输入地址与配对码完成一次配对。", warning = false)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        pairedPeers.forEach { peer ->
                            val online = discoveredPeers.any { it.deviceId == peer.peerId }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(peer.peerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        StatusChip(if (online) "在线" else "离线", selected = online)
                                    }
                                    Text(
                                        "${peer.lastHost.ifBlank { "-" }}:${if (peer.lastPort > 0) peer.lastPort else "-"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (peer.lastSyncAt > 0L) {
                                        Text(
                                            "上次：${formatSyncTime(peer.lastSyncAt)} · ${peer.lastSyncSummary}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(enabled = !status.syncing, onClick = { manager.syncPeerNow(peer) }) {
                                    Icon(Icons.Rounded.Sync, contentDescription = "立即同步")
                                }
                                IconButton(onClick = { manager.unpair(peer.peerId) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "解除配对")
                                }
                            }
                        }
                    }
                }
            }
        }

        val unpairedDiscovered = discoveredPeers.filter { d -> pairedPeers.none { it.peerId == d.deviceId } }
        if (unpairedDiscovered.isNotEmpty()) {
            item {
                Text("局域网中发现的设备", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            items(unpairedDiscovered, key = { it.deviceId }) { peer ->
                GlassCard(
                    modifier = Modifier.clickable {
                        pairingTarget = peer
                        targetPin = ""
                    },
                    contentPadding = ShirohaSpacing.Md
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(peer.deviceName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("${peer.host}:${peer.port}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            pairingTarget = peer
                            targetPin = ""
                        }) { Text("配对") }
                    }
                }
            }
        }

        item {
            GlassCard {
                Text("手动地址配对（备用）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "如果路由器屏蔽了局域网组播导致未自动发现，直接输入另一台设备显示的 IP、端口与 6 位配对码即可。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = manualHost,
                        onValueChange = { manualHost = it },
                        label = { Text("对方 IP") },
                        singleLine = true,
                        modifier = Modifier.weight(1.5f)
                    )
                    OutlinedTextField(
                        value = manualPort,
                        onValueChange = { manualPort = it.filter(Char::isDigit).take(5) },
                        label = { Text("端口") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = manualPin,
                    onValueChange = { manualPin = it.filter(Char::isDigit).take(6) },
                    label = { Text("6 位配对码") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                ActionPillButton(
                    icon = Icons.Rounded.Link,
                    text = "手动配对并首次同步",
                    primary = true,
                    enabled = !status.syncing && manualHost.isNotBlank() && manualPort.isNotBlank() && manualPin.length == 6,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    fillWidthContent = true,
                    onClick = {
                        manager.pairWith(manualHost, manualPort.toIntOrNull() ?: 0, manualPin)
                        manualPin = ""
                    }
                )
            }
        }

        item {
            Spacer(Modifier.height(ShirohaDimens.PageBottomPadding))
        }
    }
}

private fun formatSyncTime(ts: Long): String =
    SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(ts))
