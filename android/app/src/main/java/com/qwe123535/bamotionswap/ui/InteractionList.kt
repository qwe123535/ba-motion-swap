package com.qwe123535.bamotionswap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qwe123535.bamotionswap.interaction.Interaction
import com.qwe123535.bamotionswap.interaction.VictoryGroup

private sealed class InteractionRow {
    class Cafe(val interaction: Interaction) : InteractionRow()
    class Victory(val group: VictoryGroup) : InteractionRow()
    val title: String
        get() = when (this) {
            is Cafe -> interaction.furnitureId.replace('_', ' ')
            is Victory -> "胜利动作 · " + group.slots.joinToString(" / ") { it.model }
        }
    val subtitle: String
        get() = when (this) {
            is Cafe -> "家具互动 · " + interaction.participantCount + " 人 · " + String.format("%.1f", interaction.duration) + "s"
            is Victory -> "胜利动作 · " + group.slots.size + " 人"
        }
}

@Composable
fun InteractionListPane(vm: ViewerViewModel, onPickCafe: (Interaction) -> Unit, onPickVictory: (VictoryGroup) -> Unit) {
    val cafe = vm.cafeData
    val rows = remember(cafe, vm.victoryGroups) {
        val list = ArrayList<InteractionRow>()
        cafe?.interactions?.sortedBy { it.furnitureId }?.forEach { list.add(InteractionRow.Cafe(it)) }
        vm.victoryGroups.forEach { list.add(InteractionRow.Victory(it)) }
        list
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "互动场景：家具 " + (cafe?.interactions?.size ?: 0) + " 个 · 胜利 " + vm.victoryGroups.size + " 组",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            items(rows) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable {
                            when (row) {
                                is InteractionRow.Cafe -> onPickCafe(row.interaction)
                                is InteractionRow.Victory -> onPickVictory(row.group)
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(row.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2)
                        Text(row.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
