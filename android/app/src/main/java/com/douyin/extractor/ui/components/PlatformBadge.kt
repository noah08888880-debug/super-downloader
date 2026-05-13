package com.douyin.extractor.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun PlatformBadge(
    platform: String,
    modifier: Modifier = Modifier,
) {
    val (color, label) = when (platform) {
        "douyin" -> Color(0xFFFE2C55) to "抖音"
        "bilibili" -> Color(0xFFFB7299) to "B站"
        "xhs" -> Color(0xFFFF2442) to "小红书"
        else -> MaterialTheme.colorScheme.secondary to platform
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = color.copy(alpha = 0.15f),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}
