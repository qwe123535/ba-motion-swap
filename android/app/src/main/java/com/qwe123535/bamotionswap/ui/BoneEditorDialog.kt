package com.qwe123535.bamotionswap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun BoneEditorDialog(vm: ViewerViewModel, onDismiss: () -> Unit) {
    val bones = vm.editableBones
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("骨骼微调") },
        text = {
            Column {
                Text("选一根骨头，拖动滑块调整角度；可保存成自定义动作。", fontSize = 11.sp)
                LazyColumn(modifier = Modifier.fillMaxWidth().height(170.dp).padding(top = 6.dp)) {
                    items(bones) { bone ->
                        val selected = vm.boneEditTarget == bone
                        Text(
                            text = bone,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                )
                                .clickable { vm.selectBone(bone) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
                SliderRow("X 轴", vm.boneRotX) { vm.boneRotX = it; vm.applyBoneRotation() }
                SliderRow("Y 轴", vm.boneRotY) { vm.boneRotY = it; vm.applyBoneRotation() }
                SliderRow("Z 轴", vm.boneRotZ) { vm.boneRotZ = it; vm.applyBoneRotation() }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { vm.clearBoneRotation() }) { Text("重置", fontSize = 12.sp) }
                    TextButton(onClick = { vm.saveBoneAsClip() }) { Text("保存为动作", fontSize = 12.sp) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
private fun SliderRow(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 11.sp, modifier = Modifier.padding(end = 6.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = -180f..180f,
            modifier = Modifier.weight(1f),
        )
        Text("${value.toInt()}°", fontSize = 11.sp)
    }
}
