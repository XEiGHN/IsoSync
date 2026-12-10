package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.MessageSegment
import com.example.data.PersonaCatalog
import com.example.ui.theme.LocalIsoSyncColors
import com.example.ui.theme.MonoBadgeStyle

@Composable
fun ResonanceMessageView(
    text: String,
    modifier: Modifier = Modifier,
    bodyStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    bodyColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val segments = remember(text) { PersonaCatalog.parseResonanceSegments(text) }
    val semantic = LocalIsoSyncColors.current

    if (segments.isEmpty()) {
        Text(
            text = text,
            style = bodyStyle,
            color = bodyColor,
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        segments.forEach { segment ->
            when (segment) {
                is MessageSegment.Prose -> {
                    Text(
                        text = segment.text,
                        style = bodyStyle,
                        color = bodyColor
                    )
                }

                is MessageSegment.ResonanceAction -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = semantic.conceptEmerald.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, semantic.conceptEmerald.copy(alpha = 0.48f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(semantic.conceptEmerald)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = semantic.conceptEmerald,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "RESONANCE → ACTION",
                                        style = MonoBadgeStyle,
                                        color = semantic.conceptEmerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = segment.text,
                                    style = bodyStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
