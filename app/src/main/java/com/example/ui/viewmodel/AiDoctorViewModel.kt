package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.repository.AiDoctorRepository
import com.example.data.repository.AiLogicService
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class AiDoctorViewModel(
    private val repository: AiDoctorRepository,
    private val aiLogicService: AiLogicService,
    val currentUserId: String
) : ViewModel() {

    private companion object {
        const val TAG = "AiDoctorViewModel"
        const val STOP_TIMEOUT_MS = 5_000L
    }

    private fun <T> Flow<T>.toUiStateFlow(initial: UiState<T> = UiState.Loading): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Stream error", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load data"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = initial
            )

    val isAdminUser: Boolean = repository.isCurrentUserAdmin()

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow()

    val verifiedDoctorsState: StateFlow<UiState<List<DoctorProfile>>> =
        repository.observeVerifiedDoctors().toUiStateFlow()

    val medicationsState: StateFlow<UiState<List<MedicationRecord>>> =
        repository.observeMedications(currentUserId).toUiStateFlow()

    val vitalsState: StateFlow<UiState<List<VitalRecord>>> =
        repository.observeVitals(currentUserId).toUiStateFlow()

    val reportsState: StateFlow<UiState<List<MedicalReportRecord>>> =
        repository.observeReports(currentUserId).toUiStateFlow()

    val transactionsState: StateFlow<UiState<List<TransactionRecord>>> =
        repository.observeTransactions(currentUserId).toUiStateFlow()

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId).toUiStateFlow()

    val patientCareRequestsState: StateFlow<UiState<List<CareRequest>>> =
        repository.observePatientCareRequests(currentUserId).toUiStateFlow()

    val patientAppointmentsState: StateFlow<UiState<List<AppointmentRecord>>> =
        repository.observePatientAppointments(currentUserId).toUiStateFlow()

    val ownDoctorProfileState: StateFlow<UiState<DoctorProfile?>> =
        userProfileState.flatMapLatest { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile?.role == "doctor") {
                repository.observeOwnDoctorProfile(currentUserId).map<DoctorProfile?, UiState<DoctorProfile?>> { UiState.Success(it) }
                    .catch { emit(UiState.Error(it.localizedMessage ?: "Failed to load doctor profile")) }
            } else {
                flowOf(UiState.Success(null))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val doctorCareRequestsState: StateFlow<UiState<List<CareRequest>>> =
        userProfileState.flatMapLatest { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile?.role == "doctor") {
                repository.observeDoctorCareRequests(currentUserId)
                    .map<List<CareRequest>, UiState<List<CareRequest>>> { UiState.Success(it) }
                    .catch { emit(UiState.Error(it.localizedMessage ?: "Failed to load requests")) }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val doctorAppointmentsState: StateFlow<UiState<List<AppointmentRecord>>> =
        userProfileState.flatMapLatest { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile?.role == "doctor") {
                repository.observeDoctorAppointments(currentUserId)
                    .map<List<AppointmentRecord>, UiState<List<AppointmentRecord>>> { UiState.Success(it) }
                    .catch { emit(UiState.Error(it.localizedMessage ?: "Failed to load appointments")) }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val sharedProfilesState: StateFlow<UiState<List<SharedHealthProfile>>> =
        userProfileState.flatMapLatest { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile?.role == "doctor") {
                repository.observeSharedProfilesForDoctor(currentUserId)
                    .map<List<SharedHealthProfile>, UiState<List<SharedHealthProfile>>> { UiState.Success(it) }
                    .catch { emit(UiState.Error(it.localizedMessage ?: "Failed to load shared profiles")) }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val allDoctorsAdminState: StateFlow<UiState<List<DoctorProfile>>> =
        if (isAdminUser) {
            repository.observeAllDoctorsAdmin().toUiStateFlow()
        } else {
            MutableStateFlow<UiState<List<DoctorProfile>>>(UiState.Success(emptyList())).asStateFlow()
        }

    // --- Navigation & BackStack ---
    private val _backStack = MutableStateFlow(listOf("overview"))
    val currentScreen: StateFlow<String> = _backStack.map { it.lastOrNull() ?: "overview" }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "overview")
    val canNavigateBack: StateFlow<Boolean> = _backStack.map { it.size > 1 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val activeMessagesState: StateFlow<UiState<List<ChatThreadMessage>>> =
        _activeConversationId.flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(convId)
                    .map<List<ChatThreadMessage>, UiState<List<ChatThreadMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Failed to load messages"))
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    private val _preselectedDoctorForBooking = MutableStateFlow<DoctorProfile?>(null)
    val preselectedDoctorForBooking: StateFlow<DoctorProfile?> = _preselectedDoctorForBooking.asStateFlow()

    private val _feedbackMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedbackMessage: SharedFlow<String> = _feedbackMessage.asSharedFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    fun setRootScreen(screen: String) {
        _backStack.value = listOf(screen)
    }

    fun navigateTo(screen: String, doctorForBooking: DoctorProfile? = null) {
        if (doctorForBooking != null) {
            _preselectedDoctorForBooking.value = doctorForBooking
        }
        val current = _backStack.value
        if (current.lastOrNull() == screen) return
        val topLevelTabs = setOf("overview", "patient-dashboard", "assistant", "care-hub", "doctor-dashboard", "messages", "admin-dashboard")
        _backStack.value = if (screen in topLevelTabs) {
            listOf(screen)
        } else {
            current + screen
        }
    }

    fun navigateBack(): Boolean {
        val current = _backStack.value
        return if (current.size > 1) {
            _backStack.value = current.dropLast(1)
            true
        } else {
            false
        }
    }

    fun selectConversation(convId: String?) {
        _activeConversationId.value = convId
    }

    fun clearPreselectedDoctor() {
        _preselectedDoctorForBooking.value = null
    }

    // --- Profile Onboarding & Mutations ---
    fun completeOnboarding(
        name: String,
        role: String,
        specialty: String? = null,
        qualifications: String? = null,
        regNumber: String? = null,
        contactNumber: String? = null,
        bio: String? = null,
        availability: String? = null,
        allergies: List<String> = emptyList(),
        existingConditions: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.createUserProfile(
                name = name,
                role = role,
                specialty = specialty,
                qualifications = qualifications,
                regNumber = regNumber,
                contactNumber = contactNumber,
                bio = bio,
                availability = availability,
                allergies = allergies,
                existingConditions = existingConditions
            )
            _isSaving.value = false
            res.onSuccess {
                setRootScreen(if (role == "doctor") "doctor-dashboard" else "overview")
                _feedbackMessage.tryEmit("Welcome! Your profile is saved.")
            }.onFailure {
                _feedbackMessage.tryEmit(it.localizedMessage ?: "Failed to create profile.")
            }
        }
    }

    fun updatePatientMedicalInfo(name: String, allergies: List<String>, conditions: List<String>) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.updatePatientMedicalInfo(name, allergies, conditions)
            _isSaving.value = false
            res.onSuccess { _feedbackMessage.tryEmit("Medical profile updated.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Update failed.") }
        }
    }

    fun updateDoctorProfile(
        fullName: String,
        specialty: String,
        qualifications: String,
        contactNumber: String,
        bio: String,
        availability: String
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.updateDoctorProfile(fullName, specialty, qualifications, contactNumber, bio, availability)
            _isSaving.value = false
            res.onSuccess { _feedbackMessage.tryEmit("Doctor profile updated.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Update failed.") }
        }
    }

    // --- Medications ---
    fun addMedication(name: String, dosage: String, time: String, frequency: String, notes: String? = null) {
        viewModelScope.launch {
            val res = repository.addMedication(name, dosage, time, frequency, notes)
            res.onSuccess { _feedbackMessage.tryEmit("Medication added to schedule.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Failed to add medication.") }
        }
    }

    fun toggleMedicationTaken(medId: String, takenToday: Boolean) {
        viewModelScope.launch {
            val res = repository.toggleMedicationTaken(medId, takenToday)
            res.onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Could not update medication.") }
        }
    }

    fun deleteMedication(medId: String) {
        viewModelScope.launch {
            val res = repository.deleteMedication(medId)
            res.onSuccess { _feedbackMessage.tryEmit("Medication removed.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Could not delete medication.") }
        }
    }

    // --- Vitals ---
    fun addVital(type: String, value: String, unit: String, status: String, notes: String? = null) {
        viewModelScope.launch {
            val res = repository.addVital(type, value, unit, status, notes)
            res.onSuccess { _feedbackMessage.tryEmit("Vital reading logged.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Failed to log vital.") }
        }
    }

    fun deleteVital(vitalId: String) {
        viewModelScope.launch {
            val res = repository.deleteVital(vitalId)
            res.onSuccess { _feedbackMessage.tryEmit("Vital entry removed.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Could not remove vital.") }
        }
    }

    // --- Care Requests & Appointments & Messages ---
    fun sendCareRequest(
        patient: UserProfile,
        doctor: DoctorProfile,
        message: String,
        shareHealthProfile: Boolean
    ) {
        viewModelScope.launch {
            val vitals = (vitalsState.value as? UiState.Success)?.data.orEmpty()
            val meds = (medicationsState.value as? UiState.Success)?.data.orEmpty()
            val vitalsSummary = vitals.take(5).joinToString(" | ") { "${it.type}: ${it.value} ${it.unit} (${it.status})" }
                .ifBlank { "No recent vitals logged" }
            val medsSummary = meds.take(6).joinToString(" | ") { "${it.name} ${it.dosage} (${it.frequency})" }
                .ifBlank { "No active medications" }
            val res = repository.sendCareRequest(patient, doctor, message, shareHealthProfile, vitalsSummary, medsSummary)
            res.onSuccess { _feedbackMessage.tryEmit("Care request sent to ${doctor.fullName}.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Failed to send request.") }
        }
    }

    fun replyCareRequest(request: CareRequest, replyText: String, accept: Boolean = true) {
        viewModelScope.launch {
            val res = repository.replyCareRequest(request, replyText, accept)
            res.onSuccess {
                _feedbackMessage.tryEmit(if (accept) "Reply sent & care chat opened." else "Request declined.")
            }.onFailure {
                _feedbackMessage.tryEmit(it.localizedMessage ?: "Failed to send reply.")
            }
        }
    }

    fun bookAppointment(
        patient: UserProfile,
        doctor: DoctorProfile,
        date: String,
        time: String,
        reason: String,
        consultationType: String
    ) {
        viewModelScope.launch {
            val res = repository.bookAppointment(patient, doctor, date, time, reason, consultationType)
            res.onSuccess { _feedbackMessage.tryEmit("Appointment requested with ${doctor.fullName}.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Failed to book appointment.") }
        }
    }

    fun updateAppointmentStatus(appointmentId: String, status: String, notes: String? = null) {
        viewModelScope.launch {
            val res = repository.updateAppointmentStatus(appointmentId, status, notes)
            res.onSuccess { _feedbackMessage.tryEmit("Appointment marked $status.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Failed to update appointment.") }
        }
    }

    fun openConversationWithDoctor(patient: UserProfile, doctor: DoctorProfile) {
        viewModelScope.launch {
            val res = repository.openOrCreateConversation(patient.userId, patient.name, doctor)
            res.onSuccess { convId ->
                _activeConversationId.value = convId
                navigateTo("messages")
            }.onFailure {
                _feedbackMessage.tryEmit(it.localizedMessage ?: "Unable to open conversation.")
            }
        }
    }

    fun sendChatMessage(conversation: Conversation, senderName: String, text: String) {
        viewModelScope.launch {
            val res = repository.sendChatMessage(conversation, senderName, text)
            res.onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Message failed to send.") }
        }
    }

    // --- Doctor Access Pass ---
    fun activateAccessPass(paymentMethod: String) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.activateAccessPass(paymentMethod)
            _isSaving.value = false
            res.onSuccess {
                _feedbackMessage.tryEmit("30-Day Doctor Access Pass activated!")
                navigateTo("doctors")
            }.onFailure {
                _feedbackMessage.tryEmit(it.localizedMessage ?: "Pass activation failed.")
            }
        }
    }

    // --- Admin Actions ---
    fun verifyDoctor(doctorId: String, approved: Boolean) {
        viewModelScope.launch {
            val res = repository.verifyDoctor(doctorId, approved)
            res.onSuccess { _feedbackMessage.tryEmit(if (approved) "Doctor verified." else "Doctor rejected.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Verification update failed.") }
        }
    }

    fun seedOfficialDoctors() {
        viewModelScope.launch {
            val res = repository.adminSeedOfficialDoctors()
            res.onSuccess { _feedbackMessage.tryEmit("Official sample doctors added.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Failed to seed doctors.") }
        }
    }

    // --- AI Health Guide ---
    private val initialGreeting = AiChatMessage(
        id = "welcome",
        sender = "assistant",
        text = "Hello! I am your EK Ghana AI health guide. Ask me about symptoms, lab terms, medications, or preventive wellness.",
        disclaimer = "AI health guide · General educational information only",
        followUpQuestions = listOf(
            "What do high blood pressure readings mean?",
            "How can I prepare questions for a doctor visit?",
            "What are safe fever care steps at home?"
        )
    )

    private val _aiMessages = MutableStateFlow(listOf(initialGreeting))
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    private val _aiThinking = MutableStateFlow(false)
    val aiThinking: StateFlow<Boolean> = _aiThinking.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val emergencyPattern = Regex(
        "\\b(chest pain|can['’]t breathe|cannot breathe|difficulty breathing|trouble breathing|" +
            "shortness of breath|severe bleeding|bleeding heavily|unconscious|not breathing|" +
            "signs of stroke|face drooping|heart attack|severe allergic reaction|suicid|" +
            "poisoning|overdose|seizure|convulsion)\\b",
        RegexOption.IGNORE_CASE
    )

    fun askAiQuestion(question: String) {
        val clean = question.trim()
        if (clean.isBlank() || _aiThinking.value) return
        _aiError.value = null

        val userMsg = AiChatMessage(id = UUID.randomUUID().toString(), sender = "user", text = clean)
        if (emergencyPattern.containsMatchIn(clean)) {
            val emergencyMsg = AiChatMessage(
                id = UUID.randomUUID().toString(),
                sender = "assistant",
                text = "Your message may describe a medical emergency. Contact local emergency services right away or go to the nearest emergency department. In Ghana, dial 112 or Ambulance 193 immediately.",
                urgent = true,
                disclaimer = "Urgent local safety notice · Question was not sent to AI"
            )
            _aiMessages.value = _aiMessages.value + userMsg + emergencyMsg
            return
        }

        val priorHistory = _aiMessages.value
            .filter { it.id != "welcome" && !it.urgent }
            .takeLast(8)
            .map { (if (it.sender == "user") "user" else "model") to it.text }

        _aiMessages.value = _aiMessages.value + userMsg
        _aiThinking.value = true

        viewModelScope.launch {
            try {
                aiLogicService.streamHealthAnswer(priorHistory, clean).collect { reply ->
                    val botMsg = AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        sender = "assistant",
                        text = reply,
                        disclaimer = "General education only — not a diagnosis or treatment plan.",
                        followUpQuestions = listOf(
                            "When should I see a doctor in person?",
                            "What warning signs should I watch for?"
                        ),
                        sources = listOf(
                            SourceItem("World Health Organization", "https://www.who.int/", "Global health guidance"),
                            SourceItem("Ghana Health Service", "https://www.ghs.gov.gh/", "National health updates")
                        )
                    )
                    _aiMessages.value = _aiMessages.value + botMsg
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                _aiError.value = e.localizedMessage ?: "AI health guide could not respond right now."
            } finally {
                _aiThinking.value = false
            }
        }
    }

    fun clearAiChat() {
        _aiError.value = null
        _aiMessages.value = listOf(initialGreeting)
    }

    // --- Real AI Medical Report Explainer ---
    private val _reportAnalysisState = MutableStateFlow<UiState<MedicalReportRecord?>?>(null)
    val reportAnalysisState: StateFlow<UiState<MedicalReportRecord?>?> = _reportAnalysisState.asStateFlow()

    fun clearReportAnalysisStatus() {
        _reportAnalysisState.value = null
    }

    fun analyzeAndSaveReport(
        sourceType: String,
        textInput: String? = null,
        imageBitmap: Bitmap? = null,
        pdfBytes: ByteArray? = null,
        fileName: String? = null
    ) {
        if (textInput.isNullOrBlank() && imageBitmap == null && pdfBytes == null) {
            _reportAnalysisState.value = UiState.Error("Please select an image, PDF, or enter report text.")
            return
        }
        viewModelScope.launch {
            _reportAnalysisState.value = UiState.Loading
            try {
                val result = aiLogicService.analyzeReport(
                    textInput = textInput,
                    imageBitmap = imageBitmap,
                    pdfBytes = pdfBytes,
                    fileName = fileName
                )
                val saveRes = repository.saveAnalyzedReport(sourceType, result)
                saveRes.onSuccess {
                    _reportAnalysisState.value = UiState.Success(
                        MedicalReportRecord(
                            title = result.title,
                            reportDate = "Today",
                            sourceType = sourceType,
                            summary = result.summary,
                            keyFindings = result.keyFindings,
                            abnormalFindings = result.abnormalFindings,
                            questionsForDoctor = result.questionsForDoctor
                        )
                    )
                    _feedbackMessage.tryEmit("Report analyzed and saved to your health profile.")
                }.onFailure { err ->
                    _reportAnalysisState.value = UiState.Error(err.localizedMessage ?: "Analyzed, but failed to save report.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Report analysis failed", e)
                _reportAnalysisState.value = UiState.Error(e.localizedMessage ?: "Could not analyze report.")
            }
        }
    }

    fun deleteReport(reportId: String) {
        viewModelScope.launch {
            val res = repository.deleteReport(reportId)
            res.onSuccess { _feedbackMessage.tryEmit("Report deleted.") }
                .onFailure { _feedbackMessage.tryEmit(it.localizedMessage ?: "Could not delete report.") }
        }
    }

    val healthResources = repository.healthResources
    val facilities = repository.facilities
}
