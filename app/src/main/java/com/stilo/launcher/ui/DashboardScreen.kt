package com.stilo.launcher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.stilo.launcher.R
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stilo.launcher.domain.DashboardState
import com.stilo.launcher.domain.MediaState
import com.stilo.launcher.domain.MetricType
import com.stilo.launcher.domain.WhatsAppMessage
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

private val BgDark = Color(0xFF0B0E13)
private val CardBg = Color(0xFF151A22)
private val CardBorder = Color(0xFF283140)
private val AccentRed = Color(0xFFE53935)
private val AccentCyan = Color(0xFF26C6DA)
private val AccentGreen = Color(0xFF25D366)

@Composable
fun DashboardScreen(
    state: DashboardState,
    onSlotMetricChange: (slotIndex: Int, newMetric: MetricType) -> Unit,
    onReadMessage: (WhatsAppMessage) -> Unit,
    onDismissBanner: () -> Unit,
    onPlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onPrevTrack: () -> Unit,
    onOpenAppDrawer: () -> Unit,
    onOpenNavigation: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LeftDock(
                modifier = Modifier
                    .weight(0.16f)
                    .fillMaxHeight(),
                obdConnected = state.obdConnected,
                simulationRunning = state.simulationRunning,
                onOpenNavigation = onOpenNavigation,
                onOpenAppDrawer = onOpenAppDrawer,
                onOpenSettings = onOpenSettings
            )

            TelemetryCenter(
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxHeight(),
                state = state,
                onCardLongClick = { index -> editingSlotIndex = index }
            )

            RightContextPanel(
                modifier = Modifier
                    .weight(0.30f)
                    .fillMaxHeight(),
                media = state.media,
                messages = state.messages,
                onPlayPause = onPlayPause,
                onNextTrack = onNextTrack,
                onPrevTrack = onPrevTrack,
                onReadMessage = onReadMessage
            )
        }

        // Banner flutuante de WhatsApp no topo central
        AnimatedVisibility(
            visible = state.activeBanner != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp)
        ) {
            state.activeBanner?.let { banner ->
                FloatingNotificationBanner(
                    message = banner,
                    onRead = { onReadMessage(banner) },
                    onDismiss = onDismissBanner
                )
            }
        }
    }

    editingSlotIndex?.let { slotIdx ->
        MetricPickerDialog(
            current = state.selectedSlots[slotIdx],
            onSelect = { chosen ->
                onSlotMetricChange(slotIdx, chosen)
                editingSlotIndex = null
            },
            onDismiss = { editingSlotIndex = null }
        )
    }
}

@Composable
private fun FloatingNotificationBanner(
    message: WhatsAppMessage,
    onRead: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(0.56f),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF1A222D),
        border = BorderStroke(1.5.dp, AccentGreen),
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Chat, null, tint = AccentGreen, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = message.sender,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = message.preview,
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = onRead,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.VolumeUp, null, tint = BgDark, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Ouvir", color = BgDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, null, tint = Color(0xFF9AA5B1))
            }
        }
    }
}

@Composable
private fun LeftDock(
    modifier: Modifier,
    obdConnected: Boolean,
    simulationRunning: Boolean,
    onOpenNavigation: () -> Unit,
    onOpenAppDrawer: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var timeText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
        val dateFmt = SimpleDateFormat("EEE, dd MMM", Locale("pt", "BR"))
        while (true) {
            val now = Date()
            timeText = timeFmt.format(now)
            dateText = dateFmt.format(now).uppercase()
            delay(10_000)
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 16.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = timeText,
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = dateText,
                    color = Color(0xFF9AA5B1),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (obdConnected) AccentGreen.copy(alpha = 0.15f) else AccentRed.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, if (obdConnected) AccentGreen else AccentRed)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BluetoothConnected,
                            contentDescription = null,
                            tint = if (obdConnected) AccentGreen else AccentRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (simulationRunning) "MODO SIM" else "OBD2 OFF",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DockButton(Icons.Rounded.Navigation, AccentCyan, onOpenNavigation)
                DockButton(Icons.Rounded.Apps, Color.White, onOpenAppDrawer)
                DockButton(Icons.Rounded.Settings, Color(0xFF9AA5B1), onOpenSettings)
            }
        }
    }
}

@Composable
private fun DockButton(icon: ImageVector, tint: Color, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(56.dp),
        shape = RoundedCornerShape(14.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = Color(0xFF1F2633)
        )
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun TelemetryCenter(
    modifier: Modifier,
    state: DashboardState,
    onCardLongClick: (Int) -> Unit
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        RpmArcGauge(
            rpm = state.rpm,
            maxRpm = state.maxRpm,
            redlineRpm = state.redlineRpm,
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = state.speedKmh.toString(),
                    color = Color.White,
                    fontSize = 68.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    lineHeight = 68.sp
                )
                Spacer(Modifier.width(6.dp))
                Column(modifier = Modifier.padding(bottom = 10.dp)) {
                    Text("km/h", color = Color(0xFF9AA5B1), fontSize = 18.sp)
                    Text(
                        text = if (state.gear == 0) "N" else "${state.gear}ª",
                        color = AccentCyan,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .weight(1f)
                    .padding(vertical = 2.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(AccentRed.copy(alpha = 0.22f), Color.Transparent)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.fiat_stilo),
                    contentDescription = "Fiat Stilo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            state.selectedSlots.forEachIndexed { index, metric ->
                val rawValue = state.values[metric] ?: "--"
                TelemetryCard(
                    modifier = Modifier.weight(1f),
                    metric = metric,
                    value = rawValue,
                    onLongClick = { onCardLongClick(index) }
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = "SEGURE UM CARD PARA PERSONALIZAR • TOQUE EM ENGRENAGEM PARA SIMULAR ALERTAS",
            color = Color(0xFF64748B),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun RpmArcGauge(
    rpm: Int,
    maxRpm: Int,
    redlineRpm: Int,
    modifier: Modifier = Modifier
) {
    val progress = (rpm.toFloat() / maxRpm.toFloat()).coerceIn(0f, 1f)
    val isRedline = rpm >= redlineRpm

    Box(modifier = modifier, contentAlignment = Alignment.BottomCenter) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Round)
            val startAngle = 195f
            val sweepTotal = 150f

            drawArc(
                color = Color(0xFF202836),
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                style = stroke
            )

            val redStart = startAngle + sweepTotal * (redlineRpm.toFloat() / maxRpm)
            val redSweep = sweepTotal * (1f - redlineRpm.toFloat() / maxRpm)
            drawArc(
                color = AccentRed.copy(alpha = 0.35f),
                startAngle = redStart,
                sweepAngle = redSweep,
                useCenter = false,
                style = stroke
            )

            drawArc(
                brush = Brush.horizontalGradient(
                    colors = if (isRedline) listOf(AccentRed, AccentRed)
                    else listOf(AccentCyan, AccentGreen, AccentRed)
                ),
                startAngle = startAngle,
                sweepAngle = sweepTotal * progress,
                useCenter = false,
                style = stroke
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("$rpm RPM", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("REDLINE $redlineRpm", color = AccentRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TelemetryCard(
    modifier: Modifier,
    metric: MetricType,
    value: String,
    onLongClick: () -> Unit
) {
    val numeric = value.toFloatOrNull()
    val isAlert = metric.warningThreshold != null && numeric != null && numeric >= metric.warningThreshold

    Surface(
        modifier = modifier
            .height(94.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = {},
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(16.dp),
        color = if (isAlert) AccentRed.copy(alpha = 0.22f) else CardBg,
        border = BorderStroke(1.dp, if (isAlert) AccentRed else CardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = metric.icon,
                contentDescription = metric.label,
                tint = if (isAlert) AccentRed else AccentCyan,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = metric.label,
                color = Color(0xFF9AA5B1),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = metric.unit,
                    color = if (isAlert) AccentRed else AccentCyan,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun RightContextPanel(
    modifier: Modifier,
    media: MediaState,
    messages: List<WhatsAppMessage>,
    onPlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onPrevTrack: () -> Unit,
    onReadMessage: (WhatsAppMessage) -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.45f),
            shape = RoundedCornerShape(18.dp),
            color = CardBg,
            border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MusicNote, null, tint = AccentRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("REPRODUZINDO", color = AccentRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Column {
                    Text(
                        text = media.title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = media.artist,
                        color = Color(0xFF9AA5B1),
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }

                LinearProgressIndicator(
                    progress = { media.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = Color.White,
                    trackColor = Color(0xFF283140)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onPrevTrack) {
                        Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    FilledIconButton(
                        onClick = onPlayPause,
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White)
                    ) {
                        Icon(
                            imageVector = if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = BgDark,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = onNextTrack) {
                        Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.55f),
            shape = RoundedCornerShape(18.dp),
            color = CardBg,
            border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Chat, null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("WHATSAPP", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("${messages.size} msgs", color = Color(0xFF9AA5B1), fontSize = 11.sp)
                }

                messages.take(2).forEach { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF1E2530)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = msg.sender,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                TextButton(
                                    onClick = { onReadMessage(msg) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Icon(Icons.Rounded.VolumeUp, null, tint = AccentGreen, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ouvir", color = AccentGreen, fontSize = 11.sp)
                                }
                            }
                            Text(
                                text = msg.preview,
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricPickerDialog(
    current: MetricType,
    onSelect: (MetricType) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text("Escolher métrica do card", color = Color.White) },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(260.dp)
            ) {
                items(MetricType.entries) { metric ->
                    val selected = metric == current
                    Surface(
                        onClick = { onSelect(metric) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) AccentCyan.copy(alpha = 0.2f) else Color(0xFF1F2633),
                        border = BorderStroke(1.dp, if (selected) AccentCyan else CardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(metric.icon, null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(metric.label, color = Color.White, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = AccentCyan)
            }
        }
    )
}
