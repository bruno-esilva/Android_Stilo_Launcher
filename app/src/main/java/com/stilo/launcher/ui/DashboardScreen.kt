package com.stilo.launcher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stilo.launcher.R
import com.stilo.launcher.domain.DashboardState
import com.stilo.launcher.domain.DtcItem
import com.stilo.launcher.domain.ManeuverDirection
import com.stilo.launcher.domain.MediaState
import com.stilo.launcher.domain.MetricType
import com.stilo.launcher.domain.NavigationApp
import com.stilo.launcher.domain.NavigationPreviewState
import com.stilo.launcher.domain.ObdConnectionMode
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
private val WazeBlue = Color(0xFF33CCFF)
private val MapsBlue = Color(0xFF4285F4)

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
    onSwitchNavigationApp: () -> Unit,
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
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. DOCK LATERAL ESQUERDO REDUZIDO (~11%)
            LeftDock(
                modifier = Modifier
                    .weight(0.11f)
                    .fillMaxHeight(),
                obdConnected = state.obdConnected,
                obdMode = state.obdMode,
                onOpenNavigation = onOpenNavigation,
                onOpenAppDrawer = onOpenAppDrawer,
                onOpenSettings = onOpenSettings
            )

            // 2. PAINEL DE TELEMETRIA CENTRAL (~54%)
            TelemetryCenter(
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxHeight(),
                state = state,
                onCardLongClick = { index -> editingSlotIndex = index },
                onDtcClick = onOpenSettings
            )

            // 3. COLUNA DE CONTEXTO DIREITA (~35%) — Mídia compacta + Mapas + WhatsApp
            RightContextPanel(
                modifier = Modifier
                    .weight(0.35f)
                    .fillMaxHeight(),
                media = state.media,
                navigation = state.navigation,
                messages = state.messages,
                whatsappFilterEnabled = state.whatsappFilterEnabled,
                onPlayPause = onPlayPause,
                onNextTrack = onNextTrack,
                onPrevTrack = onPrevTrack,
                onOpenNavigation = onOpenNavigation,
                onSwitchNavigationApp = onSwitchNavigationApp,
                onReadMessage = onReadMessage
            )
        }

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
    obdMode: ObdConnectionMode,
    onOpenNavigation: () -> Unit,
    onOpenAppDrawer: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var timeText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
        val dateFmt = SimpleDateFormat("dd MMM", Locale("pt", "BR"))
        while (true) {
            val now = Date()
            timeText = timeFmt.format(now)
            dateText = dateFmt.format(now).uppercase()
            delay(10_000)
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = CardBg,
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = timeText,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = dateText,
                    color = Color(0xFF9AA5B1),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Spacer(Modifier.height(8.dp))

                // Indicador OBD2 compacto
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (obdConnected) AccentGreen.copy(alpha = 0.16f) else AccentRed.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, if (obdConnected) AccentGreen else AccentRed)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (obdConnected) AccentGreen else AccentRed)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = when {
                                obdMode == ObdConnectionMode.SIMULATION -> "SIM"
                                obdConnected && obdMode == ObdConnectionMode.BLUETOOTH -> "BT"
                                obdConnected && obdMode == ObdConnectionMode.USB -> "USB"
                                else -> "OFF"
                            },
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DockButton(Icons.Rounded.Navigation, WazeBlue, onOpenNavigation)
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
        modifier = Modifier.size(48.dp),
        shape = RoundedCornerShape(13.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = Color(0xFF1F2633)
        )
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun TelemetryCenter(
    modifier: Modifier,
    state: DashboardState,
    onCardLongClick: (Int) -> Unit,
    onDtcClick: () -> Unit
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        RpmArcGauge(
            rpm = state.rpm,
            maxRpm = state.maxRpm,
            redlineRpm = state.redlineRpm,
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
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
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    lineHeight = 54.sp
                )
                Spacer(Modifier.width(6.dp))
                Column(modifier = Modifier.padding(bottom = 8.dp)) {
                    Text("km/h", color = Color(0xFF9AA5B1), fontSize = 16.sp)
                    Text(
                        text = if (state.gear == 0) "N" else "${state.gear}ª",
                        color = AccentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Alerta de erros (DTC) da ECU logo abaixo da velocidade e acima do carro
            if (state.dtcCodes.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                DtcAlertStrip(
                    dtcs = state.dtcCodes,
                    onClick = onDtcClick
                )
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

        // Grade 2x3 (6 cards de telemetria personalizáveis)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            state.selectedSlots.chunked(3).forEachIndexed { rowIdx, rowMetrics ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowMetrics.forEachIndexed { colIdx, metric ->
                        val slotIndex = rowIdx * 3 + colIdx
                        val rawValue = state.values[metric] ?: "--"
                        TelemetryCard(
                            modifier = Modifier.weight(1f),
                            metric = metric,
                            value = rawValue,
                            onLongClick = { onCardLongClick(slotIndex) }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(3.dp))
        Text(
            text = "FIAT STILO • SEGURE UM CARD PARA PERSONALIZAR",
            color = Color(0xFF64748B),
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DtcAlertStrip(
    dtcs: List<DtcItem>,
    onClick: () -> Unit
) {
    val first = dtcs.first()
    val codesPreview = dtcs.take(3).joinToString(", ") { it.code }
    val extra = if (dtcs.size > 3) " +${dtcs.size - 3}" else ""

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth(0.94f),
        shape = RoundedCornerShape(10.dp),
        color = AccentRed.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, AccentRed)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = "Erro ECU",
                tint = Color(0xFFFFB300),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${dtcs.size} ERRO(S) ECU • $codesPreview$extra",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = first.description,
                    color = Color(0xFFFFCDD2),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color(0xFFFF8A80),
                modifier = Modifier.size(16.dp)
            )
        }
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
            val stroke = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round)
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
            .height(72.dp)
            .clip(RoundedCornerShape(15.dp))
            .combinedClickable(
                onClick = {},
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(15.dp),
        color = if (isAlert) AccentRed.copy(alpha = 0.22f) else CardBg,
        border = BorderStroke(1.dp, if (isAlert) AccentRed else CardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = metric.icon,
                contentDescription = metric.label,
                tint = if (isAlert) AccentRed else AccentCyan,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = metric.label,
                color = Color(0xFF9AA5B1),
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = metric.unit,
                    color = if (isAlert) AccentRed else AccentCyan,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun RightContextPanel(
    modifier: Modifier,
    media: MediaState,
    navigation: NavigationPreviewState,
    messages: List<WhatsAppMessage>,
    whatsappFilterEnabled: Boolean,
    onPlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onPrevTrack: () -> Unit,
    onOpenNavigation: () -> Unit,
    onSwitchNavigationApp: () -> Unit,
    onReadMessage: (WhatsAppMessage) -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. CARD DE MÍDIA COMPACTO (altura reduzida)
        CompactMediaCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.22f),
            media = media,
            onPlayPause = onPlayPause,
            onNextTrack = onNextTrack,
            onPrevTrack = onPrevTrack
        )

        // 2. PRÉVIA DO APLICATIVO DE MAPAS EM USO (Waze / Google Maps)
        NavigationPreviewCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.44f),
            navigation = navigation,
            onOpenNavigation = onOpenNavigation,
            onSwitchNavigationApp = onSwitchNavigationApp
        )

        // 3. CARD DE NOTIFICAÇÕES WHATSAPP
        WhatsAppCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.34f),
            messages = messages,
            filterEnabled = whatsappFilterEnabled,
            onReadMessage = onReadMessage
        )
    }
}

@Composable
private fun CompactMediaCard(
    modifier: Modifier,
    media: MediaState,
    onPlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onPrevTrack: () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = CardBg,
        border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AccentRed.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MusicNote, null, tint = AccentRed, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = media.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = media.artist,
                        color = Color(0xFF9AA5B1),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Controles compactos integrados na mesma linha
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevTrack, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    FilledIconButton(
                        onClick = onPlayPause,
                        modifier = Modifier.size(34.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White)
                    ) {
                        Icon(
                            imageVector = if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = BgDark,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onNextTrack, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }

            LinearProgressIndicator(
                progress = { media.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape),
                color = AccentRed,
                trackColor = Color(0xFF283140)
            )
        }
    }
}

@Composable
private fun NavigationPreviewCard(
    modifier: Modifier,
    navigation: NavigationPreviewState,
    onOpenNavigation: () -> Unit,
    onSwitchNavigationApp: () -> Unit
) {
    val accent = if (navigation.app == NavigationApp.WAZE) WazeBlue else MapsBlue
    val maneuverIcon = when (navigation.direction) {
        ManeuverDirection.RIGHT -> Icons.Rounded.TurnRight
        ManeuverDirection.LEFT -> Icons.Rounded.TurnLeft
        ManeuverDirection.STRAIGHT -> Icons.Rounded.Straight
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenNavigation),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF121924),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Fundo de mapa escuro estilizado com rota animada
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Grade sutil de vias urbanas
                val gridColor = Color(0xFF1F2B3D)
                for (i in 1..4) {
                    val y = h * (i / 5f)
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 2f)
                }
                for (i in 1..4) {
                    val x = w * (i / 5f)
                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 2f)
                }

                // Rota principal destacada
                val routePath = Path().apply {
                    moveTo(w * 0.22f, h * 0.96f)
                    lineTo(w * 0.42f, h * 0.58f)
                    when (navigation.direction) {
                        ManeuverDirection.RIGHT -> lineTo(w * 0.85f, h * 0.46f)
                        ManeuverDirection.LEFT -> lineTo(w * 0.12f, h * 0.42f)
                        ManeuverDirection.STRAIGHT -> lineTo(w * 0.52f, h * 0.14f)
                    }
                }
                drawPath(
                    path = routePath,
                    color = accent.copy(alpha = 0.25f),
                    style = Stroke(width = 18f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = routePath,
                    color = accent,
                    style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Ponto de posição atual avançando na rota
                val t = navigation.routeProgress.coerceIn(0f, 1f)
                val posX = w * (0.22f + (0.42f - 0.22f) * t)
                val posY = h * (0.96f + (0.58f - 0.96f) * t)
                drawCircle(color = accent.copy(alpha = 0.30f), radius = 16f, center = Offset(posX, posY))
                drawCircle(color = Color.White, radius = 7f, center = Offset(posX, posY))
            }

            // Gradiente escuro suave para leitura confortável dos textos
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC0D131C),
                                Color(0x550D131C),
                                Color(0xDD0D131C)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Cabeçalho: App ativo (toque para alternar Waze/Maps) + ETA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        onClick = onSwitchNavigationApp,
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.20f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Navigation, null, tint = accent, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (navigation.isLiveSynced) "${navigation.app.displayName.uppercase()} • AO VIVO" else navigation.app.displayName.uppercase(),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = "${navigation.remainingMinutes} min • ${navigation.remainingDistance}",
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Instrução de manobra principal
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, accent)
                    ) {
                        Icon(
                            imageVector = maneuverIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(28.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = navigation.distanceToManeuver,
                            color = accent,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            lineHeight = 20.sp
                        )
                        Text(
                            text = navigation.nextInstruction,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 15.sp
                        )
                    }
                }

                // Rodapé: chegada estimada + dica de toque
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Chegada: ${navigation.eta}",
                        color = Color(0xFF9AA5B1),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Toque para abrir",
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun WhatsAppCard(
    modifier: Modifier,
    messages: List<WhatsAppMessage>,
    filterEnabled: Boolean,
    onReadMessage: (WhatsAppMessage) -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = CardBg,
        border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Chat, null, tint = AccentGreen, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("WHATSAPP", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (filterEnabled) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = AccentGreen.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = "FILTRO",
                            color = AccentGreen,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("${messages.size} msgs", color = Color(0xFF9AA5B1), fontSize = 10.sp)
            }

            messages.firstOrNull()?.let { msg ->
                Surface(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    shape = RoundedCornerShape(11.dp),
                    color = Color(0xFF1E2530)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = msg.sender,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = { onReadMessage(msg) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Icon(Icons.Rounded.VolumeUp, null, tint = AccentGreen, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Ouvir", color = AccentGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(
                            text = msg.preview,
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 14.sp
                        )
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
