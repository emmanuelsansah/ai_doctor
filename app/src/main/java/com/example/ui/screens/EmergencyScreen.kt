package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalPhone
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BrandNavy

@Composable
fun EmergencyScreen(onOpenLocator: () -> Unit) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var checkedSigns by remember { mutableStateOf(setOf<String>()) }

    val warningSigns = listOf(
        "Sudden chest pain, tightness, or pressure",
        "Severe trouble breathing or choking",
        "Face drooping, arm weakness, or slurred speech",
        "Heavy bleeding that does not stop",
        "Unconsciousness, fainting, or seizures"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text("IMMEDIATE ASSISTANCE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            Text("Emergency Assistance", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = BrandNavy)
            Text(
                "If anyone is in severe distress or life-threatening danger, call emergency services right away.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(44.dp))
                Text("Ghana Emergency Lines", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                Text(
                    "Dial 112 for National Emergency or 193 for the National Ambulance Service.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")))
                            } catch (_: Exception) {
                                Toast.makeText(context, "Dial 112 on your phone", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.LocalPhone, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Call 112", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:193")))
                            } catch (_: Exception) {
                                Toast.makeText(context, "Dial 193 on your phone", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.LocalPhone, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ambulance 193", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp)) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Quick Red-Flag Check", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)
                Text("Check any symptoms present right now:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                warningSigns.forEach { sign ->
                    val checked = sign in checkedSigns
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                checkedSigns = if (checked) checkedSigns - sign else checkedSigns + sign
                            }
                        )
                        Text(sign, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (checkedSigns.isNotEmpty()) {
                    Text(
                        "One or more emergency signs selected. Please call 112 / 193 or head to the nearest emergency hospital immediately.",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onOpenLocator,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.LocalHospital, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Find Nearest 24-Hour Hospital")
        }
    }
}
