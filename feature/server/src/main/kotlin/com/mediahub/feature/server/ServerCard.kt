package com.mediahub.feature.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediahub.core.ui.menuSubtitleColor
import com.mediahub.core.ui.ServerIcon
import com.mediahub.model.MediaServer
import com.mediahub.provider.api.AuthSessionErrorKind
import com.mediahub.provider.api.AuthSessionState
import com.mediahub.provider.api.ProviderErrorText

internal const val SERVER_CARD_ICON_TAG = "server_card_icon"

/**
 * 媒体源卡片（首页"媒体库"与详情共用）。
 * [authState] 为该服务器当前登录态（null = 不支持认证）；[onLogout] 提供退出入口。
 */
@Composable
fun ServerCard(
    server: MediaServer,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    authState: AuthSessionState? = null,
    onLogout: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    isHome: Boolean = false,
    onSetAsHome: (() -> Unit)? = null,
) {
    com.mediahub.core.ui.MediaHubCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    ) {
        Column {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ServerIcon(
                    icon = server.icon,
                    label = server.displayName,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag(SERVER_CARD_ICON_TAG),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = server.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(server.type.label)
                            server.baseUrl.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = menuSubtitleColor(MaterialTheme.colorScheme.surfaceContainerLow),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (isHome) {
                        Text(
                            text = "首页",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else if (onSetAsHome != null) {
                        TextButton(onClick = onSetAsHome) {
                            Text("设为首页", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (server.isDefault) {
                        Text(
                            text = "默认",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (onEdit != null) {
                        TextButton(onClick = onEdit) { Text("编辑", style = MaterialTheme.typography.labelMedium) }
                    }
                    if (onLogout != null && authState is AuthSessionState.Authenticated) {
                        TextButton(onClick = onLogout) { Text("退出", style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
            if (server.lastError != null || authState != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                ) {
                    server.lastError?.let { error ->
                        Text(
                            // 审计条目 83：历史错误文本经共享映射转成准确文案（403≠密码错误），
                            // 绝不直接外显原始 message；放手 2 行保留省略号。
                            text = "上次错误：" + ProviderErrorText.fromStoredLastError(error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    authState?.let { AuthStatusLine(it) }
                }
            }
        }
    }
}

/** 登录态状态行（review：用户可见登录态）。 */
@Composable
private fun AuthStatusLine(state: AuthSessionState) {
    val (text, color) = when (state) {
        is AuthSessionState.Authenticated ->
            "已登录：${state.user.displayName}" to MaterialTheme.colorScheme.primary

        AuthSessionState.Restoring ->
            "恢复登录中…" to MaterialTheme.colorScheme.onSurfaceVariant

        AuthSessionState.SignedOut, AuthSessionState.Unknown ->
            "未登录" to MaterialTheme.colorScheme.onSurfaceVariant

        is AuthSessionState.Error -> when (state.kind) {
            AuthSessionErrorKind.SESSION_EXPIRED,
            AuthSessionErrorKind.SERVER_MISMATCH,
            -> "${state.message}（点击重新登录）" to MaterialTheme.colorScheme.error

            else -> state.message to MaterialTheme.colorScheme.onSurfaceVariant
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
