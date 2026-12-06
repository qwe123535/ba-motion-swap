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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qwe123535.bamotionswap.data.LinkGroup

@Composable
fun LinkGroupPane(vm: ViewerViewModel, onCreateGroup: () -> Unit) {
    var expanded by remember { mutableStateOf<String?>(null) }
    var merging by remember { mutableStateOf<LinkGroup?>(null) }
    var renaming by remember { mutableStateOf<LinkGroup?>(null) }
    var renameText by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "链接分组：\${vm.linkGroups.size} 组",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onCreateGroup) { Text("新建分组", fontSize = 12.sp) }
        }

        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            items(vm.linkGroups) { group ->
                val isOpen = expanded == group.id
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { expanded = if (isOpen) null else group.id },
                        ) {
                            Text(group.name, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text(
                                "\${group.links.size} 条链接 · " + if (group.asMotion) "作为动作" else "作为模型",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { expanded = if (isOpen) null else group.id }) {
                            Text(if (isOpen) "收起" else "展开", fontSize = 11.sp)
                        }
                    }

                    if (isOpen) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("作为动作导入", fontSize = 11.sp, modifier = Modifier.weight(1f))
                            Switch(
                                checked = group.asMotion,
                                onCheckedChange = { vm.setGroupMotion(group, it) },
                            )
                        }
                        group.links.forEach { link ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = link.selected,
                                    onCheckedChange = { link.selected = it },
                                    modifier = Modifier.size(28.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(link.displayName, fontSize = 12.sp, maxLines = 1)
                                    Text(
                                        link.state + (link.importedName?.let { " · " + it } ?: ""),
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { vm.toggleAll(group, true) }) { Text("全选", fontSize = 11.sp) }
                            TextButton(onClick = { vm.toggleAll(group, false) }) { Text("全不选", fontSize = 11.sp) }
                            TextButton(onClick = { vm.downloadGroup(group) }) { Text("下载勾选", fontSize = 11.sp) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { renaming = group; renameText = group.name }) { Text("重命名", fontSize = 11.sp) }
                            TextButton(onClick = { merging = group }) { Text("合并到…", fontSize = 11.sp) }
                            TextButton(onClick = { vm.deleteGroup(group) }) { Text("删除", fontSize = 11.sp) }
                        }
                    }
                }
            }
        }
    }

    renaming?.let { group ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("重命名分组") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("名称") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.renameGroup(group, renameText)
                    renaming = null
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("取消") } },
        )
    }

    merging?.let { group ->
        val others = vm.linkGroups.filter { it.id != group.id }
        AlertDialog(
            onDismissRequest = { merging = null },
            title = { Text("把「\${group.name}」合并到") },
            text = {
                Column {
                    if (others.isEmpty()) {
                        Text("没有其他分组可以合并", fontSize = 12.sp)
                    } else {
                        others.forEach { other ->
                            TextButton(onClick = {
                                vm.mergeGroups(other, group)
                                merging = null
                            }) {
                                Text(other.name + "（\${other.links.size} 条）", fontSize = 13.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { merging = null }) { Text("取消") } },
        )
    }
}
