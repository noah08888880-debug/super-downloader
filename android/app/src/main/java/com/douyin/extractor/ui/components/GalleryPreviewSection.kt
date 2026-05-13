package com.douyin.extractor.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@Composable
fun GalleryPreviewSection(
    imageUrls: List<String>,
    title: String,
    selectedIndices: Set<Int>,
    isLoading: Boolean,
    animatedIndices: Set<Int> = emptySet(),
    animatedUrls: Map<Int, String> = emptyMap(),
    imageMode: String = "picture",
    onSetImageMode: (String) -> Unit = {},
    onToggleSelection: (Int) -> Unit,
    onDownloadSelected: () -> Unit,
    onCopySelectedLinks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hasSelection = selectedIndices.isNotEmpty()
    val animatedCount = animatedIndices.size
    var isExpanded by remember { mutableStateOf(false) }

    // Get the right preview URL for an index based on mode
    fun previewUrl(idx: Int): String {
        return if (imageMode != "picture") animatedUrls[idx] ?: imageUrls.getOrNull(idx) ?: ""
        else imageUrls.getOrNull(idx) ?: ""
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Mode toggle (only visible when expanded and has animated images)
        AnimatedVisibility(visible = isExpanded && animatedCount > 0, enter = expandVertically(), exit = shrinkVertically()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                ) {
                    Row {
                        listOf(
                            Triple("picture", "图片", imageMode == "picture"),
                            Triple("animated", "动图 ($animatedCount)", imageMode == "animated"),
                        ).forEach { (mode, label, selected) ->
                            androidx.compose.material3.FilterChip(
                                selected = selected,
                                onClick = { if (!selected) onSetImageMode(mode) },
                                label = {
                                    Text(label, style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                },
                                modifier = Modifier.padding(2.dp),
                            )
                        }
                    }
                }
            }
        }

        // Section header with expand/collapse toggle
        androidx.compose.material3.Surface(
            onClick = { isExpanded = !isExpanded },
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            shape = RoundedCornerShape(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val label = if (imageMode != "picture" && animatedCount > 0) "在线预览 (${animatedCount}动图)" else "在线预览 (${imageUrls.size}张)"
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (animatedCount > 0 && imageMode == "picture") {
                    Spacer(Modifier.width(6.dp))
                    Text("$animatedCount 动图", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                if (hasSelection) {
                    Text("已选 ${selectedIndices.size} 张", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                }
                Icon(
                    if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (isExpanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Collapsible content
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            Column {
                Spacer(Modifier.height(8.dp))

                // Image grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.height(320.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(imageUrls) { index, url ->
                        val isAnimated = index in animatedIndices
                        val displayUrl = previewUrl(index)
                        GalleryImageCell(
                            url = if (imageMode != "picture" && isAnimated) url else displayUrl,
                            title = title,
                            index = index,
                            isSelected = index in selectedIndices,
                            isAnimated = isAnimated && imageMode != "picture",
                            enabled = !isLoading,
                            onClick = { onToggleSelection(index) },
                            onLongClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("url", displayUrl))
                                val typeLabel = if (imageMode != "picture" && isAnimated) "动图" else "图片"
                                Toast.makeText(context, "已复制${typeLabel}链接", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Bottom action bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = onDownloadSelected,
                        enabled = hasSelection && !isLoading,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        val dlLabel = when(imageMode) { "animated" -> "下载动图"; else -> "下载图片" }
                        Text(if (hasSelection) "$dlLabel (${selectedIndices.size})" else dlLabel)
                    }

                    OutlinedButton(
                        onClick = onCopySelectedLinks,
                        enabled = hasSelection,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("复制链接")
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryImageCell(
    url: String,
    title: String,
    index: Int,
    isSelected: Boolean,
    isAnimated: Boolean = false,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .then(
                    if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                    else Modifier
                )
                .combinedClickable(
                    enabled = enabled,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
                    .crossfade(true)
                    .build(),
                contentDescription = "$title #${index + 1}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            // Play icon overlay for animated images
            if (isAnimated) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "动图",
                        modifier = Modifier.size(16.dp),
                        tint = Color.White,
                    )
                }
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.CheckCircle,
                        contentDescription = "已选中",
                        modifier = Modifier.size(18.dp),
                        tint = Color.White,
                    )
                }
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.15f)),
                )
            }
        }
    }
}
