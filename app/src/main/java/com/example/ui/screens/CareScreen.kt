package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BrandNavy

@Composable
fun CareScreen(onNavigate: (String) -> Unit) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text("CARE HUB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text("Care & Clinical Services", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = BrandNavy)
            Text(
                "Connect with verified doctors, book consultations, locate nearby hospitals, or access emergency services.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureCard(
                title = "Verified Doctors",
                description = "Browse approved doctors and send care requests.",
                icon = Icons.Default.VerifiedUser,
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("doctors") }
            )
            FeatureCard(
                title = "Appointments",
                description = "Schedule and manage clinical consultations.",
                icon = Icons.Default.CalendarMonth,
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("appointments") }
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureCard(
                title = "Hospital Locator",
                description = "24-hour hospitals, clinics, and pharmacies.",
                icon = Icons.Default.LocalHospital,
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("locator") }
            )
            FeatureCard(
                title = "Care Messages",
                description = "Direct threads and calls with your doctors.",
                icon = Icons.Default.Forum,
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("messages") }
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureCard(
                title = "Health Library",
                description = "WHO, Ghana Health Service & FDA resources.",
                icon = Icons.Default.MenuBook,
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("learn") }
            )
            FeatureCard(
                title = "Emergency 112",
                description = "Instant ambulance & urgent care guidance.",
                icon = Icons.Default.PhoneInTalk,
                modifier = Modifier.weight(1f),
                onClick = { onNavigate("emergency") }
            )
        }

        Text("How Care Verification Works", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CareStepCard("01", "Verified clinicians", "Every listed doctor undergoes credential verification before appearing.", Modifier.weight(1f))
            CareStepCard("02", "Consent first", "You decide if a doctor sees your vitals, meds, allergies, and history.", Modifier.weight(1f))
        }
    }
}

@Composable
fun CareStepCard(step: String, title: String, description: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(step, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}
