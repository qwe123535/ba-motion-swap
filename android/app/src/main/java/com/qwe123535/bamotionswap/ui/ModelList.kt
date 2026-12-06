package com.qwe123535.bamotionswap.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qwe123535.bamotionswap.data.ModelEntry

private val iconCache = java.util.Collections.synchronizedMap(HashMap<String, androidx.compose.ui.graphics.ImageBitmap?>())

@Composable
fun ModelIconFromAssets(path: String, size: Int = 44) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bmp = remember(path) {
        if (path.isEmpty()) null
        else iconCache.getOrPut(path) {
            runCatching {
                ctx.assets.open(path).use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(bitmap = bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size.dp))
        } else {
            Text(text = "?", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ModelListPane(
    vm: ViewerViewModel,
    onPick: (ModelEntry) -> Unit,
) {
    var search by remember { mutableStateOf(vm.query) }
    val models = remember(vm.query, vm.onlyDownloaded, vm.onlyStudents, vm.onlyNpc, vm.manifest, vm.cachedBytes) {
        vm.filteredModels()
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                BasicTextField(
                    value = search,
                    onValueChange = {
                        search = it
                        vm.query = it
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                    decorationBox = { inner ->
                        if (search.isEmpty()) {
                            Text("搜索学生（/）", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                        }
                        inner()
                    },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = vm.onlyDownloaded,
                onClick = { vm.onlyDownloaded = !vm.onlyDownloaded },
                label = { Text("已下载") },
            )
            FilterChip(
                selected = vm.onlyStudents,
                onClick = { vm.onlyStudents = !vm.onlyStudents },
                label = { Text("仅学生") },
            )
            FilterChip(
                selected = vm.onlyFavorites,
                onClick = { vm.onlyFavorites = !vm.onlyFavorites },
                label = { Text("收藏") },
            )
        }

        Text(
            text = "${models.size} 个模型 · 已缓存 ${formatBytes(vm.cachedBytes)}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )

        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            items(models, key = { it.name }) { entry ->
                val selected = (if (vm.tab == 0) vm.current?.name else vm.motion?.name) == entry.name
                val cached = vm.repo.isCached(entry)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                        .clickable { onPick(entry) }
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ModelIconFromAssets(entry.iconAsset)
                    Column(modifier = Modifier.weight(1f)) {
                        val zh = vm.chineseName(entry)
                        Text(
                            text = zh ?: entry.name,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 14.sp,
                        )
                        if (zh != null) {
                            Text(entry.name, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Text(
                            text = formatBytes(entry.size) + if (cached) " · 已下载" else "",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { vm.toggleFavorite(entry) }) {
                        Icon(
                            if (vm.isFavorite(entry)) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = "收藏",
                            modifier = Modifier.size(18.dp),
                            tint = if (vm.isFavorite(entry)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (selected) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    } else if (!cached) {
                        IconButton(onClick = { onPick(entry) }) {
                            Icon(
                                Icons.Default.Download,
                                contentDescription = "下载",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                androidx.compose.foundation.layout.Spacer(modifier = Modifier.size(2.dp))
            }
        }
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format("%.2f GB", bytes / 1024.0 / 1024 / 1024)
    bytes >= 1024L * 1024 -> String.format("%.1f MB", bytes / 1024.0 / 1024)
    bytes >= 1024 -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
