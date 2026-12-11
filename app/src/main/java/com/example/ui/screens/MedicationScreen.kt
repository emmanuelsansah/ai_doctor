package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MedicationRecord
import com.example.ui.theme.BrandNavy

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicationScreen(
    medications: List<MedicationRecord>,
    onAddMedication: (name: String, dosage: String, time: String, frequency: String, notes: String?) -> Unit,
    onToggleTaken: (medId: String, takenToday: Boolean) -> Unit,
    onDeleteMedication: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var medName by remember { mutableStateOf("") }
    var medDosage by remember { mutableStateOf("") }
    var medTime by remember { mutableStateOf("08:00 AM") }
    var medFreq by remember { mutableStateOf("Once daily") }
    var medNotes by remember { mutableStateOf("") }

    val takenCount = medications.count { it.takenToday }
    val progress = if (medications.isEmpty()) 0f else takenCount.toFloat() / medications.size.toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("MEDICATION MANAGEMENT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text("Medication Schedule", style = MaterialTheme.typography.headlineMedium, color = BrandNavy)
            }
            Button(
                onClick = { showAddDialog = !showAddDialog },
                modifier = Modifier.testTag("add_medication_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (showAddDialog) "Close" else "Add")
            }
        }

        // Daily Adherence Progress Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Today's Adherence", fontWeight = FontWeight.SemiBold, color = BrandNavy)
                    Text("$takenCount of ${medications.size} taken", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                )
            }
        }

        if (showAddDialog) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Add New Medication", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)
                    OutlinedTextField(
                        value = medName,
                        onValueChange = { medName = it },
                        label = { Text("Medication Name") },
                        modifier = Modifier.fillMaxWidth().testTag("med_name_input"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = medDosage,
                        onValueChange = { medDosage = it },
                        label = { Text("Dosage (e.g. 500mg)") },
                        modifier = Modifier.fillMaxWidth().testTag("med_dosage_input"),
                        singleLine = true
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("08:00 AM", "12:00 PM", "06:00 PM", "09:00 PM").forEach { t ->
                            FilterChip(selected = medTime == t, onClick = { medTime = t }, label = { Text(t) })
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Once daily", "Twice daily", "Three times daily", "As needed").forEach { f ->
                            FilterChip(selected = medFreq == f, onClick = { medFreq = f }, label = { Text(f) })
                        }
                    }
                    OutlinedTextField(
                        value = medNotes,
                        onValueChange = { medNotes = it },
                        label = { Text("Instructions (e.g. Take after meal)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Button(
                        onClick = {
                            if (medName.isNotBlank() && medDosage.isNotBlank()) {
                                onAddMedication(medName, medDosage, medTime, medFreq, medNotes)
                                medName = ""
                                medDosage = ""
                                medNotes = ""
                                showAddDialog = false
                            }
                        },
                        enabled = medName.isNotBlank() && medDosage.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("save_medication_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Save Medication", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (medications.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(28.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.MedicalServices, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("No medications scheduled", fontWeight = FontWeight.Bold, color = BrandNavy)
                    Text("Tap \"Add\" above to keep track of prescriptions, doses, and daily adherence.", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(medications, key = { it.id }) { med ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onToggleTaken(med.id, !med.takenToday) },
                                    modifier = Modifier.testTag("toggle_med_${med.id}")
                                ) {
                                    Icon(
                                        imageVector = if (med.takenToday) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = if (med.takenToday) "Mark as pending" else "Mark as taken",
                                        tint = if (med.takenToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    )
                                }
                                Column {
                                    Text(med.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)
                                    Text("${med.dosage} · ${med.frequency} at ${med.scheduleTime}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                    if (!med.notes.isNullOrBlank()) {
                                        Text(med.notes, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = if (med.takenToday) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (med.takenToday) "Taken" else "Due",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                IconButton(onClick = { onDeleteMedication(med.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete medication", tint = MaterialTheme.colorScheme.outline)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
