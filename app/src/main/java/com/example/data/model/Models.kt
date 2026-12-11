package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = "patient", // "patient" or "doctor"
    val countryCode: String? = "GH",
    val premiumActive: Boolean = false,
    val premiumExpiresAt: String? = null,
    val specialty: String? = null,
    val qualifications: String? = null,
    val regNumber: String? = null,
    val contactNumber: String? = null,
    val bio: String? = null,
    val allergies: List<String> = emptyList(),
    val existingConditions: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DoctorProfile(
    val doctorId: String = "",
    val fullName: String = "",
    val specialty: String = "",
    val qualifications: String = "",
    val regNumber: String? = null,
    val contactNumber: String = "",
    val bio: String? = null,
    val availability: String? = null,
    val verificationStatus: String = "pending", // "pending", "verified", "rejected"
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MedicationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val dosage: String = "",
    val scheduleTime: String = "",
    val frequency: String = "",
    val active: Boolean = true,
    val takenToday: Boolean = false,
    val lastTakenDate: String? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VitalRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "Blood Pressure",
    val value: String = "",
    val unit: String = "",
    val status: String = "Normal", // "Normal", "Watch", "High"
    val notes: String? = null,
    val recordedAtLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MedicalReportRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val reportDate: String = "",
    val sourceType: String = "text", // "image", "pdf", "text"
    val summary: String = "",
    val keyFindings: List<String> = emptyList(),
    val abnormalFindings: List<String> = emptyList(),
    val questionsForDoctor: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TransactionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val reference: String = "",
    val amountMinor: Long = 0L,
    val currency: String = "GHS",
    val planName: String = "",
    val paymentMethod: String = "",
    val status: String = "success",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CareRequest(
    @DocumentId val id: String = "",
    val patientId: String = "",
    val patientName: String = "",
    val patientEmail: String = "",
    val doctorId: String = "",
    val doctorName: String = "",
    val specialty: String = "",
    val contactNumber: String = "",
    val message: String = "",
    val shareHealthProfile: Boolean = false,
    val status: String = "pending", // "pending", "replied", "connected", "declined"
    val doctorReply: String? = null,
    val repliedAtLabel: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppointmentRecord(
    @DocumentId val id: String = "",
    val patientId: String = "",
    val patientName: String = "",
    val doctorId: String = "",
    val doctorName: String = "",
    val specialty: String = "",
    val date: String = "",
    val time: String = "",
    val reason: String = "",
    val consultationType: String = "In-Person", // "In-Person", "Video / Phone"
    val status: String = "pending", // "pending", "approved", "rejected", "cancelled", "completed"
    val doctorNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val patientId: String = "",
    val patientName: String = "",
    val doctorId: String = "",
    val doctorName: String = "",
    val specialty: String = "",
    val doctorPhone: String? = null,
    val memberUids: List<String> = emptyList(),
    val lastMessage: String = "",
    val lastMessageAtLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatThreadMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val text: String = "",
    val sentAtLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedHealthProfile(
    @DocumentId val id: String = "",
    val patientId: String = "",
    val patientName: String = "",
    val doctorId: String = "",
    val memberUids: List<String> = emptyList(),
    val allergies: List<String> = emptyList(),
    val existingConditions: List<String> = emptyList(),
    val vitalsSummary: String = "",
    val medicationsSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class HealthResource(
    val title: String,
    val description: String,
    val url: String,
    val tag: String
)

data class HealthcareFacility(
    val id: Int,
    val name: String,
    val type: String, // "Hospital", "Clinic", "Pharmacy"
    val address: String,
    val city: String,
    val contactNumber: String,
    val openHours: String
)

data class AiChatMessage(
    val id: String,
    val sender: String, // "user" or "assistant"
    val text: String,
    val disclaimer: String = "",
    val urgent: Boolean = false,
    val followUpQuestions: List<String> = emptyList(),
    val sources: List<SourceItem> = emptyList()
)

data class SourceItem(
    val title: String,
    val url: String,
    val reason: String = ""
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
