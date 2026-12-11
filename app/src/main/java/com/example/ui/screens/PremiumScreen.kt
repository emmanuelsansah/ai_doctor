package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserProfile
import com.example.ui.theme.BrandNavy

@Composable
fun PremiumScreen(
    user: UserProfile,
    isSaving: Boolean,
    onActivatePass: (String) -> Unit,
    onBrowseDoctors: () -> Unit,
    onViewReceipts: () -> Unit
) {
    var selectedMethod by remember { mutableStateOf("MTN MoMo") }
    var consentChecked by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    val methods = listOf("MTN MoMo", "Telecel Cash", "AT Money", "Visa / Mastercard")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp))
                    }
                }
                Text("AI DOCTOR PASS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(
                    if (user.premiumActive) "Your 30-Day Pass is Active" else "30-Day Doctor Access Pass",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = BrandNavy
                )
                Text(
                    "Priority access to verified doctor profiles, consented care requests, and direct consultations.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )

                if (user.premiumActive) {
                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "Valid until ${user.premiumExpiresAt ?: "Next cycle"}",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Button(onClick = onBrowseDoctors, modifier = Modifier.fillMaxWidth()) {
                        Text("Browse Verified Doctors")
                    }
                    OutlinedButton(onClick = onViewReceipts, modifier = Modifier.fillMaxWidth()) {
                        Text("View Payment Receipts")
                    }
                } else {
                    Text("GHS 25.00", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("30 days · one-time activation", style = MaterialTheme.typography.bodySmall)

                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Select Payment Method", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        methods.forEach { method ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedMethod = method }
                            ) {
                                RadioButton(selected = selectedMethod == method, onClick = { selectedMethod = method })
                                Text(method, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { consentChecked = !consentChecked }
                    ) {
                        Checkbox(checked = consentChecked, onCheckedChange = { consentChecked = it })
                        Text(
                            "Confirm activating the 30-day pass (GHS 25.00) via $selectedMethod and saving a digital receipt.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Button(
                        onClick = { onActivatePass(selectedMethod) },
                        enabled = consentChecked && !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activate_pass_button")
                    ) {
                        Text(if (isSaving) "Activating..." else "Activate 30-Day Pass")
                    }

                    OutlinedButton(onClick = onBrowseDoctors, modifier = Modifier.fillMaxWidth()) {
                        Text("Browse Verified Doctors")
                    }
                }
            }
        }
    }
}
