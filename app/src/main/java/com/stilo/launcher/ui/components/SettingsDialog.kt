package com.stilo.launcher.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stilo.launcher.domain.NavigationApp
import com.stilo.launcher.domain.ObdConnectionMode
import com.stilo.launcher.domain.ObdProtocol
import com.stilo.launcher.domain.PairedBtDevice

@Composable
fun SettingsDialog(
    obdMode: ObdConnectionMode,
    obdProtocol: ObdProtocol,
    obdStatusText: String,
    obdLogs: List<String>,
    isScanning21xx: Boolean,
    pairedDevices: List<PairedBtDevice>,
    selectedBtAddress: String?,
    currentNavApp: NavigationApp,
    onSelectSimulation: () -> Unit,
    onSelectProtocol: (ObdProtocol) -> Unit,
    onConnectBluetooth: (String) -> Unit,
    onRefreshBluetooth: () -> Unit,
    onConnectUsb: () -> Unit,
    onScan21xx: () -> Unit,
    onClearLogs: () -> Unit,
    onSwitchNavigationApp: () -> Unit,
    onSimulateWhatsApp: () -> Unit,
    onSimulateOverheat: () -> Unit,
    onResetCards: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF151A22),
        title = {
            Text("OBD2 & Configurações", color = Color.White, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Status: $obdStatusText",
                    color = Color(0xFF26C6DA),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                // Seletor de fonte de dados OBD2
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ModeChip(
                        label = "Simulação",
                        selected = obdMode == ObdConnectionMode.SIMULATION,
                        modifier = Modifier.weight(1f),
                        onClick = onSelectSimulation
                    )
                    ModeChip(
                        label = "Bluetooth",
                        selected = obdMode == ObdConnectionMode.BLUETOOTH,
                        modifier = Modifier.weight(1f),
                        onClick = onRefreshBluetooth
                    )
                    ModeChip(
                        label = "USB",
                        selected = obdMode == ObdConnectionMode.USB,
                        modifier = Modifier.weight(1f),
                        onClick = onConnectUsb
                    )
                }

                // Seletor de protocolo ELM327 (Fiat KWP / OBD2)
                Text(
                    text = "Protocolo OBD2 (${obdProtocol.description}):",
                    color = Color(0xFF9AA5B1),
                    fontSize = 11.sp
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ObdProtocol.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pair.forEach { proto ->
                                ModeChip(
                                    label = proto.shortLabel,
                                    selected = obdProtocol == proto,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSelectProtocol(proto) }
                                )
                            }
                        }
                    }
                }

                // Lista de dispositivos Bluetooth pareados
                if (pairedDevices.isNotEmpty()) {
                    Text(
                        text = "Dispositivos Bluetooth pareados (toque para conectar):",
                        color = Color(0xFF9AA5B1),
                        fontSize = 11.sp
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 110.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pairedDevices.forEach { dev ->
                            val isSelected = dev.address == selectedBtAddress && obdMode == ObdConnectionMode.BLUETOOTH
                            Surface(
                                onClick = { onConnectBluetooth(dev.address) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) Color(0xFF25D366).copy(alpha = 0.18f) else Color(0xFF1E2530),
                                border = BorderStroke(1.dp, if (isSelected) Color(0xFF25D366) else Color(0xFF283140))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(dev.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(dev.address, color = Color(0xFF9AA5B1), fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }

                // Botão de varredura completa 21 00..21 FF
                val canScan = obdMode != ObdConnectionMode.SIMULATION &&
                    obdProtocol == ObdProtocol.FIAT_KWP &&
                    !isScanning21xx
                Button(
                    onClick = onScan21xx,
                    enabled = canScan,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF26C6DA),
                        disabledContainerColor = Color(0xFF1F2633)
                    )
                ) {
                    Text(
                        text = if (isScanning21xx) "Varrendo 21 00..21 FF..." else "Varrer PIDs 21 XX (ECU Fiat)",
                        color = if (canScan) Color(0xFF0B0E13) else Color(0xFF9AA5B1),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Mini-console de diagnóstico OBD2
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Console OBD2 (respostas brutas):", color = Color(0xFF9AA5B1), fontSize = 11.sp)
                    if (obdLogs.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(obdLogs.joinToString("\n")))
                                    Toast.makeText(context, "Log copiado!", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("Copiar", color = Color(0xFF69F0AE), fontSize = 11.sp)
                            }
                            TextButton(
                                onClick = onClearLogs,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("Limpar", color = Color(0xFF26C6DA), fontSize = 11.sp)
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(155.dp)
                        .background(Color(0xFF0B0E13), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (obdLogs.isEmpty()) {
                        Text(
                            text = "Aguardando conexão Bluetooth/USB...",
                            color = Color(0xFF607080),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            obdLogs.asReversed().forEach { line ->
                                val lineColor = when {
                                    line.contains("OK 21") || line.contains("concluída") -> Color(0xFF69F0AE)
                                    line.contains("ERRO") || line.contains("NO DATA") || line.contains("UNABLE") || line.contains("7F") -> Color(0xFFFF8A80)
                                    else -> Color(0xFF80CBC4)
                                }
                                Text(
                                    text = line,
                                    color = lineColor,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 13.sp
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFF283140))

                OutlinedButton(
                    onClick = onSwitchNavigationApp,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF33CCFF))
                ) {
                    Text(
                        text = "Mapa ativo: ${currentNavApp.displayName} (alternar)",
                        color = Color(0xFF33CCFF),
                        fontSize = 12.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onSimulateWhatsApp()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
                    ) {
                        Text("Testar WhatsApp", color = Color(0xFF0B0E13), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            onSimulateOverheat()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFE53935))
                    ) {
                        Text("Alerta 104°C", color = Color(0xFFE53935), fontSize = 11.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onResetCards) {
                        Text("Resetar cards", color = Color.White, fontSize = 12.sp)
                    }
                    TextButton(onClick = {
                        onOpenAndroidSettings()
                        onDismiss()
                    }) {
                        Text("Config. Android", color = Color(0xFF26C6DA), fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = Color.White)
            }
        }
    )
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) Color(0xFF26C6DA).copy(alpha = 0.22f) else Color(0xFF1F2633),
        border = BorderStroke(1.dp, if (selected) Color(0xFF26C6DA) else Color(0xFF283140))
    ) {
        Box(
            modifier = Modifier.padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) Color(0xFF26C6DA) else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
