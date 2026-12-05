package com.qwe123535.bamotionswap.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.qwe123535.bamotionswap.export.ExportFormat
import com.qwe123535.bamotionswap.export.ExportManager
import com.qwe123535.bamotionswap.export.ExportOptions
import com.qwe123535.bamotionswap.render.ViewerGlView
import java.io.File

@Composable
fun ExportDialog(vm: ViewerViewModel, glView: ViewerGlView?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var format by remember { mutableStateOf(ExportFormat.PNG) }
    var width by remember { mutableStateOf(1080) }
    var height by remember { mutableStateOf(1440) }
    var transparent by remember { mutableStateOf(false) }
    var fps by remember { mutableStateOf(20) }
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var result by remember { mutableStateOf<File?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text("导出") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExportFormat.entries.forEach { f ->
                        FilterChip(
                            selected = format == f,
                            onClick = { format = f },
                            label = { Text(f.label, fontSize = 11.sp) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("尺寸", fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(720 to 960, 1080 to 1440, 1440 to 1920, 2048 to 2048).forEach { (w, h) ->
                        FilterChip(
                            selected = width == w && height == h,
                            onClick = { width = w; height = h },
                            label = { Text("${w}×${h}", fontSize = 11.sp) },
                        )
                    }
                }
                if (format != ExportFormat.PNG) {
                    Spacer(Modifier.height(10.dp))
                    Text("帧率 $fps fps（时长取当前动画全长）", fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10, 15, 20, 30).forEach { f ->
                            FilterChip(selected = fps == f, onClick = { fps = f }, label = { Text("$f", fontSize = 11.sp) })
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("透明背景", fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(checked = transparent, onCheckedChange = { transparent = it })
                }
                if (running) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text("${(progress * 100).toInt()}%", fontSize = 11.sp)
                }
                result?.let { file ->
                    Spacer(Modifier.height(10.dp))
                    Text("已保存：${file.name}", fontSize = 12.sp)
                    TextButton(onClick = {
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "*/*"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "分享导出文件"))
                    }) { Text("分享文件") }
                }
                errorMsg?.let {
                    Spacer(Modifier.height(8.dp))
                    Text("失败：$it", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !running && glView != null,
                onClick = {
                    val view = glView ?: return@Button
                    val state = view.state
                    val duration = state.player.duration
                    running = true
                    progress = 0f
                    result = null
                    errorMsg = null
                    val name = "BA_${System.currentTimeMillis()}.${format.extension}"
                    val target = vm.exportPathFor(name)
                    val options = ExportOptions(
                        format = format,
                        width = width,
                        height = height,
                        fps = fps,
                        transparent = transparent,
                        startTime = 0f,
                        endTime = if (duration > 0f) duration else 1f,
                    )
                    ExportManager().export(
                        glView = view,
                        options = options,
                        fileName = target.absolutePath,
                        onProgress = { p -> progress = p },
                        onDone = { file, err ->
                            running = false
                            result = file
                            errorMsg = err
                        },
                    )
                },
            ) { Text(if (running) "导出中…" else "开始导出") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !running) { Text("关闭") }
        },
    )
}
