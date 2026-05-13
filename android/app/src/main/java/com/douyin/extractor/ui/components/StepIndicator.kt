package com.douyin.extractor.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.douyin.extractor.domain.model.WorkflowStep

data class StepInfo(
    val step: WorkflowStep,
    val label: String,
)

val DISPLAY_STEPS = listOf(
    StepInfo(WorkflowStep.PARSING, "解析链接"),
    StepInfo(WorkflowStep.DOWNLOADING, "下载视频"),
    StepInfo(WorkflowStep.EXTRACTING_AUDIO, "提取音频"),
    StepInfo(WorkflowStep.TRANSCRIBING, "识别语音"),
)

@Composable
fun StepIndicator(
    currentStep: WorkflowStep,
    isSegmentMode: Boolean = false,
    segmentIndex: Int = 0,
    totalSegments: Int = 0,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DISPLAY_STEPS.forEachIndexed { index, stepInfo ->
                val isActive = currentStep.ordinal >= stepInfo.step.ordinal && currentStep != WorkflowStep.IDLE
                val isPast = currentStep.ordinal > stepInfo.step.ordinal
                val alpha by animateFloatAsState(
                    if (isActive) 1f else 0.4f,
                    animationSpec = tween(300),
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.alpha(alpha),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = when {
                            isPast -> MaterialTheme.colorScheme.primary
                            isActive -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        if (isPast) {
                            Icon(
                                Icons.Outlined.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.padding(6.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stepInfo.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        color = if (isActive)
                            MaterialTheme.colorScheme.onSurface
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (index < DISPLAY_STEPS.size - 1) {
                    val lineAlpha by animateFloatAsState(
                        if (isPast) 1f else 0.3f,
                        animationSpec = tween(300),
                    )
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .alpha(lineAlpha)
                            .padding(horizontal = 4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                    ) {}
                }
            }
        }

        if (isSegmentMode && totalSegments > 1) {
            Spacer(Modifier.height(8.dp))
            Text(
                "正在转录: $segmentIndex / $totalSegments 分段",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
