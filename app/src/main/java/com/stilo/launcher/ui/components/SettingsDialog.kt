package com.stilo.launcher.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stilo.launcher.domain.NavigationApp
import com.stilo.launcher.domain.ObdConnectionMode
import com.stilo.launcher.domain.PairedBtDevice

@Composable
fun SettingsDialog(
    obdMode: ObdConnectionMode,
    obdStatusText: String,
    pairedDevices: List<PairedBtDevice>,
    selectedBtAddress: String?,
    currentNavApp: NavigationApp,
    onSelectSimulation: () -> Unit,
    onConnectBluetooth: (String) -> Unit,
    onRefreshBluetooth: () -> Unit,
    onConnectUsb: () -> Unit,
    onSwitchNavigationApp: () -> Unit,
    onSimulateWhatsApp: () -> Unit,
    onSimulateOverheat: () -> Unit,
    onResetCards: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF151A22),
        title = {
            Text("OBD2 & Configurações", color = Color.White, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

                // Lista de dispositivos Bluetooth pareados (ex.: OBDII)
                if (pairedDevices.isNotEmpty()) {
                    Text("Dispositivos Bluetooth pareados (toque para conectar):", color = Color(0xFF9AA5B1), fontSize = 11.sp)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(pairedDevices, key = { it.address }) { dev ->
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
