package com.tkno.apex.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tkno.apex.R
import com.tkno.apex.ui.component.DismissButton
import com.tkno.apex.ui.icon.HistoryOff
import com.tkno.apex.ui.icon.InfoOutline
import com.tkno.apex.ui.icon.LeftPanelOpen
import com.tkno.apex.util.AppStorageHelper
import com.tkno.apex.util.RamInfo

val OptimizePurple = Color(0xFF9333EA)

@Composable
fun OptimizeScreen(
    optimizeAppsCount: Int,
    runningAppsCount: Int,
    ramInfo: RamInfo,
    totalStorageBytes: Long,
    usedStorageBytes: Long,
    totalCacheBytes: Long,
    onOpenHistory: () -> Unit,
    onOpenDrawer: () -> Unit = {},
    showMenuButton: Boolean = true,
    showInfoIcon: Boolean = false,
    isHistoryEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val darkBg = MaterialTheme.colorScheme.background
    val cardBg = MaterialTheme.colorScheme.surfaceContainer
    val stopOrange = Color(0xFFFF6D00)
    val optimizePurple = OptimizePurple

    var showOptimizeInfoDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(darkBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 148.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar (matching StopScreen)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (showMenuButton) Modifier.offset(x = (-12).dp) else Modifier
                ) {
                    if (showMenuButton) {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(
                                imageVector = LeftPanelOpen,
                                contentDescription = stringResource(id = R.string.nav_menu),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                    Text(
                        text = stringResource(id = R.string.optimize_title),
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onOpenHistory,
                    enabled = isHistoryEnabled
                ) {
                    Icon(
                        imageVector = if (isHistoryEnabled) Icons.Default.History else HistoryOff,
                        contentDescription = stringResource(id = R.string.optimize_history_icon_desc),
                        tint = if (isHistoryEnabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.38f)
                    )
                }
            }

            // Dynamic gauge target calculation based on max 50 apps capacity (matching StopScreen)
            val targetFraction = remember(optimizeAppsCount) {
                if (optimizeAppsCount == 0) 0.0f else (optimizeAppsCount.toFloat() / 50f).coerceIn(0.02f, 1.0f)
            }
            val progressAnimatable = remember { Animatable(0f) }

            LaunchedEffect(optimizeAppsCount) {
                progressAnimatable.snapTo(0f)
                progressAnimatable.animateTo(
                    targetValue = targetFraction,
                    animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing)
                )
            }

            val animatedRatio = if (targetFraction > 0f) (progressAnimatable.value / targetFraction).coerceIn(0f, 1f) else 0f
            val displayAppsCount = (optimizeAppsCount * animatedRatio).toInt()

            val gaugeTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh

            // Circular Gauge Card for Optimize
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 16.dp.toPx()
                    val radius = (size.minDimension - strokeWidth) / 2 * 0.85f
                    val center = Offset(size.width / 2, size.height / 2 - 10.dp.toPx())

                    // Track Arc
                    drawArc(
                        color = gaugeTrackColor,
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2, radius * 2),
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )

                    // Fill Arc (Purple)
                    drawArc(
                        color = optimizePurple,
                        startAngle = 135f,
                        sweepAngle = 270f * progressAnimatable.value,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2, radius * 2),
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }

                // Gauge Text Inside
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.offset(y = (-10).dp)
                ) {
                    Text(
                        text = displayAppsCount.toString(),
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 32.sp,
                        textAlign = TextAlign.Center
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(id = R.string.stop_gauge_apps),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (showInfoIcon && optimizeAppsCount > 0) {
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = { showOptimizeInfoDialog = true },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(
                                    imageVector = InfoOutline,
                                    contentDescription = stringResource(id = R.string.optimize_info_icon_desc),
                                    tint = optimizePurple,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(id = R.string.optimize_gauge_subtitle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }

                // Gauge End Labels
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp, vertical = 16.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.stop_gauge_zero),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = 16.dp, y = (-24).dp)
                    )
                    Text(
                        text = stringResource(id = R.string.stop_gauge_active_count, optimizeAppsCount),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-16).dp, y = (-24).dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Row 1: Stop Stats (Running, RAM Used, RAM Free)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StopStatItem(
                    color = stopOrange,
                    title = stringResource(id = R.string.stop_stat_running_title),
                    value = stringResource(id = R.string.stop_stat_running_value, runningAppsCount),
                    modifier = Modifier.weight(1f)
                )
                StopStatItem(
                    color = Color(0xFFFFB74D),
                    title = stringResource(id = R.string.stop_stat_ram_used),
                    value = ramInfo.usedString,
                    modifier = Modifier.weight(1f)
                )
                StopStatItem(
                    color = stopOrange,
                    title = stringResource(id = R.string.stop_stat_free_ram),
                    value = ramInfo.freeString,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Row 2: Clean Stats (Total, Used, Cache)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CleanStatItem(
                    color = Color(0xFF2EC4B6),
                    title = stringResource(id = R.string.clean_stat_total),
                    value = AppStorageHelper.formatSize(totalStorageBytes),
                    modifier = Modifier.weight(1f)
                )
                CleanStatItem(
                    color = Color(0xFF3B82F6),
                    title = stringResource(id = R.string.clean_stat_used),
                    value = AppStorageHelper.formatSize(usedStorageBytes),
                    modifier = Modifier.weight(1f)
                )
                CleanStatItem(
                    color = Color(0xFFEC4899),
                    title = stringResource(id = R.string.clean_stat_cache),
                    value = AppStorageHelper.formatSize(totalCacheBytes),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showOptimizeInfoDialog) {
        AlertDialog(
            onDismissRequest = { showOptimizeInfoDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = InfoOutline,
                        contentDescription = null,
                        tint = optimizePurple,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(id = R.string.optimize_info_icon_desc),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(id = R.string.stop_info_dialog_desc),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp
                    )
                    Text(
                        text = stringResource(id = R.string.clean_info_dialog_desc),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp
                    )
                }
            },
            containerColor = cardBg,
            confirmButton = {
                DismissButton(
                    text = stringResource(id = R.string.stop_dialog_close),
                    contentColor = optimizePurple,
                    onClick = { showOptimizeInfoDialog = false }
                )
            }
        )
    }
}
