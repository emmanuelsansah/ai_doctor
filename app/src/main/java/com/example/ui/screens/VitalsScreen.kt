package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.VitalRecord
import com.example.ui.theme.BrandNavy

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VitalsScreen(
    vitals: List<VitalRecord>,
    onAddVital: (type: String, value: String, unit: String, status: String, notes: String?) -> Unit,
    onDeleteVital: (String) -> Unit
) {
    val vitalTypes = listOf(
        "Blood Pressure" to "mmHg",
        "Blood Glucose" to "mmol/L",
        "Body Temperature" to "°C",
        "Heart Rate" to "bpm",
        "SpO2" to "%",
        "Weight" to "kg"
    )
    var showForm by remember { mutableStateOf(false) }
    var selectedType by remember { mutableStateOf(vitalTypes.first().first) }
    var unit by remember { mutableStateOf(vitalTypes.first().second) }
    var valueInput by remember { mutableStateOf("") }
    var statusInput by remember { mutableStateOf("Normal") }
    var notesInput by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf("All") }

    val displayed = if (filterType == "All") vitals else vitals.filter { it.type == filterType }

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
                Text("HEALTH TRACKER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text("Vitals & Readings", style = MaterialTheme.typography.headlineMedium, color = BrandNavy)
            }
            Button(
                onClick = { showForm = !showForm },
                modifier = Modifier.testTag("toggle_add_vital_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (showForm) "Close" else "Log Vital")
            }
        }

        if (showForm) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Log New Vital Reading", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        vitalTypes.forEach { (typeName, defaultUnit) ->
                            FilterChip(
                                selected = selectedType == typeName,
                                onClick = {
                                    selectedType = typeName
                                    unit = defaultUnit
                                },
                                label = { Text(typeName) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = valueInput,
                            onValueChange = { valueInput = it },
                            label = { Text("Reading (e.g. 120/80)") },
                            modifier = Modifier.weight(2f).testTag("vital_value_input"),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it },
                            label = { Text("Unit") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    Text("Status", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Normal", "Watch", "High").forEach { st ->
                            FilterChip(
                                selected = statusInput == st,
                                onClick = { statusInput = st },
                                label = { Text(st) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        label = { Text("Notes (optional, e.g. Morning fasting)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            if (valueInput.isNotBlank()) {
                                onAddVital(selectedType, valueInput, unit, statusInput, notesInput)
                                valueInput = ""
                                notesInput = ""
                                showForm = false
                            }
                        },
                        enabled = valueInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("save_vital_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Save Vital Reading", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Filter row
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (listOf("All") + vitalTypes.map { it.first }).forEach { item ->
                FilterChip(
                    selected = filterType == item,
                    onClick = { filterType = item },
                    label = { Text(item, fontSize = 12.sp) }
                )
            }
        }

        if (displayed.isEmpty()) {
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
                    Icon(Icons.Default.MonitorHeart, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("No vital readings yet", fontWeight = FontWeight.Bold, color = BrandNavy)
                    Text("Tap \"Log Vital\" above to record blood pressure, blood sugar, pulse, or temperature.", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(displayed, key = { it.id }) { vital ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(vital.type, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text("${vital.value} ${vital.unit}", fontWeight = FontWeight.Bold, fontSize = 19.sp, color = BrandNavy)
                                Text(vital.recordedAtLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                if (!vital.notes.isNullOrBlank()) {
                                    Text(vital.notes, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    color = when (vital.status) {
                                        "High" -> MaterialTheme.colorScheme.errorContainer
                                        "Watch" -> MaterialTheme.colorScheme.secondaryContainer
                                        else -> MaterialTheme.colorScheme.primaryContainer
                                    },
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = vital.status,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                IconButton(onClick = { onDeleteVital(vital.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete vital", tint = MaterialTheme.colorScheme.outline)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
