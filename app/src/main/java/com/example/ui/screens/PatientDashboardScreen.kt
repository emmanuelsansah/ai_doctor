package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MedicationRecord
import com.example.data.model.UserProfile
import com.example.data.model.VitalRecord
import com.example.ui.theme.BrandNavy

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PatientDashboardScreen(
    user: UserProfile,
    meds: List<MedicationRecord>,
    vitals: List<VitalRecord>,
    onUpdateMedicalInfo: (name: String, allergies: List<String>, conditions: List<String>) -> Unit,
    onNavigate: (String) -> Unit
) {
    val scrollState = rememberScrollState()
    var isEditing by remember { mutableStateOf(false) }
    var editName by remember(user.name) { mutableStateOf(user.name) }
    var allergiesInput by remember(user.allergies) { mutableStateOf(user.allergies.joinToString(", ")) }
    var conditionsInput by remember(user.existingConditions) { mutableStateOf(user.existingConditions.joinToString(", ")) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Patient Header Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(user.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = BrandNavy)
                    Text("${user.email} · ${user.countryCode ?: "GH"}", style = MaterialTheme.typography.bodySmall)
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = if (user.premiumActive) "Active Pass (${user.premiumExpiresAt ?: "30 days"})" else "Standard Account",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        // Quick Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onNavigate("medications") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.MedicalServices, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Medications")
            }
            OutlinedButton(
                onClick = { onNavigate("reports") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reports")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onNavigate("appointments") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Appointments")
            }
            OutlinedButton(
                onClick = { onNavigate(if (user.premiumActive) "payments" else "premium") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (user.premiumActive) "Receipts" else "Access Pass")
            }
        }

        // Editable Medical History Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Medical Profile & History", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)
                    TextButton(
                        onClick = { isEditing = !isEditing },
                        modifier = Modifier.testTag("edit_medical_profile_button")
                    ) {
                        Icon(if (isEditing) Icons.Default.Close else Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isEditing) "Cancel" else "Edit")
                    }
                }
                HorizontalDivider()

                if (isEditing) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Full Name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = allergiesInput,
                        onValueChange = { allergiesInput = it },
                        label = { Text("Allergies (comma-separated)") },
                        placeholder = { Text("e.g. Penicillin, Peanuts") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = conditionsInput,
                        onValueChange = { conditionsInput = it },
                        label = { Text("Existing Conditions (comma-separated)") },
                        placeholder = { Text("e.g. Hypertension, Asthma") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val parsedAllergies = allergiesInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            val parsedConditions = conditionsInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            onUpdateMedicalInfo(editName, parsedAllergies, parsedConditions)
                            isEditing = false
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_medical_profile_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Save Profile Changes", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text("Known Allergies", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    if (user.allergies.isEmpty()) {
                        Text("None recorded — tap Edit to add", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            user.allergies.forEach { allergy ->
                                AssistChip(onClick = {}, label = { Text(allergy) })
                            }
                        }
                    }

                    Text("Existing Health Conditions", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    if (user.existingConditions.isEmpty()) {
                        Text("None recorded — tap Edit to add", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            user.existingConditions.forEach { cond ->
                                AssistChip(onClick = {}, label = { Text(cond) })
                            }
                        }
                    }
                }
            }
        }

        // Vitals Summary
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Recent Vitals", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = BrandNavy)
            TextButton(
                onClick = { onNavigate("vitals") },
                modifier = Modifier.testTag("vitals_view_all_button")
            ) {
                Text("View All & Log")
            }
        }

        if (vitals.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("No vitals logged yet.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onNavigate("vitals") }) { Text("Log Vital") }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                vitals.take(2).forEach { vital ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(vital.type, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text("${vital.value} ${vital.unit}", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = BrandNavy)
                            Text("${vital.status} · ${vital.recordedAtLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }

        // Medications Summary
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Active Medications", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = BrandNavy)
            TextButton(onClick = { onNavigate("medications") }) { Text("Manage") }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (meds.isEmpty()) {
                    Text("No active medications recorded. Tap Manage to add yours.", style = MaterialTheme.typography.bodySmall)
                } else {
                    meds.forEachIndexed { idx, med ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(med.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("${med.dosage} · ${med.frequency} (${med.scheduleTime})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                            }
                            Surface(
                                color = if (med.takenToday) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (med.takenToday) "Taken Today" else "Due Today",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        if (idx < meds.lastIndex) HorizontalDivider()
                    }
                }
            }
        }
    }
}
