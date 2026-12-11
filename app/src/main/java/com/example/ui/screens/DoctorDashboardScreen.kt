package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.data.model.*
import com.example.ui.theme.BrandNavy

@Composable
fun DoctorDashboardScreen(
    user: UserProfile,
    doctorProfileState: UiState<DoctorProfile?>,
    careRequestsState: UiState<List<CareRequest>>,
    appointmentsState: UiState<List<AppointmentRecord>>,
    sharedProfilesState: UiState<List<SharedHealthProfile>>,
    isSaving: Boolean,
    onUpdateDoctorProfile: (String, String, String, String, String, String) -> Unit,
    onReplyCareRequest: (CareRequest, String, Boolean) -> Unit,
    onOpenMessages: () -> Unit,
    onOpenAppointments: () -> Unit,
    onNavigate: (String) -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var replyTextMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    val doctorProfile = (doctorProfileState as? UiState.Success)?.data
    val requests = (careRequestsState as? UiState.Success)?.data.orEmpty()
    val appointments = (appointmentsState as? UiState.Success)?.data.orEmpty()
    val sharedProfiles = (sharedProfilesState as? UiState.Success)?.data.orEmpty()

    val openRequestsCount = requests.count { it.status == "pending" }
    val activeBookingsCount = appointments.count { it.status in listOf("pending", "approved") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text("DOCTOR WORKSPACE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text("Dr. ${user.name.removePrefix("Dr. ").removePrefix("Dr.")}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = BrandNavy)
            Text(
                "${doctorProfile?.specialty ?: user.specialty ?: "Medical Practitioner"} · ${doctorProfile?.contactNumber ?: user.contactNumber ?: ""}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Verification status banner
        val verStatus = doctorProfile?.verificationStatus ?: "pending"
        Card(
            colors = CardDefaults.cardColors(
                containerColor = when (verStatus) {
                    "verified" -> MaterialTheme.colorScheme.primaryContainer
                    "rejected" -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.secondaryContainer
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    when (verStatus) {
                        "verified" -> Icons.Default.Verified
                        "rejected" -> Icons.Default.ErrorOutline
                        else -> Icons.Default.HourglassTop
                    },
                    contentDescription = null,
                    tint = if (verStatus == "rejected") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        when (verStatus) {
                            "verified" -> "Verified Practitioner"
                            "rejected" -> "Verification Rejected"
                            else -> "Pending Admin Verification"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        when (verStatus) {
                            "verified" -> "Your profile is visible to patients in the Verified Doctors directory."
                            "rejected" -> "Update your credentials below and contact administrator review."
                            else -> "Once verified by admin, patients can book appointments and message you directly."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricSummaryCard("Open Requests", "$openRequestsCount", Modifier.weight(1f))
            MetricSummaryCard("Bookings", "$activeBookingsCount", Modifier.weight(1f))
            MetricSummaryCard("Shared Records", "${sharedProfiles.size}", Modifier.weight(1f))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onOpenMessages,
                modifier = Modifier.weight(1f).testTag("doctor_open_messages_button")
            ) {
                Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Messages")
            }
            OutlinedButton(
                onClick = onOpenAppointments,
                modifier = Modifier.weight(1f).testTag("doctor_open_appointments_button")
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Visits")
            }
            OutlinedButton(
                onClick = { onNavigate("assistant") },
                modifier = Modifier.weight(1f)
            ) {
                Text("AI Guide")
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(selected = activeTab == 0, onClick = { activeTab = 0 }, shape = SegmentedButtonDefaults.itemShape(0, 3)) {
                Text("Requests")
            }
            SegmentedButton(selected = activeTab == 1, onClick = { activeTab = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 3)) {
                Text("Shared Health")
            }
            SegmentedButton(selected = activeTab == 2, onClick = { activeTab = 2 }, shape = SegmentedButtonDefaults.itemShape(2, 3)) {
                Text("My Profile")
            }
        }

        when (activeTab) {
            0 -> {
                if (requests.isEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No patient care requests yet", fontWeight = FontWeight.Bold)
                            Text("Patient messages requesting care or consultations will appear here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        items(requests, key = { it.id }) { req ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(req.patientName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)
                                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(6.dp)) {
                                            Text(req.status.uppercase(), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Text(req.patientEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                    Text(req.message, style = MaterialTheme.typography.bodyMedium)
                                    if (req.shareHealthProfile) {
                                        Text("Patient consented to share medical summary (see Shared Health tab).", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }

                                    if (!req.doctorReply.isNullOrBlank()) {
                                        Text("Your reply: ${req.doctorReply}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    } else {
                                        val draft = replyTextMap[req.id] ?: ""
                                        OutlinedTextField(
                                            value = draft,
                                            onValueChange = { replyTextMap = replyTextMap + (req.id to it) },
                                            label = { Text("Reply to ${req.patientName}") },
                                            modifier = Modifier.fillMaxWidth(),
                                            maxLines = 3
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    if (draft.isBlank()) return@Button
                                                    onReplyCareRequest(req, draft.trim(), true)
                                                    replyTextMap = replyTextMap - req.id
                                                },
                                                enabled = draft.isNotBlank(),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Accept & Open Chat")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val declineNote = draft.trim().ifBlank { "Unable to take new consultations right now." }
                                                    onReplyCareRequest(req, declineNote, false)
                                                    replyTextMap = replyTextMap - req.id
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Decline")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                if (sharedProfiles.isEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No consented patient records shared yet", fontWeight = FontWeight.Bold)
                            Text("When a patient opts to share their health summary during a care request, it appears here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        items(sharedProfiles, key = { it.id }) { profile ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(profile.patientName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)
                                    Text(
                                        "Allergies: ${if (profile.allergies.isEmpty()) "None reported" else profile.allergies.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        "Conditions: ${if (profile.existingConditions.isEmpty()) "None reported" else profile.existingConditions.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text("Recent Vitals: ${profile.vitalsSummary}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    Text("Medications: ${profile.medicationsSummary}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                var fullName by remember(doctorProfile, user) { mutableStateOf(doctorProfile?.fullName ?: user.name) }
                var specialty by remember(doctorProfile, user) { mutableStateOf(doctorProfile?.specialty ?: user.specialty ?: "") }
                var qualifications by remember(doctorProfile, user) { mutableStateOf(doctorProfile?.qualifications ?: user.qualifications ?: "") }
                var contactNumber by remember(doctorProfile, user) { mutableStateOf(doctorProfile?.contactNumber ?: user.contactNumber ?: "") }
                var availability by remember(doctorProfile) { mutableStateOf(doctorProfile?.availability ?: "Mon–Fri · 9:00 AM – 5:00 PM") }
                var bio by remember(doctorProfile, user) { mutableStateOf(doctorProfile?.bio ?: user.bio ?: "") }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = specialty, onValueChange = { specialty = it }, label = { Text("Specialty") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = qualifications, onValueChange = { qualifications = it }, label = { Text("Qualifications") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = contactNumber, onValueChange = { contactNumber = it }, label = { Text("Clinic / Phone Number") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = availability, onValueChange = { availability = it }, label = { Text("Availability Hours") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Professional Bio") }, modifier = Modifier.fillMaxWidth(), maxLines = 4)
                    Button(
                        onClick = { onUpdateDoctorProfile(fullName, specialty, qualifications, contactNumber, bio, availability) },
                        enabled = !isSaving,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isSaving) "Saving..." else "Save Practitioner Profile")
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricSummaryCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}
