package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DoctorProfile
import com.example.data.model.UiState
import com.example.ui.theme.BrandNavy

@Composable
fun AdminDashboardScreen(
    doctorsState: UiState<List<DoctorProfile>>,
    onVerifyDoctor: (String, Boolean) -> Unit,
    onSeedOfficialDoctors: () -> Unit
) {
    var statusFilter by remember { mutableStateOf("All") }
    val doctors = (doctorsState as? UiState.Success)?.data.orEmpty()
    val pendingCount = doctors.count { it.verificationStatus == "pending" }
    val verifiedCount = doctors.count { it.verificationStatus == "verified" }

    val filtered = remember(doctors, statusFilter) {
        if (statusFilter == "All") doctors
        else doctors.filter { it.verificationStatus.equals(statusFilter, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text("SUPER ADMIN PORTAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text("Doctor Verification", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = BrandNavy)
            Text(
                "Review practitioner credentials, approve or reject listings, and manage verified sample clinicians.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("VERIFIED DOCTORS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    Text("$verifiedCount", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
            Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("PENDING REVIEW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    Text("$pendingCount", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        OutlinedButton(
            onClick = onSeedOfficialDoctors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_seed_doctors_button")
        ) {
            Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Seed Sample Verified Ghana Doctors")
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "pending", "verified", "rejected").forEach { status ->
                FilterChip(
                    selected = statusFilter == status,
                    onClick = { statusFilter = status },
                    label = { Text(status.replaceFirstChar { it.uppercase() }) }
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
                if (filtered.isEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("No doctors in this filter", fontWeight = FontWeight.Bold)
                            Text("Tap Seed Sample Verified Ghana Doctors above or switch filters.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        items(filtered, key = { it.doctorId }) { doc ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(doc.fullName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)
                                        Surface(
                                            color = when (doc.verificationStatus) {
                                                "verified" -> MaterialTheme.colorScheme.primaryContainer
                                                "rejected" -> MaterialTheme.colorScheme.errorContainer
                                                else -> MaterialTheme.colorScheme.secondaryContainer
                                            },
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                doc.verificationStatus.uppercase(),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    Text("${doc.specialty} · ${doc.qualifications}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    if (!doc.regNumber.isNullOrBlank()) {
                                        Text("Reg #: ${doc.regNumber}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text("Contact: ${doc.contactNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                                        if (doc.verificationStatus != "verified") {
                                            Button(
                                                onClick = { onVerifyDoctor(doc.doctorId, true) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Approve")
                                            }
                                        }
                                        if (doc.verificationStatus != "rejected") {
                                            OutlinedButton(
                                                onClick = { onVerifyDoctor(doc.doctorId, false) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Reject")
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
}
