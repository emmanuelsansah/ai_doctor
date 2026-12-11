package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import com.example.data.model.CareRequest
import com.example.data.model.DoctorProfile
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.theme.BrandNavy

@Composable
fun DoctorsScreen(
    user: UserProfile,
    doctorsState: UiState<List<DoctorProfile>>,
    careRequestsState: UiState<List<CareRequest>>,
    onSendCareRequest: (DoctorProfile, String, Boolean) -> Unit,
    onBookAppointment: (DoctorProfile) -> Unit,
    onOpenChat: (DoctorProfile) -> Unit,
    onOpenPremium: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedSpecialty by remember { mutableStateOf("All") }
    var selectedDoctorForRequest by remember { mutableStateOf<DoctorProfile?>(null) }
    var requestMessage by remember { mutableStateOf("") }
    var consentGiven by remember { mutableStateOf(false) }
    var shareHealthProfile by remember { mutableStateOf(true) }

    val doctors = (doctorsState as? UiState.Success)?.data.orEmpty()
    val requests = (careRequestsState as? UiState.Success)?.data.orEmpty()
    val specialties = remember(doctors) {
        listOf("All") + doctors.map { it.specialty }.filter { it.isNotBlank() }.distinct()
    }

    val filteredDoctors = remember(doctors, searchQuery, selectedSpecialty) {
        doctors.filter { doc ->
            val matchesSpec = selectedSpecialty == "All" || doc.specialty.equals(selectedSpecialty, ignoreCase = true)
            val matchesQuery = searchQuery.isBlank() ||
                doc.fullName.contains(searchQuery, ignoreCase = true) ||
                doc.specialty.contains(searchQuery, ignoreCase = true) ||
                doc.qualifications.contains(searchQuery, ignoreCase = true)
            matchesSpec && matchesQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text("YOUR CHOICE, YOUR CONSENT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text("Verified Doctors", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = BrandNavy)
            Text(
                "Only verified medical practitioners appear here. Choose when to connect, share your summary, or book a visit.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!user.premiumActive) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("30-Day Doctor Access Pass", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Unlock priority access & receipts for GHS 25.", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = onOpenPremium) {
                        Text("Upgrade")
                    }
                }
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2)
            ) {
                Text("Directory (${doctors.size})")
            }
            SegmentedButton(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2)
            ) {
                Text("My Requests (${requests.size})")
            }
        }

        if (selectedDoctorForRequest != null) {
            val targetDoc = selectedDoctorForRequest!!
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Send Care Request to ${targetDoc.fullName}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(
                        value = requestMessage,
                        onValueChange = { requestMessage = it },
                        label = { Text("Describe your symptoms or question") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("care_request_message_input"),
                        maxLines = 4
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { shareHealthProfile = !shareHealthProfile }
                    ) {
                        Checkbox(checked = shareHealthProfile, onCheckedChange = { shareHealthProfile = it })
                        Text(
                            "Also share my allergies, conditions, recent vitals & active medications summary.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { consentGiven = !consentGiven }
                    ) {
                        Checkbox(checked = consentGiven, onCheckedChange = { consentGiven = it })
                        Text(
                            "I consent to share my name, email, and this request with ${targetDoc.fullName}.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (requestMessage.isBlank() || !consentGiven) return@Button
                                onSendCareRequest(targetDoc, requestMessage.trim(), shareHealthProfile)
                                requestMessage = ""
                                consentGiven = false
                                selectedDoctorForRequest = null
                                activeTab = 1
                            },
                            enabled = requestMessage.isNotBlank() && consentGiven,
                            modifier = Modifier.testTag("send_care_request_button")
                        ) {
                            Text("Send Request")
                        }
                        OutlinedButton(onClick = { selectedDoctorForRequest = null }) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        if (activeTab == 0) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by doctor name or specialty...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                specialties.forEach { spec ->
                    FilterChip(
                        selected = selectedSpecialty == spec,
                        onClick = { selectedSpecialty = spec },
                        label = { Text(spec) }
                    )
                }
            }

            when (doctorsState) {
                UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is UiState.Error -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(doctorsState.message, modifier = Modifier.padding(16.dp))
                }
                is UiState.Success -> {
                    if (filteredDoctors.isEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("No verified doctors match your filter", fontWeight = FontWeight.Bold)
                                Text(
                                    "Try clearing your search or ask an administrator to approve pending doctor profiles.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filteredDoctors, key = { it.doctorId }) { doc ->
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
                                                Text(doc.fullName, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = BrandNavy)
                                                Text(doc.specialty, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            }
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                                    Text("Verified", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                        Text(doc.qualifications, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                        if (!doc.availability.isNullOrBlank()) {
                                            Text("Hours: ${doc.availability}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text("Contact: ${doc.contactNumber}", style = MaterialTheme.typography.bodySmall)
                                        if (!doc.bio.isNullOrBlank()) {
                                            Text(doc.bio, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { selectedDoctorForRequest = doc },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Care Request")
                                            }
                                            OutlinedButton(
                                                onClick = { onBookAppointment(doc) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Book Visit")
                                            }
                                            IconButton(
                                                onClick = { onOpenChat(doc) }
                                            ) {
                                                Icon(Icons.Default.Chat, contentDescription = "Message ${doc.fullName}")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            when (careRequestsState) {
                UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is UiState.Error -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(careRequestsState.message, modifier = Modifier.padding(16.dp))
                }
                is UiState.Success -> {
                    if (requests.isEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("No care requests sent yet", fontWeight = FontWeight.Bold)
                                Text("Pick a verified doctor from the Directory tab to send a private care request.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(requests, key = { it.id }) { req ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("${req.doctorName} · ${req.specialty}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    req.status.uppercase(),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                        Text("Your message: ${req.message}", style = MaterialTheme.typography.bodySmall)
                                        if (req.shareHealthProfile) {
                                            Text("Health summary shared with doctor", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                        if (!req.doctorReply.isNullOrBlank()) {
                                            Text("Doctor reply: ${req.doctorReply}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                        } else {
                                            Text("Waiting for doctor reply...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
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
