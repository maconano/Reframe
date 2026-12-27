package com.reframe.player.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.reframe.player.ui.i18n.tr
import com.reframe.player.ui.library.LibraryUiState
import com.reframe.player.ui.library.SectionHeader

/**
 * Second-level settings page: manage which folders and single videos are hidden from the library
 * and from random play. Kept out of the main settings list so that page stays short.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryVisibilityScreen(
    state: LibraryUiState,
    onFolderExcludedChange: (String, Boolean) -> Unit,
    onVideoExcludedChange: (String, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility),
        contentPadding = PaddingValues(top = 10.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "title") {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = tr("Back", "返回"),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = tr("Hidden folders & videos", "已隐藏的文件夹和视频"),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = tr(
                        "Hidden items don't appear in the library and are skipped by random play.",
                        "隐藏的内容不会出现在视频库中，也不会被随机播放到。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        item(key = "folders") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionHeader(title = tr("Folders", "文件夹"), subtitle = null, horizontalPadding = 0.dp)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainer,
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = tr(
                                "Turn a folder off to hide all of its videos.",
                                "关闭某个文件夹后，其中的视频都会被隐藏。",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        if (state.folders.isEmpty()) {
                            Text(
                                text = tr("No folders yet", "暂无文件夹"),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        } else {
                            state.folders.forEach { folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = if (folder.excluded) Icons.Rounded.FolderOff else Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = if (folder.excluded) colors.onSurfaceVariant else colors.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folderLabel(folder.name),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (folder.excluded) colors.onSurfaceVariant else colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (folder.count == 1) {
                                                tr("1 video", "1 个视频")
                                            } else {
                                                tr("${folder.count} videos", "${folder.count} 个视频")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Switch(
                                        checked = !folder.excluded,
                                        onCheckedChange = { onFolderExcludedChange(folder.name, !it) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "videos") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionHeader(title = tr("Hidden videos", "单独隐藏的视频"), subtitle = null, horizontalPadding = 0.dp)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surfaceContainer,
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        if (state.excludedVideos.isEmpty()) {
                            Text(
                                text = tr(
                                    "No hidden videos. Turn on \"Exclude from library\" in a video's Smart fit panel to hide it.",
                                    "没有单独隐藏的视频。在视频的 Smart fit 面板中打开“从视频库排除”即可隐藏。",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        } else {
                            state.excludedVideos.forEach { video ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VisibilityOff,
                                        contentDescription = null,
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = video.item.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = folderLabel(video.item.bucket),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(onClick = { onVideoExcludedChange(video.item.key, false) }) {
                                        Text(tr("Restore", "恢复"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun folderLabel(bucket: String): String = when (bucket) {
    "Demo clips" -> tr("Demo clips", "演示片")
    "Imported" -> tr("Imported", "已导入")
    else -> bucket
}
