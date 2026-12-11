package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.AiDoctorRepository
import com.example.data.repository.AiLogicService
import com.example.firebase.configureAppCheck
import com.example.supabase.SupabaseConfig
import com.example.supabase.SupabaseSessionManager
import com.example.ui.screens.*
import com.example.ui.theme.AiDoctorTheme
import com.example.ui.theme.BrandNavy
import com.example.ui.viewmodel.AiDoctorViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Initialize Firebase & App Check BEFORE enableEdgeToEdge / setContent / Firestore
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            AiDoctorTheme {
                val context = LocalContext.current
                val authUser by remember { Firebase.auth.authStateFlow() }
                    .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
                val supabaseSession by remember(context) {
                    SupabaseSessionManager.getSession(context)
                    SupabaseSessionManager.sessionFlow
                }.collectAsStateWithLifecycle()

                val supabaseConfigured = SupabaseConfig.isConfigured()
                val currentUser = authUser
                val effectiveUserId = when {
                    currentUser == null -> null
                    supabaseConfigured -> supabaseSession?.userId
                    else -> currentUser.uid
                }

                if (currentUser == null || effectiveUserId == null) {
                    AuthScreen(onAuthSuccess = {})
                } else {
                    key(effectiveUserId) {
                        AuthenticatedAppShell(
                            firebaseUser = currentUser,
                            effectiveUserId = effectiveUserId
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedAppShell(
    firebaseUser: FirebaseUser,
    effectiveUserId: String
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()

    val viewModel: AiDoctorViewModel = viewModel(
        key = effectiveUserId,
        factory = viewModelFactory {
            initializer {
                AiDoctorViewModel(
                    repository = AiDoctorRepository(appContext),
                    aiLogicService = AiLogicService(),
                    currentUserId = effectiveUserId
                )
            }
        }
    )

    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val canNavigateBack by viewModel.canNavigateBack.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.feedbackMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    when (val state = userProfileState) {
        UiState.Loading -> {
            Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text("Loading your health workspace...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        is UiState.Error -> {
            Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Unable to load profile", fontWeight = FontWeight.Bold)
                            Text(state.message, style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { signOutUser(appContext, credentialManager, scope) }) {
                                Text("Sign Out")
                            }
                        }
                    }
                }
            }
        }
        is UiState.Success -> {
            val profile = state.data
            if (profile == null) {
                OnboardingScreen(
                    defaultName = firebaseUser.displayName.orEmpty().ifBlank {
                        firebaseUser.email?.substringBefore("@").orEmpty()
                    },
                    defaultEmail = firebaseUser.email.orEmpty(),
                    isSaving = isSaving,
                    onComplete = { name, role, specialty, qual, reg, phone, bio, avail, allergies, conditions ->
                        viewModel.completeOnboarding(
                            name = name,
                            role = role,
                            specialty = specialty,
                            qualifications = qual,
                            regNumber = reg,
                            contactNumber = phone,
                            bio = bio,
                            availability = avail,
                            allergies = allergies,
                            existingConditions = conditions
                        )
                    },
                    onSignOut = { signOutUser(appContext, credentialManager, scope) }
                )
            } else {
                LaunchedEffect(profile.userId, profile.role) {
                    val startRoute = if (profile.role == "doctor") "doctor-dashboard" else "overview"
                    if (currentScreen == "overview" && startRoute != "overview") {
                        viewModel.setRootScreen(startRoute)
                    }
                }

                SignedInMainScaffold(
                    user = profile,
                    viewModel = viewModel,
                    currentScreen = currentScreen,
                    canNavigateBack = canNavigateBack,
                    isSaving = isSaving,
                    snackbarHostState = snackbarHostState,
                    onSignOut = { signOutUser(appContext, credentialManager, scope) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignedInMainScaffold(
    user: UserProfile,
    viewModel: AiDoctorViewModel,
    currentScreen: String,
    canNavigateBack: Boolean,
    isSaving: Boolean,
    snackbarHostState: SnackbarHostState,
    onSignOut: () -> Unit
) {
    BackHandler(enabled = canNavigateBack) {
        viewModel.navigateBack()
    }

    val verifiedDoctorsState by viewModel.verifiedDoctorsState.collectAsStateWithLifecycle()
    val medicationsState by viewModel.medicationsState.collectAsStateWithLifecycle()
    val vitalsState by viewModel.vitalsState.collectAsStateWithLifecycle()
    val reportsState by viewModel.reportsState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val patientCareRequestsState by viewModel.patientCareRequestsState.collectAsStateWithLifecycle()
    val patientAppointmentsState by viewModel.patientAppointmentsState.collectAsStateWithLifecycle()
    val doctorProfileState by viewModel.ownDoctorProfileState.collectAsStateWithLifecycle()
    val doctorCareRequestsState by viewModel.doctorCareRequestsState.collectAsStateWithLifecycle()
    val doctorAppointmentsState by viewModel.doctorAppointmentsState.collectAsStateWithLifecycle()
    val sharedProfilesState by viewModel.sharedProfilesState.collectAsStateWithLifecycle()
    val allDoctorsAdminState by viewModel.allDoctorsAdminState.collectAsStateWithLifecycle()
    val preselectedDoctor by viewModel.preselectedDoctorForBooking.collectAsStateWithLifecycle()

    val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val aiThinking by viewModel.aiThinking.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val reportAnalysisState by viewModel.reportAnalysisState.collectAsStateWithLifecycle()

    val medications = (medicationsState as? UiState.Success)?.data.orEmpty()
    val vitals = (vitalsState as? UiState.Success)?.data.orEmpty()
    val reports = (reportsState as? UiState.Success)?.data.orEmpty()
    val verifiedDoctors = (verifiedDoctorsState as? UiState.Success)?.data.orEmpty()
    val patientAppointments = (patientAppointmentsState as? UiState.Success)?.data.orEmpty()

    val navItems = remember(user.role) {
        if (user.role == "doctor") {
            listOf(
                NavDestinationItem("doctor-dashboard", "Workspace", Icons.Default.Dashboard),
                NavDestinationItem("appointments", "Visits", Icons.Default.CalendarMonth),
                NavDestinationItem("messages", "Messages", Icons.Default.Forum),
                NavDestinationItem("assistant", "AI Guide", Icons.Default.SmartToy)
            )
        } else {
            listOf(
                NavDestinationItem("overview", "Home", Icons.Default.Home),
                NavDestinationItem("assistant", "AI Guide", Icons.Default.SmartToy),
                NavDestinationItem("care-hub", "Care", Icons.Default.LocalHospital),
                NavDestinationItem("messages", "Chat", Icons.Default.Forum),
                NavDestinationItem("patient-dashboard", "Profile", Icons.Default.Person)
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            getScreenTitle(currentScreen),
                            fontWeight = FontWeight.Bold,
                            color = BrandNavy,
                            maxLines = 1
                        )
                    },
                    navigationIcon = {
                        if (canNavigateBack) {
                            IconButton(
                                onClick = { viewModel.navigateBack() },
                                modifier = Modifier.testTag("topbar_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    actions = {
                        if (viewModel.isAdminUser) {
                            IconButton(
                                onClick = {
                                    viewModel.navigateTo(
                                        if (currentScreen == "admin-dashboard") {
                                            if (user.role == "doctor") "doctor-dashboard" else "overview"
                                        } else {
                                            "admin-dashboard"
                                        }
                                    )
                                },
                                modifier = Modifier.testTag("topbar_admin_button")
                            ) {
                                Icon(
                                    Icons.Default.AdminPanelSettings,
                                    contentDescription = "Admin portal",
                                    tint = if (currentScreen == "admin-dashboard") MaterialTheme.colorScheme.primary else BrandNavy
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.navigateTo("emergency") },
                            modifier = Modifier.testTag("topbar_emergency_button")
                        ) {
                            Icon(Icons.Default.PhoneInTalk, contentDescription = "Emergency 112", tint = MaterialTheme.colorScheme.error)
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("topbar_signout_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Sign Out")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        navItems.forEach { item ->
                            NavigationBarItem(
                                selected = currentScreen == item.route,
                                onClick = { viewModel.navigateTo(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        navItems.forEach { item ->
                            NavigationRailItem(
                                selected = currentScreen == item.route,
                                onClick = { viewModel.navigateTo(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when (currentScreen) {
                        "overview" -> OverviewScreen(
                            user = user,
                            medications = medications,
                            vitals = vitals,
                            appointments = patientAppointments,
                            onNavigate = { viewModel.navigateTo(it) }
                        )
                        "patient-dashboard" -> PatientDashboardScreen(
                            user = user,
                            meds = medications,
                            vitals = vitals,
                            onUpdateMedicalInfo = { name, allergies, conditions ->
                                viewModel.updatePatientMedicalInfo(name, allergies, conditions)
                            },
                            onNavigate = { viewModel.navigateTo(it) }
                        )
                        "assistant" -> AssistantScreen(
                            messages = aiMessages,
                            isThinking = aiThinking,
                            errorMessage = aiError,
                            onAskQuestion = { viewModel.askAiQuestion(it) },
                            onClearChat = { viewModel.clearAiChat() },
                            onOpenEmergency = { viewModel.navigateTo("emergency") }
                        )
                        "care-hub", "care" -> CareScreen(
                            onNavigate = { viewModel.navigateTo(it) }
                        )
                        "learn" -> LearnScreen(resources = viewModel.healthResources)
                        "medicines" -> MedicinesScreen(onNavigate = { viewModel.navigateTo(it) })
                        "medications" -> MedicationScreen(
                            medications = medications,
                            onAddMedication = { name, dosage, time, freq, notes ->
                                viewModel.addMedication(name, dosage, time, freq, notes)
                            },
                            onToggleTaken = { id, taken -> viewModel.toggleMedicationTaken(id, taken) },
                            onDeleteMedication = { id -> viewModel.deleteMedication(id) }
                        )
                        "vitals" -> VitalsScreen(
                            vitals = vitals,
                            onAddVital = { type, value, unit, status, notes ->
                                viewModel.addVital(type, value, unit, status, notes)
                            },
                            onDeleteVital = { id -> viewModel.deleteVital(id) }
                        )
                        "reports" -> ReportExplainerScreen(
                            reports = reports,
                            analysisState = reportAnalysisState,
                            onAnalyzeText = { text ->
                                viewModel.analyzeAndSaveReport("text", textInput = text)
                            },
                            onAnalyzeImage = { bmp, name ->
                                viewModel.analyzeAndSaveReport("image", imageBitmap = bmp, fileName = name)
                            },
                            onAnalyzePdf = { bytes, name ->
                                viewModel.analyzeAndSaveReport("pdf", pdfBytes = bytes, fileName = name)
                            },
                            onDeleteReport = { id -> viewModel.deleteReport(id) },
                            onClearStatus = { viewModel.clearReportAnalysisStatus() }
                        )
                        "locator" -> LocatorScreen(facilities = viewModel.facilities)
                        "emergency" -> EmergencyScreen(onOpenLocator = { viewModel.navigateTo("locator") })
                        "doctors" -> DoctorsScreen(
                            user = user,
                            doctorsState = verifiedDoctorsState,
                            careRequestsState = patientCareRequestsState,
                            onSendCareRequest = { doc, msg, share ->
                                viewModel.sendCareRequest(user, doc, msg, share)
                            },
                            onBookAppointment = { doc ->
                                viewModel.navigateTo("appointments", doctorForBooking = doc)
                            },
                            onOpenChat = { doc ->
                                viewModel.openConversationWithDoctor(user, doc)
                            },
                            onOpenPremium = { viewModel.navigateTo("premium") }
                        )
                        "doctor-dashboard" -> DoctorDashboardScreen(
                            user = user,
                            doctorProfileState = doctorProfileState,
                            careRequestsState = doctorCareRequestsState,
                            appointmentsState = doctorAppointmentsState,
                            sharedProfilesState = sharedProfilesState,
                            isSaving = isSaving,
                            onUpdateDoctorProfile = { fullName, spec, qual, phone, bio, avail ->
                                viewModel.updateDoctorProfile(fullName, spec, qual, phone, bio, avail)
                            },
                            onReplyCareRequest = { req, reply, accept ->
                                viewModel.replyCareRequest(req, reply, accept)
                            },
                            onOpenMessages = { viewModel.navigateTo("messages") },
                            onOpenAppointments = { viewModel.navigateTo("appointments") },
                            onNavigate = { viewModel.navigateTo(it) }
                        )
                        "admin-dashboard" -> AdminDashboardScreen(
                            doctorsState = allDoctorsAdminState,
                            onVerifyDoctor = { id, approved -> viewModel.verifyDoctor(id, approved) },
                            onSeedOfficialDoctors = { viewModel.seedOfficialDoctors() }
                        )
                        "premium" -> PremiumScreen(
                            user = user,
                            isSaving = isSaving,
                            onActivatePass = { method -> viewModel.activateAccessPass(method) },
                            onBrowseDoctors = { viewModel.navigateTo("doctors") },
                            onViewReceipts = { viewModel.navigateTo("payments") }
                        )
                        "payments" -> PaymentsScreen(
                            user = user,
                            transactionsState = transactionsState,
                            onOpenPremium = { viewModel.navigateTo("premium") }
                        )
                        "messages" -> MessagesScreen(
                            user = user,
                            conversationsState = conversationsState,
                            activeConversationId = activeConversationId,
                            messagesState = activeMessagesState,
                            onSelectConversation = { viewModel.selectConversation(it) },
                            onSendMessage = { conv, text ->
                                viewModel.sendChatMessage(conv, user.name, text)
                            },
                            onFindDoctor = { viewModel.navigateTo("doctors") }
                        )
                        "appointments" -> AppointmentsScreen(
                            user = user,
                            verifiedDoctors = verifiedDoctors,
                            appointmentsState = if (user.role == "doctor") doctorAppointmentsState else patientAppointmentsState,
                            preselectedDoctor = preselectedDoctor,
                            onClearPreselectedDoctor = { viewModel.clearPreselectedDoctor() },
                            onBookAppointment = { doc, date, time, reason, type ->
                                viewModel.bookAppointment(user, doc, date, time, reason, type)
                            },
                            onUpdateStatus = { id, status, notes ->
                                viewModel.updateAppointmentStatus(id, status, notes)
                            },
                            onFindDoctor = { viewModel.navigateTo("doctors") }
                        )
                        else -> OverviewScreen(
                            user = user,
                            medications = medications,
                            vitals = vitals,
                            appointments = patientAppointments,
                            onNavigate = { viewModel.navigateTo(it) }
                        )
                    }
                }
            }
        }
    }
}

private fun getScreenTitle(screen: String): String = when (screen) {
    "overview" -> "AI Doctor"
    "patient-dashboard" -> "Health Profile"
    "assistant" -> "EK Ghana AI"
    "care-hub", "care" -> "Care Hub"
    "learn" -> "Health Library"
    "medicines" -> "Medicine Safety"
    "medications" -> "Medications"
    "vitals" -> "Vitals Tracker"
    "reports" -> "Report Explainer"
    "locator" -> "Hospital Locator"
    "emergency" -> "Emergency 112"
    "doctors" -> "Verified Doctors"
    "doctor-dashboard" -> "Doctor Workspace"
    "admin-dashboard" -> "Admin Verification"
    "premium" -> "Access Pass"
    "payments" -> "Receipts"
    "messages" -> "Care Messages"
    "appointments" -> "Appointments"
    else -> "AI Doctor"
}
