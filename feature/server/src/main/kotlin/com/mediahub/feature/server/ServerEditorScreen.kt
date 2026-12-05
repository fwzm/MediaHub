package com.mediahub.feature.server

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediahub.core.ui.ServerIcon
import com.mediahub.core.ui.theme.mediaHubSemanticColors
import com.mediahub.model.MediaServer
import com.mediahub.model.ServerType
import com.mediahub.model.activeEndpoint

/** Server Editor 页面：编辑已有媒体源。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerEditorRoute(
    onBack: () -> Unit,
    onRelogin: (MediaServer) -> Unit,
    onDeleted: () -> Unit,
    viewModel: ServerEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showIconDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showEndpointDialog by remember { mutableStateOf(false) }

    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.saveIcon(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("编辑媒体源") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.save(onBack) }, enabled = !state.isSaving) {
                        if (state.isSaving) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text("保存")
                    }
                },
            )
        },
    ) { padding ->
        val server = state.server
        when {
            state.isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            server == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(state.error ?: "找不到媒体源", style = MaterialTheme.typography.bodyMedium)
            }

            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 头部：图标 + 名称 + 类型
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ServerIcon(
                        icon = state.icon,
                        label = server.displayName,
                        modifier = Modifier.size(56.dp).clickable { showIconDialog = true },
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(server.displayName, style = MaterialTheme.typography.titleLarge)
                        Text(
                            server.type.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { showIconDialog = true }) { Text("更换图标") }
                }

                // 错误/消息提示
                state.error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                state.message?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                EditorSection("基本信息") {
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = viewModel::updateName,
                        label = { Text("名称") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = state.note,
                        onValueChange = viewModel::updateNote,
                        label = { Text("备注") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // M0-A2：按服务器自定义 User-Agent（ADR-045）
                EditorSection("网络标识（User-Agent）") {
                    OutlinedTextField(
                        value = state.userAgent,
                        onValueChange = viewModel::updateUserAgent,
                        label = { Text("自定义 User-Agent") },
                        placeholder = { Text(state.userAgentDefault) },
                        isError = state.userAgentError != null,
                        supportingText = {
                            Text(
                                state.userAgentError
                                    ?: "当前生效：${state.userAgentEffective}",
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "默认值：${state.userAgentDefault}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { viewModel.resetUserAgent() },
                            enabled = state.userAgent.isNotEmpty(),
                        ) { Text("恢复默认") }
                    }
                    Text(
                        "留空表示使用默认标识；填写服务器白名单要求的标识时需自行确认其合规性。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // LOCAL 媒体源无网络地址语义：隐藏连接/线路质量区（Phase 1I review P1）
                if (state.server?.type != ServerType.LOCAL) {
                    EditorSection("连接") {
                        if (server.endpoints.count { it.enabled } > 1) {
                            val active = server.endpoints.activeEndpoint()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "当前线路：${active?.name ?: "默认线路"}",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    active?.let {
                                        Text(
                                            it.url,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                TextButton(onClick = { showEndpointDialog = true }) { Text("切换线路") }
                            }
                        }
                        ServerAddressField(
                            value = state.baseUrl,
                            onValueChange = viewModel::updateBaseUrl,
                            preferHttps = state.preferHttps,
                            onHttpsChange = viewModel::toggleHttps,
                            resolvedUrl = state.resolvedUrl,
                            errorMessage = state.addressError,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            state.testResult?.let { r ->
                                Text(
                                    // P3：失败时补上按 errorCode 得出的可操作指引（此前该字段从未被消费）。
                                    if (r.ok) {
                                        "连接成功"
                                    } else {
                                        listOfNotNull(r.message, r.toActionableHint()).joinToString(String(charArrayOf(10.toChar())))
                                    },
                                    color = if (r.ok) MaterialTheme.mediaHubSemanticColors.success else MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Button(onClick = viewModel::testConnection, enabled = !state.isTesting) {
                                if (state.isTesting) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                else Text("测试连接")
                            }
                        }
                    }

                    EditorSection("线路质量测试") {
                        Button(
                            onClick = viewModel::testMediaQuality,
                            enabled = !state.isMediaTesting,
                        ) {
                            if (state.isMediaTesting) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            else Text("测试线路质量")
                        }
                        state.mediaQualityResult?.let { qr ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (qr.error != null) {
                                    Text("线路不可用", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
                                    val err = qr.error; InfoRow("错误", err ?: "未知")
                                } else {
                                    val score = qr.score()
                                    val stars = "★".repeat(score / 20) + "☆".repeat(5 - score / 20)
                                    Text("播放质量  $stars $score", style = MaterialTheme.typography.titleSmall)
                                    Spacer(Modifier.height(4.dp))
                                    qr.apiLatencyMs?.let { InfoRow("API 延迟", "${it}ms") }
                                    qr.mediaFirstByteMs?.let { InfoRow("媒体首包", "${it}ms") }
                                    qr.downloadSpeedBytesPerSec?.let {
                                        InfoRow("下载速度", "%.1f MB/s".format(it / (1024.0 * 1024.0)))
                                    }
                                    InfoRow("Range", if (qr.supportsRange) "✓ 支持" else "✗ 不支持")
                                    qr.httpStatus?.let { InfoRow("HTTP", "$it") }
                                    qr.protocol?.let { InfoRow("协议", it) }
                                }
                                InfoRow("最后测试", java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(qr.testedAt)))
                            }
                        }
                    }
                }

                EditorSection(if (server.type == ServerType.LOCAL) "本地目录" else "账号") {
                    if (server.type == ServerType.LOCAL) {
                        InfoRow("目录", if (server.baseUrl.startsWith("content:")) "已选择目录" else "应用私有目录")
                    } else {
                        InfoRow("用户名", server.username ?: "未设置")
                        InfoRow("状态", if (state.loggedIn) "已登录" else "未登录")
                    }
                    TextButton(onClick = { onRelogin(server) }) {
                        Text(if (server.type == ServerType.LOCAL) "重新授权目录" else "重新登录")
                    }
                }

                EditorSection("偏好") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("设为默认媒体源", Modifier.weight(1f))
                        Switch(checked = server.isDefault, onCheckedChange = { if (it) viewModel.setDefault() })
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                TextButton(
                    onClick = { showDeleteDialog = true },
                    enabled = !state.isDeleting,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 24.dp),
                ) {
                    if (state.isDeleting) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text("删除媒体源")
                }
            }
        }
    }

    if (showEndpointDialog && state.server != null) {
        ServerEndpointDialog(
            endpoints = state.server!!.endpoints,
            onSelect = { id ->
                viewModel.selectEndpoint(id)
                showEndpointDialog = false
            },
            onDismiss = { showEndpointDialog = false },
        )
    }

    if (showIconDialog) {
        AlertDialog(
            onDismissRequest = { showIconDialog = false },
            title = { Text("更换图标") },
            text = {
                Column {
                    TextButton(onClick = { viewModel.useBuiltinIcon(); showIconDialog = false }) { Text("使用 Emby 默认图标") }
                    TextButton(onClick = {
                        showIconDialog = false
                        iconPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text("从相册选择") }
                    TextButton(onClick = { viewModel.removeIcon(); showIconDialog = false }) { Text("移除自定义图标") }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showIconDialog = false }) { Text("取消") } },
        )
    }

    if (showDeleteDialog && state.server != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("删除“" + state.server!!.displayName + "”？") },
            text = { Text("该媒体源的登录信息和本地观看进度也会被删除。") },
            confirmButton = {
                TextButton(onClick = { showDeleteDialog = false; viewModel.delete(onDeleted) }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun EditorSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            com.mediahub.core.ui.MediaHubSectionHeader(title = title)
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
