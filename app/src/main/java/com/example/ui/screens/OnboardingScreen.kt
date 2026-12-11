package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandRed

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    defaultName: String,
    defaultEmail: String,
    isSaving: Boolean,
    onComplete: (
        name: String,
        role: String,
        specialty: String?,
        qualifications: String?,
        regNumber: String?,
        contactNumber: String?,
        bio: String?,
        availability: String?,
        allergies: List<String>,
        conditions: List<String>
    ) -> Unit,
    onSignOut: () -> Unit
) {
    var selectedRole by remember { mutableStateOf("patient") }
    var fullName by remember { mutableStateOf(defaultName) }

    // Patient fields
    val commonAllergies = listOf("Penicillin", "Sulfa Drugs", "Peanuts", "Latex", "Shellfish")
    val commonConditions = listOf("Hypertension", "Diabetes", "Asthma", "Sickle Cell Trait")
    var selectedAllergies by remember { mutableStateOf(setOf<String>()) }
    var selectedConditions by remember { mutableStateOf(setOf<String>()) }
    var customAllergy by remember { mutableStateOf("") }

    // Doctor fields
    val specialties = listOf("General Practitioner", "Pediatrician", "Cardiologist", "OB/GYN", "Dermatologist", "Pharmacist")
    var specialty by remember { mutableStateOf("General Practitioner") }
    var qualifications by remember { mutableStateOf("MBChB") }
    var regNumber by remember { mutableStateOf("") }
    var contactNumber by remember { mutableStateOf("+233 ") }
    var availability by remember { mutableStateOf("Mon–Fri · 9:00 AM – 5:00 PM") }
    var bio by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(scrollState)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("WELCOME TO AI DOCTOR", style = MaterialTheme.typography.labelSmall, color = BrandRed)
                Text("Set Up Your Account", style = MaterialTheme.typography.headlineMedium, color = BrandNavy)
                Text(defaultEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
            IconButton(onClick = onSignOut) {
                Icon(Icons.Default.ExitToApp, contentDescription = "Sign out")
            }
        }

        Text("Choose how you will use the app:", fontWeight = FontWeight.SemiBold)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RoleChoiceCard(
                title = "Patient",
                subtitle = "Track health & connect with doctors",
                icon = Icons.Default.Person,
                selected = selectedRole == "patient",
                modifier = Modifier.weight(1f).testTag("role_patient_card"),
                onClick = { selectedRole = "patient"; validationError = null }
            )
            RoleChoiceCard(
                title = "Doctor",
                subtitle = "Respond to patients & appointments",
                icon = Icons.Default.LocalHospital,
                selected = selectedRole == "doctor",
                modifier = Modifier.weight(1f).testTag("role_doctor_card"),
                onClick = { selectedRole = "doctor"; validationError = null }
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text(if (selectedRole == "doctor") "Full Name (e.g. Dr. Ama Boateng)" else "Full Name") },
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_name_input"),
                    singleLine = true
                )

                if (selectedRole == "patient") {
                    Text("Known Allergies (optional)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        commonAllergies.forEach { allergy ->
                            FilterChip(
                                selected = allergy in selectedAllergies,
                                onClick = {
                                    selectedAllergies = if (allergy in selectedAllergies) selectedAllergies - allergy else selectedAllergies + allergy
                                },
                                label = { Text(allergy) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customAllergy,
                        onValueChange = { customAllergy = it },
                        label = { Text("Other allergy (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Text("Existing Conditions (optional)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        commonConditions.forEach { cond ->
                            FilterChip(
                                selected = cond in selectedConditions,
                                onClick = {
                                    selectedConditions = if (cond in selectedConditions) selectedConditions - cond else selectedConditions + cond
                                },
                                label = { Text(cond) }
                            )
                        }
                    }
                } else {
                    Text("Medical Specialty", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        specialties.forEach { spec ->
                            FilterChip(
                                selected = specialty == spec,
                                onClick = { specialty = spec },
                                label = { Text(spec) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = specialty,
                        onValueChange = { specialty = it },
                        label = { Text("Specialty") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = qualifications,
                        onValueChange = { qualifications = it },
                        label = { Text("Qualifications (e.g. MBChB, FWACP)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = regNumber,
                        onValueChange = { regNumber = it },
                        label = { Text("Medical Council Registration No.") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = contactNumber,
                        onValueChange = { contactNumber = it },
                        label = { Text("Professional Contact Number") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = availability,
                        onValueChange = { availability = it },
                        label = { Text("Clinic / Telehealth Hours") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        label = { Text("Short Bio") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "New doctor profiles start as Pending until verified by an administrator. You can still manage your profile and test your workspace right away.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (validationError != null) {
                    Text(validationError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Button(
                    onClick = {
                        if (fullName.trim().length < 2) {
                            validationError = "Please enter your full name."
                            return@Button
                        }
                        if (selectedRole == "doctor" && (qualifications.trim().length < 2 || contactNumber.trim().length < 4)) {
                            validationError = "Please enter valid qualifications and contact number."
                            return@Button
                        }
                        validationError = null
                        val finalAllergies = (selectedAllergies + customAllergy.trim()).filter { it.isNotBlank() }
                        onComplete(
                            fullName.trim(),
                            selectedRole,
                            if (selectedRole == "doctor") specialty else null,
                            if (selectedRole == "doctor") qualifications else null,
                            if (selectedRole == "doctor") regNumber else null,
                            if (selectedRole == "doctor") contactNumber else null,
                            if (selectedRole == "doctor") bio else null,
                            if (selectedRole == "doctor") availability else null,
                            finalAllergies,
                            selectedConditions.toList()
                        )
                    },
                    enabled = !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("complete_onboarding_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text(if (selectedRole == "doctor") "Create Doctor Account" else "Create Patient Account", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun RoleChoiceCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, BrandRed) else null
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) BrandRed else BrandNavy)
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
