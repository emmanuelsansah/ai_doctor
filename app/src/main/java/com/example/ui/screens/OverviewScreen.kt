package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.*
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandRed

@Composable
fun OverviewScreen(
    user: UserProfile,
    medications: List<MedicationRecord>,
    vitals: List<VitalRecord>,
    appointments: List<AppointmentRecord>,
    onNavigate: (String) -> Unit
) {
    val scrollState = rememberScrollState()
    val firstName = user.name.split(" ").firstOrNull()?.ifBlank { "there" } ?: "there"
    val takenCount = medications.count { it.takenToday }
    val upcomingCount = appointments.count { it.status == "pending" || it.status == "approved" }
    val latestVital = vitals.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Welcome Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Image(
                    painter = painterResource(id = R.drawable.img_health_hero),
                    contentDescription = "Health overview hero artwork",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
                    contentScale = ContentScale.Crop
                )
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("A CALMER PLACE TO START", style = MaterialTheme.typography.labelSmall, color = BrandRed)
                    Text("Hello, $firstName.", style = MaterialTheme.typography.headlineMedium, color = BrandNavy)
                    Text(
                        "Check symptoms with EK Ghana AI, track your daily vitals and medications, or book a verified doctor.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onNavigate("assistant") },
                            modifier = Modifier.testTag("overview_ask_ai_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Ask EK Ghana AI")
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(
                            onClick = { onNavigate("doctors") },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Find Doctor")
                        }
                    }
                }
            }
        }

        // Daily Snapshot Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SnapshotPill(
                label = "Medications",
                value = if (medications.isEmpty()) "0 added" else "$takenCount/${medications.size} taken",
                icon = Icons.Default.Medication,
                modifier = Modifier.weight(1f).testTag("snapshot_meds_card"),
                onClick = { onNavigate("medications") }
            )
            SnapshotPill(
                label = "Latest Vital",
                value = latestVital?.let { "${it.value} ${it.unit}" } ?: "Log now",
                icon = Icons.Default.Favorite,
                modifier = Modifier.weight(1f).testTag("snapshot_vitals_card"),
                onClick = { onNavigate("vitals") }
            )
            SnapshotPill(
                label = "Visits",
                value = "$upcomingCount active",
                icon = Icons.Default.Event,
                modifier = Modifier.weight(1f).testTag("snapshot_appointments_card"),
                onClick = { onNavigate("appointments") }
            )
        }

        // Clickable Emergency Banner -> EmergencyScreen
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("emergency_banner_card")
                .clickable { onNavigate("emergency") }
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.PhoneInTalk, contentDescription = "Emergency line", tint = MaterialTheme.colorScheme.error)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Need urgent help?", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                    Text(
                        "Tap for instant 112 / 193 emergency dialing and warning signs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.error,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        "ACT NOW",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.onError,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Text("Explore your health space", style = MaterialTheme.typography.titleLarge, color = BrandNavy)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FeatureCard(
                    title = "Report Explainer",
                    description = "Upload a lab photo, PDF, or text for AI explanation.",
                    icon = Icons.Default.DocumentScanner,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("reports") }
                )
                FeatureCard(
                    title = "Vitals Tracker",
                    description = "Log blood pressure, glucose, pulse & temperature.",
                    icon = Icons.Default.MonitorHeart,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("vitals") }
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FeatureCard(
                    title = "Medications",
                    description = "Track schedules and mark daily doses taken.",
                    icon = Icons.Default.MedicalServices,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("medications") }
                )
                FeatureCard(
                    title = "Appointments",
                    description = "Book and manage consultations with verified doctors.",
                    icon = Icons.Default.CalendarMonth,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("appointments") }
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FeatureCard(
                    title = "Verified Doctors",
                    description = "Send consent-based requests and share your summary.",
                    icon = Icons.Default.VerifiedUser,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("doctors") }
                )
                FeatureCard(
                    title = "Messages & Calls",
                    description = "Chat with doctors or call directly from your threads.",
                    icon = Icons.Default.Forum,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("messages") }
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FeatureCard(
                    title = "Health Library",
                    description = "Trusted resources from WHO, Ghana Health Service & FDA.",
                    icon = Icons.Default.MenuBook,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("learn") }
                )
                FeatureCard(
                    title = "Medicine Safety",
                    description = "Safe usage checks and pharmacy guidance.",
                    icon = Icons.Default.HealthAndSafety,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("medicines") }
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FeatureCard(
                    title = "Hospital Locator",
                    description = "Find hospitals, clinics & pharmacies with map directions.",
                    icon = Icons.Default.LocalHospital,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("locator") }
                )
                FeatureCard(
                    title = "Access Pass & Receipts",
                    description = if (user.premiumActive) "Active pass · View receipts" else "Unlock 30-day doctor access pass.",
                    icon = Icons.Default.Star,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(if (user.premiumActive) "payments" else "premium") }
                )
            }
        }
    }
}

@Composable
private fun SnapshotPill(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = BrandRed, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            Text(value, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = BrandNavy, maxLines = 1)
        }
    }
}

@Composable
fun FeatureCard(
    title: String,
    description: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = BrandNavy)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
