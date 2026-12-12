package com.stilo.launcher.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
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

@Composable
fun SettingsDialog(
    simulationRunning: Boolean,
    currentNavApp: NavigationApp,
    onToggleSimulation: () -> Unit,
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
            Text("Configurações & Simulação", color = Color.White, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Modo Simulação OBD2", color = Color.White, fontSize = 14.sp)
                    Switch(
                        checked = simulationRunning,
                        onCheckedChange = { onToggleSimulation() }
                    )
                }

                OutlinedButton(
                    onClick = onSwitchNavigationApp,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFF33CCFF))
                ) {
                    Text(
                        text = "Mapa ativo: ${currentNavApp.displayName} (tocar p/ alternar)",
                        color = Color(0xFF33CCFF),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = {
                        onSimulateWhatsApp()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
                ) {
                    Text("Simular chegada de WhatsApp", color = Color(0xFF0B0E13), fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        onSimulateOverheat()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFE53935))
                ) {
                    Text("Testar alerta de temperatura (104 °C)", color = Color(0xFFE53935))
                }

                OutlinedButton(
                    onClick = {
                        onResetCards()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Restaurar 3 cards padrão", color = Color.White)
                }

                TextButton(
                    onClick = {
                        onOpenAndroidSettings()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Abrir Configurações do Android", color = Color(0xFF26C6DA))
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
