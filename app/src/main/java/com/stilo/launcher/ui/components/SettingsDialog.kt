package com.stilo.launcher.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.stilo.launcher.domain.DtcItem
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
    isReadingDtcs: Boolean,
    dtcStatusMessage: String?,
    dtcCodes: List<DtcItem>,
    notificationSyncEnabled: Boolean,
    whatsappFilterEnabled: Boolean,
    whatsappAllowedContacts: List<String>,
    pairedDevices: List<PairedBtDevice>,
    selectedBtAddress: String?,
    currentNavApp: NavigationApp,
    onSelectSimulation: () -> Unit,
    onSelectProtocol: (ObdProtocol) -> Unit,
    onConnectBluetooth: (String) -> Unit,
    onRefreshBluetooth: () -> Unit,
    onConnectUsb: () -> Unit,
    onScan21xx: () -> Unit,
    onReadDtcs: () -> Unit,
    onClearDtcs: () -> Unit,
    onResetTripFuel: () -> Unit,
    onClearLogs: () -> Unit,
    onSwitchNavigationApp: () -> Unit,
    onSimulateWhatsApp: () -> Unit,
    onSimulateOverheat: () -> Unit,
    onResetCards: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onToggleWhatsAppFilter: (Boolean) -> Unit,
    onAddWhatsAppContact: (String) -> Unit,
    onRemoveWhatsAppContact: (String) -> Unit,
    onSimulateDtc: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var showConfirmClearDtc by remember { mutableStateOf(false) }
    var newContactInput by remember { mutableStateOf("") }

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
                            .heightIn(max = 105.dp)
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

                HorizontalDivider(color = Color(0xFF283140))

                // Diagnóstico de Erros (DTCs da Injeção)
                Text("Diagnóstico de Erros da ECU (Injeção):", color = Color(0xFF9AA5B1), fontSize = 11.sp)
                val canQueryEcu = obdMode != ObdConnectionMode.SIMULATION && !isScanning21xx && !isReadingDtcs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onReadDtcs,
                        enabled = canQueryEcu,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFFB300),
                            disabledContainerColor = Color(0xFF1F2633)
                        )
                    ) {
                        Text(
                            text = if (isReadingDtcs) "Lendo..." else "Ler Erros",
                            color = if (canQueryEcu) Color(0xFF0B0E13) else Color(0xFF9AA5B1),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = { showConfirmClearDtc = true },
                        enabled = canQueryEcu,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (canQueryEcu) Color(0xFFE53935) else Color(0xFF283140))
                    ) {
                        Text(
                            text = "Apagar Erros",
                            color = if (canQueryEcu) Color(0xFFE53935) else Color(0xFF607080),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (!dtcStatusMessage.isNullOrBlank()) {
                    Text(
                        text = dtcStatusMessage,
                        color = if (dtcCodes.isEmpty()) Color(0xFF69F0AE) else Color(0xFFFFB300),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (dtcCodes.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0B0E13), RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        dtcCodes.forEach { dtc ->
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = dtc.code,
                                        color = Color(0xFFFF8A80),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = dtc.statusLabel,
                                        color = Color(0xFFFFD54F),
                                        fontSize = 10.sp
                                    )
                                }
                                Text(
                                    text = dtc.description,
                                    color = Color(0xFFD0D8E0),
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                // Botão de varredura completa 21 00..21 FF
                val canScan = obdMode != ObdConnectionMode.SIMULATION &&
                    obdProtocol == ObdProtocol.FIAT_KWP &&
                    !isScanning21xx && !isReadingDtcs
                OutlinedButton(
                    onClick = onScan21xx,
                    enabled = canScan,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (canScan) Color(0xFF26C6DA) else Color(0xFF283140))
                ) {
                    Text(
                        text = if (isScanning21xx) "Varrendo 21 00..21 FF..." else "Varrer PIDs 21 XX (Avançado)",
                        color = if (canScan) Color(0xFF26C6DA) else Color(0xFF607080),
                        fontSize = 11.sp,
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
                        .height(125.dp)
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
                                    line.contains("OK 21") || line.contains("concluída") || line.contains("54FF") -> Color(0xFF69F0AE)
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

                // Sincronização de Mídia e Mapas (Acesso a Notificações)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (notificationSyncEnabled) Color(0xFF25D366).copy(alpha = 0.14f) else Color(0xFFFFB300).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, if (notificationSyncEnabled) Color(0xFF25D366) else Color(0xFFFFB300))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mídia, Waze/Maps e WhatsApp",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (notificationSyncEnabled) "Sincronização ao vivo ativa" else "Ative o Acesso a Notificações",
                                color = if (notificationSyncEnabled) Color(0xFF69F0AE) else Color(0xFFFFD54F),
                                fontSize = 10.sp
                            )
                        }
                        TextButton(
                            onClick = {
                                onOpenNotificationAccess()
                                onDismiss()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = if (notificationSyncEnabled) "Abrir" else "Ativar",
                                color = Color(0xFF26C6DA),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Filtro de contatos permitidos no WhatsApp
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF1B222D),
                    border = BorderStroke(1.dp, if (whatsappFilterEnabled) Color(0xFF25D366) else Color(0xFF283140))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Filtro de Contatos (WhatsApp)",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (whatsappFilterEnabled) "Exibindo apenas contatos da lista" else "Exibindo todas as mensagens",
                                    color = Color(0xFF9AA5B1),
                                    fontSize = 10.sp
                                )
                            }
                            Switch(
                                checked = whatsappFilterEnabled,
                                onCheckedChange = onToggleWhatsAppFilter
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newContactInput,
                                onValueChange = { newContactInput = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                placeholder = {
                                    Text("Nome do contato (ex: Daniel)", color = Color(0xFF607080), fontSize = 11.sp)
                                },
                                textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 12.sp)
                            )
                            Button(
                                onClick = {
                                    val clean = newContactInput.trim()
                                    if (clean.isNotEmpty()) {
                                        onAddWhatsAppContact(clean)
                                        newContactInput = ""
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Text("Add", color = Color(0xFF0B0E13), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (whatsappAllowedContacts.isEmpty()) {
                            Text(
                                text = "Nenhum contato na lista. Adicione os nomes exatos ou parciais que deseja receber.",
                                color = Color(0xFF788596),
                                fontSize = 10.sp
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                whatsappAllowedContacts.forEach { contact ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF121720), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(contact, color = Color.White, fontSize = 12.sp)
                                        TextButton(
                                            onClick = { onRemoveWhatsAppContact(contact) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                        ) {
                                            Text("Remover", color = Color(0xFFFF8A80), fontSize = 10.sp)
                                        }
                                    }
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

                OutlinedButton(
                    onClick = {
                        onSimulateDtc()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFFFB300))
                ) {
                    Text("Testar Alerta de Erro no Painel", color = Color(0xFFFFB300), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = {
                        onResetTripFuel()
                        Toast.makeText(context, "Média de consumo zerada", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Zerar média", color = Color(0xFFFFB300), fontSize = 12.sp)
                    }
                    TextButton(onClick = onResetCards) {
                        Text("Resetar cards", color = Color.White, fontSize = 12.sp)
                    }
                    TextButton(onClick = {
                        onOpenAndroidSettings()
                        onDismiss()
                    }) {
                        Text("Android", color = Color(0xFF26C6DA), fontSize = 12.sp)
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

    if (showConfirmClearDtc) {
        AlertDialog(
            onDismissRequest = { showConfirmClearDtc = false },
            containerColor = Color(0xFF1B212C),
            title = {
                Text("Apagar erros da ECU?", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "Isso envia o comando 14 FF 00 para limpar os códigos de falha armazenados na injeção e apagar a luz de avaria. Deseja continuar?",
                    color = Color(0xFFD0D8E0),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmClearDtc = false
                        onClearDtcs()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935))
                ) {
                    Text("Apagar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearDtc = false }) {
                    Text("Cancelar", color = Color.White)
                }
            }
        )
    }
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
