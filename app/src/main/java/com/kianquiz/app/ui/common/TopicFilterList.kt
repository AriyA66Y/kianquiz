package com.kianquiz.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kianquiz.app.domain.TopicInfo
import com.kianquiz.app.domain.TopicSortMode

/**
 * Scrollable topic picker shared by the study filter dialog and the exam setup.
 * Every topic is reachable: the list scrolls instead of being clipped by its container.
 */
@Composable
fun TopicFilterList(
    topics: List<TopicInfo>,
    selected: Set<String>,
    sortMode: TopicSortMode,
    onToggle: (String) -> Unit,
    onSortModeChange: (TopicSortMode) -> Unit,
    onMove: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
    listHeight: Dp = 220.dp,
    title: String = "مبحث (چند انتخاب مجاز)"
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            if (selected.isNotEmpty()) {
                Text("${fa(selected.size)} انتخاب", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(
                selected = sortMode == TopicSortMode.AUTO,
                onClick = { onSortModeChange(TopicSortMode.AUTO) },
                label = { Text("خودکار") }
            )
            FilterChip(
                selected = sortMode == TopicSortMode.MANUAL,
                onClick = { onSortModeChange(TopicSortMode.MANUAL) },
                label = { Text("دستی") }
            )
        }
        Text(
            if (sortMode == TopicSortMode.AUTO) "ترتیب خودکار: زمان افزوده شدن مبحث به بانک."
            else "ترتیب دستی: با دکمه‌های بالا/پایین جابه‌جا کنید.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (topics.isEmpty()) {
            Text("مبحثی ثبت نشده است.", style = MaterialTheme.typography.bodySmall)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(listHeight),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(topics, key = { _, topic -> topic.name }) { index, topic ->
                    val isSelected = topic.name in selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .clickable { onToggle(topic.name) }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = isSelected, onCheckedChange = { onToggle(topic.name) })
                        Text(
                            topic.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            fa(topic.count),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = { onMove(topic.name, -1) },
                            enabled = index > 0,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "جابه‌جایی ${topic.name} به بالا", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { onMove(topic.name, 1) },
                            enabled = index < topics.lastIndex,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "جابه‌جایی ${topic.name} به پایین", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
