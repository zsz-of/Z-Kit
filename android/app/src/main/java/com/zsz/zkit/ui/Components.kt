package com.zsz.zkit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow

/**
 * 带 MD3 震动反馈的返回按钮：所有详情页统一用它，保证返回手感一致。
 */
@Composable
fun HapticBackButton(onBack: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    IconButton(onClick = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onBack()
    }) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
    }
}

/** 页面引导语：MD3 bodyMedium + onSurfaceVariant。 */
@Composable
fun SectionCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** MD3 ListItem：键值对展示。 */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    ListItem(
        headlineContent = {
            Text(value, style = MaterialTheme.typography.bodyLarge,
                overflow = TextOverflow.Ellipsis, maxLines = 2)
        },
        supportingContent = { Text(label, style = MaterialTheme.typography.bodySmall) },
        modifier = modifier,
    )
}

/** 状态提示：淡入淡出 + 高度平滑展开，成功配 checkmark 不只靠颜色。 */
@Composable
fun StatusText(text: String, isError: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = text.isNotBlank(),
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        Row(modifier = modifier) {
            if (!isError) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary)
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
