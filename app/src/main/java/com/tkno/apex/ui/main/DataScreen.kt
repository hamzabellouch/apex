package com.tkno.apex.ui.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.tkno.apex.R
import com.tkno.apex.model.AppCacheInfo
import com.tkno.apex.ui.component.ConfirmButton
import com.tkno.apex.ui.component.DismissButton
import com.tkno.apex.ui.icon.LeftPanelOpen
import com.tkno.apex.util.AppStorageHelper
import com.tkno.apex.util.RamInfo

@Composable
fun DataScreen(
    runningApps: List<AppCacheInfo>,
    ramInfo: RamInfo,
    totalStorageBytes: Long,
    usedStorageBytes: Long,
    totalCacheBytes: Long,
    onOpenStopWhitelist: () -> Unit,
    onOpenCleanWhitelist: () -> Unit,
    onOpenDrawer: () -> Unit = {},
    showMenuButton: Boolean = false,
    modifier: Modifier = Modifier
) {
    val darkBg = MaterialTheme.colorScheme.background
    val cardBg = MaterialTheme.colorScheme.surfaceContainer
    val stopOrange = Color(0xFFFF6D00)
    val accentBlue = Color(0xFF48AFFF)

    var showMemoryInfoDialog by remember { mutableStateOf(false) }
    var showRunningAppsDialog by remember { mutableStateOf(false) }
    var showStorageDetailsDialog by remember { mutableStateOf(false) }
    var showLiveCacheDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(darkBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp)
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showMenuButton) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier.offset(x = (-12).dp)
                    ) {
                        Icon(
                            imageVector = LeftPanelOpen,
                            contentDescription = stringResource(id = R.string.nav_menu),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                Text(
                    text = stringResource(id = R.string.data_title),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Stop Section (3 Action Circles)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 18.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.stop_title),
                        color = stopOrange,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 12.dp, bottom = 12.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StopActionCircleButton(
                            icon = Icons.Default.Memory,
                            iconSize = 23.dp,
                            label = stringResource(id = R.string.stop_action_memory_info),
                            onClick = { showMemoryInfoDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                        StopActionCircleButton(
                            icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                            label = stringResource(id = R.string.stop_action_whitelist),
                            onClick = onOpenStopWhitelist,
                            modifier = Modifier.weight(1f)
                        )
                        StopActionCircleButton(
                            icon = Icons.Default.Android,
                            label = stringResource(id = R.string.stop_action_running_apps),
                            onClick = { showRunningAppsDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Clean Section (3 Action Circles)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 18.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.clean_title),
                        color = accentBlue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 12.dp, bottom = 12.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CleanActionCircleButton(
                            icon = Icons.Default.Storage,
                            label = stringResource(id = R.string.clean_action_storage_details),
                            onClick = { showStorageDetailsDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                        CleanActionCircleButton(
                            icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                            label = stringResource(id = R.string.clean_action_whitelist),
                            onClick = onOpenCleanWhitelist,
                            modifier = Modifier.weight(1f)
                        )
                        CleanActionCircleButton(
                            icon = Icons.Default.DonutLarge,
                            label = stringResource(id = R.string.clean_action_live_cache),
                            onClick = { showLiveCacheDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    // Memory Info Dialog (from StopScreen)
    if (showMemoryInfoDialog) {
        val usedPercentage = if (ramInfo.totalBytes > 0) ((ramInfo.usedBytes * 100) / ramInfo.totalBytes).toInt() else 0
        AlertDialog(
            onDismissRequest = { showMemoryInfoDialog = false },
            title = {
                Text(
                    text = stringResource(id = R.string.stop_dialog_memory_title),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(id = R.string.stop_dialog_total_ram, ramInfo.totalString),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    )
                    Text(
                        text = stringResource(id = R.string.stop_dialog_used_ram, ramInfo.usedString, usedPercentage),
                        color = Color(0xFFFFB74D),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(id = R.string.stop_dialog_free_ram, ramInfo.freeString),
                        color = stopOrange,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            containerColor = cardBg,
            confirmButton = {
                DismissButton(
                    text = stringResource(id = R.string.stop_dialog_close),
                    contentColor = stopOrange,
                    onClick = { showMemoryInfoDialog = false }
                )
            }
        )
    }

    // Running Apps Dialog (from StopScreen)
    if (showRunningAppsDialog) {
        AlertDialog(
            onDismissRequest = { showRunningAppsDialog = false },
            title = {
                Text(
                    text = stringResource(id = R.string.stop_dialog_running_apps_title, runningApps.size),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                if (runningApps.isEmpty()) {
                    Text(
                        text = stringResource(id = R.string.stop_dialog_no_running_apps),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                    ) {
                        items(runningApps) { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (app.icon != null) {
                                    val bitmap = remember(app.packageName) {
                                        try {
                                            app.icon.toBitmap().asImageBitmap()
                                        } catch (e: Exception) {
                                            null
                                        }
                                    }
                                    if (bitmap != null) {
                                        Image(
                                            bitmap = bitmap,
                                            contentDescription = app.name,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Android,
                                            contentDescription = app.name,
                                            tint = stopOrange,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Android,
                                        contentDescription = app.name,
                                        tint = stopOrange,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = app.name,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = app.packageName,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            },
            containerColor = cardBg,
            confirmButton = {
                DismissButton(
                    text = stringResource(id = R.string.stop_dialog_close),
                    contentColor = stopOrange,
                    onClick = { showRunningAppsDialog = false }
                )
            }
        )
    }

    // Storage Details Dialog (from CleanScreen)
    if (showStorageDetailsDialog) {
        AlertDialog(
            onDismissRequest = { showStorageDetailsDialog = false },
            title = {
                Text(
                    text = stringResource(id = R.string.clean_dialog_storage_details_title),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(id = R.string.clean_dialog_total_storage, AppStorageHelper.formatSize(totalStorageBytes)),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    )
                    Text(
                        text = stringResource(id = R.string.clean_dialog_used_storage, AppStorageHelper.formatSize(usedStorageBytes)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                    Text(
                        text = stringResource(id = R.string.clean_dialog_clearable_cache, AppStorageHelper.formatSize(totalCacheBytes)),
                        color = accentBlue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            containerColor = cardBg,
            confirmButton = {
                DismissButton(
                    text = stringResource(id = R.string.clean_dialog_close),
                    onClick = { showStorageDetailsDialog = false }
                )
            }
        )
    }

    // Live Cache Dialog (from CleanScreen)
    if (showLiveCacheDialog) {
        AlertDialog(
            onDismissRequest = { showLiveCacheDialog = false },
            title = {
                Text(
                    text = stringResource(id = R.string.clean_dialog_live_cache_title),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(id = R.string.clean_dialog_live_cache_desc, AppStorageHelper.formatSize(totalCacheBytes)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp
                )
            },
            containerColor = cardBg,
            confirmButton = {
                ConfirmButton(
                    text = stringResource(id = R.string.clean_dialog_ok),
                    onClick = { showLiveCacheDialog = false }
                )
            }
        )
    }
}
