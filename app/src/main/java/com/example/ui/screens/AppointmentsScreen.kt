package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.data.model.AppointmentRecord
import com.example.data.model.DoctorProfile
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.theme.BrandNavy
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun AppointmentsScreen(
    user: UserProfile,
    verifiedDoctors: List<DoctorProfile>,
    appointmentsState: UiState<List<AppointmentRecord>>,
    preselectedDoctor: DoctorProfile?,
    onClearPreselectedDoctor: () -> Unit,
    onBookAppointment: (DoctorProfile, String, String, String, String) -> Unit,
    onUpdateStatus: (String, String, String?) -> Unit,
    onFindDoctor: () -> Unit
) {
    val isDoctor = user.role == "doctor"
    var showBookingForm by remember(preselectedDoctor) { mutableStateOf(preselectedDoctor != null) }
    var chosenDoctor by remember(preselectedDoctor, verifiedDoctors) {
        mutableStateOf(preselectedDoctor ?: verifiedDoctors.firstOrNull())
    }

    val dateOptions = remember {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        listOf(1, 2, 3, 5).map { offset ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
            val label = when (offset) {
                1 -> "Tomorrow"
                2 -> "+2 Days"
                3 -> "+3 Days"
                else -> "+5 Days"
            }
            label to fmt.format(cal.time)
        }
    }

    var dateText by remember { mutableStateOf(dateOptions.first().second) }
    var selectedTime by remember { mutableStateOf("10:00 AM") }
    var consultationType by remember { mutableStateOf("In-Person") }
    var reason by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("All") }
    var doctorNotesMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    val appointments = (appointmentsState as? UiState.Success)?.data.orEmpty()
    val filtered = remember(appointments, statusFilter) {
        if (statusFilter == "All") appointments
        else appointments.filter { it.status.equals(statusFilter, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("CONSULTATIONS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(
                    if (isDoctor) "Patient Appointments" else "Doctor Appointments",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = BrandNavy
                )
            }
            if (!isDoctor) {
                FilledTonalButton(
                    onClick = { showBookingForm = !showBookingForm },
                    modifier = Modifier.testTag("toggle_booking_form_button")
                ) {
                    Icon(if (showBookingForm) Icons.Default.Close else Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (showBookingForm) "Close" else "Book")
                }
            }
        }

        if (!isDoctor && showBookingForm) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Request a Consultation", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    if (verifiedDoctors.isEmpty()) {
                        Text(
                            "No verified doctors are available yet. Ask an administrator to approve doctor accounts.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text("Select Doctor", style = MaterialTheme.typography.labelSmall)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            verifiedDoctors.forEach { doc ->
                                FilterChip(
                                    selected = chosenDoctor?.doctorId == doc.doctorId,
                                    onClick = { chosenDoctor = doc },
                                    label = { Text("${doc.fullName} (${doc.specialty})") }
                                )
                            }
                        }

                        Text("Date", style = MaterialTheme.typography.labelSmall)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            dateOptions.forEach { (label, iso) ->
                                FilterChip(
                                    selected = dateText == iso,
                                    onClick = { dateText = iso },
                                    label = { Text("$label ($iso)") }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = dateText,
                            onValueChange = { dateText = it },
                            label = { Text("Appointment Date (YYYY-MM-DD)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Text("Preferred Time", style = MaterialTheme.typography.labelSmall)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("09:00 AM", "10:00 AM", "01:30 PM", "04:00 PM").forEach { slot ->
                                FilterChip(
                                    selected = selectedTime == slot,
                                    onClick = { selectedTime = slot },
                                    label = { Text(slot) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("In-Person", "Video / Phone").forEach { mode ->
                                FilterChip(
                                    selected = consultationType == mode,
                                    onClick = { consultationType = mode },
                                    label = { Text(mode) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text("Reason for visit") },
                            placeholder = { Text("e.g., Blood pressure follow-up, lab review") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("appointment_reason_input"),
                            maxLines = 2
                        )

                        Button(
                            onClick = {
                                val doc = chosenDoctor ?: return@Button
                                if (dateText.isBlank() || reason.isBlank()) return@Button
                                onBookAppointment(doc, dateText.trim(), selectedTime, reason.trim(), consultationType)
                                reason = ""
                                showBookingForm = false
                                onClearPreselectedDoctor()
                            },
                            enabled = chosenDoctor != null && dateText.isNotBlank() && reason.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_book_appointment_button")
                        ) {
                            Text("Confirm Appointment Request")
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "pending", "approved", "completed", "cancelled").forEach { status ->
                FilterChip(
                    selected = statusFilter == status,
                    onClick = { statusFilter = status },
                    label = { Text(status.replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        when (appointmentsState) {
            UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is UiState.Error -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(appointmentsState.message, modifier = Modifier.padding(16.dp))
            }
            is UiState.Success -> {
                if (filtered.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No appointments found", fontWeight = FontWeight.Bold)
                            Text(
                                if (isDoctor) "Patient consultation requests will appear here."
                                else "Tap Book above or browse Verified Doctors to schedule a consultation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                            if (!isDoctor) {
                                OutlinedButton(onClick = onFindDoctor) {
                                    Text("Browse Verified Doctors")
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(filtered, key = { it.id }) { appt ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                if (isDoctor) appt.patientName else appt.doctorName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = BrandNavy
                                            )
                                            Text(
                                                "${appt.specialty} · ${appt.consultationType}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Surface(
                                            color = when (appt.status) {
                                                "approved", "completed" -> MaterialTheme.colorScheme.primaryContainer
                                                "rejected", "cancelled" -> MaterialTheme.colorScheme.errorContainer
                                                else -> MaterialTheme.colorScheme.secondaryContainer
                                            },
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                appt.status.uppercase(),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Text("${appt.date} at ${appt.time}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    Text("Reason: ${appt.reason}", style = MaterialTheme.typography.bodySmall)

                                    if (!appt.doctorNotes.isNullOrBlank()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                "Doctor notes: ${appt.doctorNotes}",
                                                modifier = Modifier.padding(10.dp),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }

                                    if (isDoctor && appt.status in listOf("pending", "approved")) {
                                        val noteDraft = doctorNotesMap[appt.id] ?: ""
                                        OutlinedTextField(
                                            value = noteDraft,
                                            onValueChange = { doctorNotesMap = doctorNotesMap + (appt.id to it) },
                                            label = { Text("Optional visit note or instructions") },
                                            modifier = Modifier.fillMaxWidth(),
                                            maxLines = 2
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (appt.status == "pending") {
                                                Button(
                                                    onClick = { onUpdateStatus(appt.id, "approved", noteDraft.ifBlank { null }) },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("Approve")
                                                }
                                                OutlinedButton(
                                                    onClick = { onUpdateStatus(appt.id, "rejected", noteDraft.ifBlank { null }) },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("Decline")
                                                }
                                            } else {
                                                Button(
                                                    onClick = { onUpdateStatus(appt.id, "completed", noteDraft.ifBlank { null }) },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("Mark Completed")
                                                }
                                            }
                                        }
                                    } else if (!isDoctor && appt.status in listOf("pending", "approved")) {
                                        OutlinedButton(
                                            onClick = { onUpdateStatus(appt.id, "cancelled", null) }
                                        ) {
                                            Text("Cancel Appointment")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
