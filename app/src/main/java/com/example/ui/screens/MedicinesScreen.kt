package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BrandNavy

@Composable
fun MedicinesScreen(onNavigate: (String) -> Unit) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text("MEDICINE SAFETY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text("Use medicines safely", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = BrandNavy)
            Text(
                "Safe medication use depends on your medical history, allergies, and pharmacist guidance.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Never guess personal doses", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                    Text(
                        "AI Doctor does not prescribe or change medication doses. Always confirm with a licensed doctor or pharmacist.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Safety Checklist", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)
                Text("• Check the generic name, strength, expiry date, and seal.", style = MaterialTheme.typography.bodyMedium)
                Text("• Keep your allergies list updated before consulting a doctor.", style = MaterialTheme.typography.bodyMedium)
                Text("• Buy from registered pharmacies verified by Ghana FDA / Pharmacy Council.", style = MaterialTheme.typography.bodyMedium)
                Text("• Dial 112 immediately if someone experiences a severe allergic reaction or accidental overdose.", style = MaterialTheme.typography.bodyMedium)
            }
        }

        Button(onClick = { onNavigate("medications") }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Medication, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Manage My Medication Schedule")
        }

        OutlinedButton(onClick = { onNavigate("assistant") }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Ask AI About Medicine Terms")
        }

        OutlinedButton(
            onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://fdaghana.gov.gh/")))
                } catch (_: Exception) {
                    Toast.makeText(context, "Unable to open Ghana FDA website", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open Ghana FDA Safety Alerts")
        }
    }
}
