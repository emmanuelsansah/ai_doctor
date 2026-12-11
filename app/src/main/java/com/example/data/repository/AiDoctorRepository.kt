package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.*
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.supabase.SupabaseConfig
import com.example.supabase.SupabaseSessionManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class AiDoctorRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val appContext: Context? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appContext = context.applicationContext
    )

    private val supabase: SupabaseDataSource? by lazy {
        appContext?.let { SupabaseDataSource(it) }
    }

    private val useSupabase: Boolean
        get() = appContext != null &&
            SupabaseConfig.isConfigured() &&
            SupabaseSessionManager.hasSession(appContext)

    companion object {
        const val ADMIN_EMAIL = "emmanuelsansah020@gmail.com"
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing cloud health records.")

    private fun todayDateString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    private fun nowTimeLabel(): String =
        SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault()).format(Date())

    private fun nowDateTimeLabel(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())

    fun isCurrentUserAdmin(): Boolean {
        if (useSupabase && appContext != null) {
            return SupabaseSessionManager.isCurrentUserAdmin(appContext, ADMIN_EMAIL)
        }
        val user = auth.currentUser ?: return false
        return user.email.equals(ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    private fun <T> Flow<T>.handleStreamErrors(op: OperationType, path: String, uid: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val ex = firestoreError ?: (error as? Exception)
            if (ex != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(ex, op, path)
            }
            throw error
        }

    // --- User Profile ---
    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeUserProfile(userId))
            return@flow
        }
        require(userId.isNotBlank()) { "User ID required" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .handleStreamErrors(OperationType.GET, path, userId)
        )
    }

    suspend fun createUserProfile(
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
    ): Result<Unit> {
        if (useSupabase) {
            return supabase!!.createUserProfile(name, role, specialty, qualifications, regNumber, contactNumber, bio, availability, allergies, existingConditions)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val email = auth.currentUser?.email ?: return Result.failure(IllegalStateException("Google email required."))
        val cleanRole = if (role == "doctor") "doctor" else "patient"
        val cleanName = name.trim().take(80).ifBlank { email.substringBefore("@").take(40) }
        val userPath = "users/$uid"
        return try {
            val userPayload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "email" to email.take(160),
                "role" to cleanRole,
                "countryCode" to "GH",
                "premiumActive" to false,
                "specialty" to specialty?.trim()?.take(80)?.takeIf { it.isNotBlank() },
                "qualifications" to qualifications?.trim()?.take(160)?.takeIf { it.isNotBlank() },
                "regNumber" to regNumber?.trim()?.take(64)?.takeIf { it.isNotBlank() },
                "contactNumber" to contactNumber?.trim()?.take(40)?.takeIf { it.isNotBlank() },
                "bio" to bio?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                "allergies" to allergies.take(20),
                "existingConditions" to existingConditions.take(20),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("users").document(uid).set(userPayload).await()

            if (cleanRole == "doctor") {
                val docPayload = mapOf(
                    "doctorId" to uid,
                    "fullName" to cleanName,
                    "specialty" to (specialty?.trim()?.take(80)?.ifBlank { "General Practitioner" } ?: "General Practitioner"),
                    "qualifications" to (qualifications?.trim()?.take(160)?.ifBlank { "MBChB" } ?: "MBChB"),
                    "regNumber" to regNumber?.trim()?.take(64)?.takeIf { it.isNotBlank() },
                    "contactNumber" to (contactNumber?.trim()?.take(40)?.ifBlank { "+233 00 000 0000" } ?: "+233 00 000 0000"),
                    "bio" to bio?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                    "availability" to (availability?.trim()?.take(120)?.ifBlank { "Mon–Fri, 9:00 AM – 5:00 PM" } ?: "Mon–Fri, 9:00 AM – 5:00 PM"),
                    "verificationStatus" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                db.collection("doctors").document(uid).set(docPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, userPath)
            Result.failure(e)
        }
    }

    suspend fun updatePatientMedicalInfo(
        name: String,
        allergies: List<String>,
        existingConditions: List<String>
    ): Result<Unit> {
        if (useSupabase) {
            return supabase!!.updatePatientMedicalInfo(name, allergies, existingConditions)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid"
        return try {
            val cleanName = name.trim().take(80).ifBlank { throw IllegalArgumentException("Name cannot be empty.") }
            db.collection("users").document(uid).update(
                mapOf(
                    "name" to cleanName,
                    "allergies" to allergies.map { it.trim() }.filter { it.isNotBlank() }.take(20),
                    "existingConditions" to existingConditions.map { it.trim() }.filter { it.isNotBlank() }.take(20),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDoctorProfile(
        fullName: String,
        specialty: String,
        qualifications: String,
        contactNumber: String,
        bio: String,
        availability: String
    ): Result<Unit> {
        if (useSupabase) {
            return supabase!!.updateDoctorProfile(fullName, specialty, qualifications, contactNumber, bio, availability)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanName = fullName.trim().take(80)
        val cleanSpec = specialty.trim().take(80)
        val cleanQual = qualifications.trim().take(160)
        val cleanPhone = contactNumber.trim().take(40)
        val cleanBio = bio.trim().take(500)
        val cleanAvail = availability.trim().take(120)
        if (cleanName.length < 2 || cleanSpec.length < 2 || cleanQual.length < 2 || cleanPhone.length < 4) {
            return Result.failure(IllegalArgumentException("Please enter valid name, specialty, qualifications, and phone number."))
        }
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "name" to cleanName,
                    "specialty" to cleanSpec,
                    "qualifications" to cleanQual,
                    "contactNumber" to cleanPhone,
                    "bio" to cleanBio,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("doctors").document(uid).update(
                mapOf(
                    "fullName" to cleanName,
                    "specialty" to cleanSpec,
                    "qualifications" to cleanQual,
                    "contactNumber" to cleanPhone,
                    "bio" to cleanBio,
                    "availability" to cleanAvail,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "doctors/$uid")
            Result.failure(e)
        }
    }

    // --- Doctors Directory ---
    fun observeVerifiedDoctors(): Flow<List<DoctorProfile>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeVerifiedDoctors())
            return@flow
        }
        val uid = requireUserId()
        emitAll(
            db.collection("doctors")
                .whereEqualTo("verificationStatus", "verified")
                .snapshots()
                .map { snap -> snap.toObjects(DoctorProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleStreamErrors(OperationType.LIST, "doctors", uid)
        )
    }

    fun observeOwnDoctorProfile(uid: String): Flow<DoctorProfile?> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeOwnDoctorProfile(uid))
            return@flow
        }
        emitAll(
            db.collection("doctors").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(DoctorProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .handleStreamErrors(OperationType.GET, "doctors/$uid", uid)
        )
    }

    fun observeAllDoctorsAdmin(): Flow<List<DoctorProfile>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeAllDoctorsAdmin())
            return@flow
        }
        val uid = requireUserId()
        emitAll(
            db.collection("doctors")
                .snapshots()
                .map { snap -> snap.toObjects(DoctorProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleStreamErrors(OperationType.LIST, "doctors", uid)
        )
    }

    suspend fun verifyDoctor(doctorId: String, approved: Boolean): Result<Unit> {
        if (useSupabase) return supabase!!.verifyDoctor(doctorId, approved)
        return try {
            requireUserId()
            val status = if (approved) "verified" else "rejected"
            db.collection("doctors").document(doctorId).update(
                mapOf(
                    "verificationStatus" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "doctors/$doctorId")
            Result.failure(e)
        }
    }

    suspend fun adminSeedOfficialDoctors(): Result<Unit> {
        if (useSupabase) return supabase!!.adminSeedOfficialDoctors()
        return try {
            requireUserId()
            val samples = listOf(
                mapOf(
                    "doctorId" to "sample_dr_mensah",
                    "fullName" to "Dr. Kwame Mensah",
                    "specialty" to "General Practitioner",
                    "qualifications" to "MBChB, University of Ghana Medical School",
                    "regNumber" to "MDC-GH-10482",
                    "contactNumber" to "+233 24 123 4567",
                    "bio" to "General practitioner with 12 years of community primary care experience in Accra.",
                    "availability" to "Mon–Fri · 8:00 AM – 4:00 PM",
                    "verificationStatus" to "verified",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                mapOf(
                    "doctorId" to "sample_dr_owusu",
                    "fullName" to "Dr. Akosua Owusu",
                    "specialty" to "Pediatrician",
                    "qualifications" to "MD, FWACP (Paediatrics)",
                    "regNumber" to "MDC-GH-11904",
                    "contactNumber" to "+233 20 987 6543",
                    "bio" to "Pediatrician focusing on child nutrition, immunizations, and preventive family guidance.",
                    "availability" to "Mon–Sat · 9:00 AM – 3:00 PM",
                    "verificationStatus" to "verified",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                mapOf(
                    "doctorId" to "sample_dr_annan",
                    "fullName" to "Dr. Kofi Boateng",
                    "specialty" to "Cardiologist",
                    "qualifications" to "MBChB, MRCP (UK)",
                    "regNumber" to "MDC-GH-09321",
                    "contactNumber" to "+233 27 555 0192",
                    "bio" to "Consultant cardiologist specializing in hypertension management and preventive heart wellness.",
                    "availability" to "Tue–Fri · 10:00 AM – 5:00 PM",
                    "verificationStatus" to "verified",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            for (doc in samples) {
                val id = doc["doctorId"] as String
                val docRef = db.collection("doctors").document(id)
                if (!docRef.get().await().exists()) {
                    docRef.set(doc).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "doctors")
            Result.failure(e)
        }
    }

    // --- Medications ---
    fun observeMedications(userId: String): Flow<List<MedicationRecord>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeMedications(userId))
            return@flow
        }
        emitAll(
            db.collection("users").document(userId).collection("medications")
                .snapshots()
                .map { snap -> snap.toObjects(MedicationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleStreamErrors(OperationType.LIST, "users/$userId/medications", userId)
        )
    }

    suspend fun addMedication(
        name: String,
        dosage: String,
        scheduleTime: String,
        frequency: String,
        notes: String? = null
    ): Result<Unit> {
        if (useSupabase) return supabase!!.addMedication(name, dosage, scheduleTime, frequency, notes)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanName = name.trim().take(100)
        val cleanDosage = dosage.trim().take(60)
        val cleanTime = scheduleTime.trim().take(40)
        val cleanFreq = frequency.trim().take(60)
        if (cleanName.isBlank() || cleanDosage.isBlank() || cleanTime.isBlank() || cleanFreq.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter medication name, dosage, time, and frequency."))
        }
        val docRef = db.collection("users").document(uid).collection("medications").document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "dosage" to cleanDosage,
                "scheduleTime" to cleanTime,
                "frequency" to cleanFreq,
                "active" to true,
                "takenToday" to false,
                "notes" to notes?.trim()?.take(250)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleMedicationTaken(medId: String, takenToday: Boolean): Result<Unit> {
        if (useSupabase) return supabase!!.toggleMedicationTaken(medId, takenToday)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid/medications/$medId"
        return try {
            db.collection("users").document(uid).collection("medications").document(medId).update(
                mapOf(
                    "takenToday" to takenToday,
                    "lastTakenDate" to if (takenToday) todayDateString() else "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMedication(medId: String): Result<Unit> {
        if (useSupabase) return supabase!!.deleteMedication(medId)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid/medications/$medId"
        return try {
            db.collection("users").document(uid).collection("medications").document(medId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Vitals ---
    fun observeVitals(userId: String): Flow<List<VitalRecord>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeVitals(userId))
            return@flow
        }
        emitAll(
            db.collection("users").document(userId).collection("vitals")
                .snapshots()
                .map { snap ->
                    snap.toObjects(VitalRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamErrors(OperationType.LIST, "users/$userId/vitals", userId)
        )
    }

    suspend fun addVital(
        type: String,
        value: String,
        unit: String,
        status: String,
        notes: String? = null
    ): Result<Unit> {
        if (useSupabase) return supabase!!.addVital(type, value, unit, status, notes)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanVal = value.trim().take(30)
        val cleanUnit = unit.trim().take(20)
        if (cleanVal.isBlank() || cleanUnit.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter a vital reading value."))
        }
        val docRef = db.collection("users").document(uid).collection("vitals").document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "type" to type,
                "value" to cleanVal,
                "unit" to cleanUnit,
                "status" to status,
                "notes" to notes?.trim()?.take(250)?.takeIf { it.isNotBlank() },
                "recordedAtLabel" to nowDateTimeLabel(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteVital(vitalId: String): Result<Unit> {
        if (useSupabase) return supabase!!.deleteVital(vitalId)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid/vitals/$vitalId"
        return try {
            db.collection("users").document(uid).collection("vitals").document(vitalId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Medical Reports ---
    fun observeReports(userId: String): Flow<List<MedicalReportRecord>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeReports(userId))
            return@flow
        }
        emitAll(
            db.collection("users").document(userId).collection("reports")
                .snapshots()
                .map { snap ->
                    snap.toObjects(MedicalReportRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamErrors(OperationType.LIST, "users/$userId/reports", userId)
        )
    }

    suspend fun saveAnalyzedReport(
        sourceType: String,
        result: AnalyzedReportResult
    ): Result<Unit> {
        if (useSupabase) return supabase!!.saveAnalyzedReport(sourceType, result)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val docRef = db.collection("users").document(uid).collection("reports").document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "title" to result.title.take(120),
                "reportDate" to todayDateString(),
                "sourceType" to sourceType,
                "summary" to result.summary.take(2000),
                "keyFindings" to result.keyFindings.take(20),
                "abnormalFindings" to result.abnormalFindings.take(20),
                "questionsForDoctor" to result.questionsForDoctor.take(10),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteReport(reportId: String): Result<Unit> {
        if (useSupabase) return supabase!!.deleteReport(reportId)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid/reports/$reportId"
        return try {
            db.collection("users").document(uid).collection("reports").document(reportId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Premium Pass & Transactions ---
    fun observeTransactions(userId: String): Flow<List<TransactionRecord>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeTransactions(userId))
            return@flow
        }
        emitAll(
            db.collection("users").document(userId).collection("transactions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(TransactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamErrors(OperationType.LIST, "users/$userId/transactions", userId)
        )
    }

    suspend fun activateAccessPass(paymentMethod: String): Result<Unit> {
        if (useSupabase) return supabase!!.activateAccessPass(paymentMethod)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val txRef = db.collection("users").document(uid).collection("transactions").document()
        return try {
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 30) }
            val expiresAt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.time)
            val reference = "AD-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
            val txPayload = mapOf(
                "userId" to uid,
                "reference" to reference,
                "amountMinor" to 2500L,
                "currency" to "GHS",
                "planName" to "30-Day Doctor Access Pass",
                "paymentMethod" to paymentMethod.take(40),
                "status" to "success",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            txRef.set(txPayload).await()
            db.collection("users").document(uid).update(
                mapOf(
                    "premiumActive" to true,
                    "premiumExpiresAt" to expiresAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, txRef.path)
            Result.failure(e)
        }
    }

    // --- Care Requests & Consented Shared Profile ---
    fun observePatientCareRequests(patientId: String): Flow<List<CareRequest>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observePatientCareRequests(patientId))
            return@flow
        }
        emitAll(
            db.collection("careRequests")
                .whereEqualTo("patientId", patientId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CareRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamErrors(OperationType.LIST, "careRequests", patientId)
        )
    }

    fun observeDoctorCareRequests(doctorId: String): Flow<List<CareRequest>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeDoctorCareRequests(doctorId))
            return@flow
        }
        emitAll(
            db.collection("careRequests")
                .whereEqualTo("doctorId", doctorId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CareRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamErrors(OperationType.LIST, "careRequests", doctorId)
        )
    }

    suspend fun sendCareRequest(
        patient: UserProfile,
        doctor: DoctorProfile,
        message: String,
        shareHealthProfile: Boolean,
        vitalsSummary: String,
        medicationsSummary: String
    ): Result<Unit> {
        if (useSupabase) {
            return supabase!!.sendCareRequest(patient, doctor, message, shareHealthProfile, vitalsSummary, medicationsSummary)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanMsg = message.trim().take(1000)
        if (cleanMsg.isBlank()) return Result.failure(IllegalArgumentException("Message cannot be empty."))
        val reqRef = db.collection("careRequests").document()
        return try {
            val payload = mapOf(
                "patientId" to uid,
                "patientName" to patient.name.take(80),
                "patientEmail" to patient.email.take(160),
                "doctorId" to doctor.doctorId,
                "doctorName" to doctor.fullName.take(80),
                "specialty" to doctor.specialty.take(80),
                "contactNumber" to doctor.contactNumber.take(40),
                "message" to cleanMsg,
                "shareHealthProfile" to shareHealthProfile,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            reqRef.set(payload).await()

            if (shareHealthProfile) {
                val profileId = "${uid}_${doctor.doctorId}"
                val sharedDocRef = db.collection("sharedProfiles").document(profileId)
                val existingShared = sharedDocRef.get().await()
                if (!existingShared.exists()) {
                    val sharedPayload = mapOf(
                        "patientId" to uid,
                        "patientName" to patient.name.take(80),
                        "doctorId" to doctor.doctorId,
                        "memberUids" to listOf(uid, doctor.doctorId),
                        "allergies" to patient.allergies.take(20),
                        "existingConditions" to patient.existingConditions.take(20),
                        "vitalsSummary" to vitalsSummary.take(1000),
                        "medicationsSummary" to medicationsSummary.take(1000),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    sharedDocRef.set(sharedPayload).await()
                } else {
                    sharedDocRef.update(
                        mapOf(
                            "patientName" to patient.name.take(80),
                            "allergies" to patient.allergies.take(20),
                            "existingConditions" to patient.existingConditions.take(20),
                            "vitalsSummary" to vitalsSummary.take(1000),
                            "medicationsSummary" to medicationsSummary.take(1000),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, reqRef.path)
            Result.failure(e)
        }
    }

    suspend fun replyCareRequest(
        request: CareRequest,
        replyText: String,
        acceptConnection: Boolean = true
    ): Result<Unit> {
        if (useSupabase) return supabase!!.replyCareRequest(request, replyText, acceptConnection)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanReply = replyText.trim().take(1000)
        if (cleanReply.isBlank()) return Result.failure(IllegalArgumentException("Reply cannot be empty."))
        val status = if (acceptConnection) "connected" else "declined"
        val reqPath = "careRequests/${request.id}"
        return try {
            db.collection("careRequests").document(request.id).update(
                mapOf(
                    "doctorReply" to cleanReply,
                    "status" to status,
                    "repliedAtLabel" to nowDateTimeLabel(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (acceptConnection) {
                val convId = "${request.patientId}_${uid}"
                val convDoc = db.collection("conversations").document(convId)
                val existingConv = convDoc.get().await()
                if (!existingConv.exists()) {
                    convDoc.set(
                        mapOf(
                            "patientId" to request.patientId,
                            "patientName" to request.patientName.take(80),
                            "doctorId" to uid,
                            "doctorName" to request.doctorName.take(80),
                            "specialty" to request.specialty.take(80),
                            "doctorPhone" to request.contactNumber.take(40),
                            "memberUids" to listOf(request.patientId, uid),
                            "lastMessage" to cleanReply.take(1000),
                            "lastMessageAtLabel" to nowTimeLabel(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    convDoc.update(
                        mapOf(
                            "lastMessage" to cleanReply.take(1000),
                            "lastMessageAtLabel" to nowTimeLabel(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                convDoc.collection("messages").document().set(
                    mapOf(
                        "senderId" to uid,
                        "senderName" to request.doctorName.take(80),
                        "memberUids" to listOf(request.patientId, uid),
                        "text" to cleanReply,
                        "sentAtLabel" to nowTimeLabel(),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, reqPath)
            Result.failure(e)
        }
    }

    fun observeSharedProfilesForDoctor(doctorId: String): Flow<List<SharedHealthProfile>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeSharedProfilesForDoctor(doctorId))
            return@flow
        }
        emitAll(
            db.collection("sharedProfiles")
                .whereArrayContains("memberUids", doctorId)
                .snapshots()
                .map { snap -> snap.toObjects(SharedHealthProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleStreamErrors(OperationType.LIST, "sharedProfiles", doctorId)
        )
    }

    // --- Appointments ---
    fun observePatientAppointments(patientId: String): Flow<List<AppointmentRecord>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observePatientAppointments(patientId))
            return@flow
        }
        emitAll(
            db.collection("appointments")
                .whereEqualTo("patientId", patientId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppointmentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamErrors(OperationType.LIST, "appointments", patientId)
        )
    }

    fun observeDoctorAppointments(doctorId: String): Flow<List<AppointmentRecord>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeDoctorAppointments(doctorId))
            return@flow
        }
        emitAll(
            db.collection("appointments")
                .whereEqualTo("doctorId", doctorId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppointmentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamErrors(OperationType.LIST, "appointments", doctorId)
        )
    }

    suspend fun bookAppointment(
        patient: UserProfile,
        doctor: DoctorProfile,
        date: String,
        time: String,
        reason: String,
        consultationType: String
    ): Result<Unit> {
        if (useSupabase) return supabase!!.bookAppointment(patient, doctor, date, time, reason, consultationType)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanReason = reason.trim().take(500)
        if (date.isBlank() || time.isBlank() || cleanReason.isBlank()) {
            return Result.failure(IllegalArgumentException("Please select date, time, and reason for visit."))
        }
        val docRef = db.collection("appointments").document()
        return try {
            val payload = mapOf(
                "patientId" to uid,
                "patientName" to patient.name.take(80),
                "doctorId" to doctor.doctorId,
                "doctorName" to doctor.fullName.take(80),
                "specialty" to doctor.specialty.take(80),
                "date" to date.take(30),
                "time" to time.take(30),
                "reason" to cleanReason,
                "consultationType" to consultationType,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateAppointmentStatus(
        appointmentId: String,
        newStatus: String,
        doctorNotes: String? = null
    ): Result<Unit> {
        if (useSupabase) return supabase!!.updateAppointmentStatus(appointmentId, newStatus, doctorNotes)
        requireUserId()
        val path = "appointments/$appointmentId"
        return try {
            val updateMap = mutableMapOf<String, Any>(
                "status" to newStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (doctorNotes != null && newStatus != "cancelled") {
                updateMap["doctorNotes"] = doctorNotes.trim().take(500)
            }
            db.collection("appointments").document(appointmentId).update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Conversations & Messaging ---
    fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeConversations(userId))
            return@flow
        }
        emitAll(
            db.collection("conversations")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .handleStreamErrors(OperationType.LIST, "conversations", userId)
        )
    }

    fun observeMessages(conversationId: String): Flow<List<ChatThreadMessage>> = flow {
        if (useSupabase) {
            emitAll(supabase!!.observeMessages(conversationId))
            return@flow
        }
        val uid = requireUserId()
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatThreadMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .handleStreamErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun openOrCreateConversation(
        patientId: String,
        patientName: String,
        doctor: DoctorProfile
    ): Result<String> {
        if (useSupabase) return supabase!!.openOrCreateConversation(patientId, patientName, doctor)
        requireUserId()
        val convId = "${patientId}_${doctor.doctorId}"
        val convRef = db.collection("conversations").document(convId)
        return try {
            val snap = convRef.get().await()
            if (!snap.exists()) {
                convRef.set(
                    mapOf(
                        "patientId" to patientId,
                        "patientName" to patientName.take(80),
                        "doctorId" to doctor.doctorId,
                        "doctorName" to doctor.fullName.take(80),
                        "specialty" to doctor.specialty.take(80),
                        "doctorPhone" to doctor.contactNumber.take(40),
                        "memberUids" to listOf(patientId, doctor.doctorId),
                        "lastMessage" to "Care conversation started",
                        "lastMessageAtLabel" to nowTimeLabel(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendChatMessage(
        conversation: Conversation,
        senderName: String,
        text: String
    ): Result<Unit> {
        if (useSupabase) return supabase!!.sendChatMessage(conversation, senderName, text)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanText = text.trim().take(2000)
        if (cleanText.isBlank()) return Result.failure(IllegalArgumentException("Message cannot be blank."))
        val convRef = db.collection("conversations").document(conversation.id)
        val msgRef = convRef.collection("messages").document()
        return try {
            val timeLabel = nowTimeLabel()
            msgRef.set(
                mapOf(
                    "senderId" to uid,
                    "senderName" to senderName.take(80),
                    "memberUids" to conversation.memberUids,
                    "text" to cleanText,
                    "sentAtLabel" to timeLabel,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            convRef.update(
                mapOf(
                    "lastMessage" to cleanText.take(1000),
                    "lastMessageAtLabel" to timeLabel,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    // --- Curated Public Health Directory ---
    val healthResources = listOf(
        HealthResource(
            title = "World Health Organization",
            description = "International public-health guidance, fact sheets, and disease prevention topics.",
            url = "https://www.who.int/",
            tag = "GLOBAL HEALTH"
        ),
        HealthResource(
            title = "Ghana Health Service",
            description = "Official health information, public-health updates, and national clinical directories.",
            url = "https://www.ghs.gov.gh/",
            tag = "GHANA"
        ),
        HealthResource(
            title = "Ghana FDA",
            description = "Official food, medicine, and safety alerts from Ghana's Food and Drugs Authority.",
            url = "https://fdaghana.gov.gh/",
            tag = "MEDICINE SAFETY"
        ),
        HealthResource(
            title = "UNICEF Health",
            description = "Maternal, newborn, and child wellness guidance for families.",
            url = "https://www.unicef.org/health",
            tag = "FAMILIES & CHILDREN"
        )
    )

    val facilities = listOf(
        HealthcareFacility(1, "Korle Bu Teaching Hospital", "Hospital", "Guggisberg Ave, Korle Bu", "Accra", "+233 30 266 5401", "Open 24 Hours"),
        HealthcareFacility(2, "Greater Accra Regional Hospital (Ridge)", "Hospital", "Castle Rd, North Ridge", "Accra", "+233 30 222 8373", "Open 24 Hours"),
        HealthcareFacility(3, "Komfo Anokye Teaching Hospital", "Hospital", "Okomfo Anokye Rd, Bantama", "Kumasi", "+233 32 202 2301", "Open 24 Hours"),
        HealthcareFacility(4, "Tamale Teaching Hospital", "Hospital", "Eastern Corridor Rd", "Tamale", "+233 37 202 2454", "Open 24 Hours"),
        HealthcareFacility(5, "University of Ghana Hospital (Legon)", "Clinic", "Legon Campus", "Accra", "+233 30 251 3222", "Open 24 Hours"),
        HealthcareFacility(6, "Nyaho Medical Centre", "Clinic", "35 Kofi Annan St, Airport Residential", "Accra", "+233 30 708 6490", "Open 24 Hours"),
        HealthcareFacility(7, "Ernest Chemists Pharmacy", "Pharmacy", "Oxford St, Osu", "Accra", "+233 30 277 3920", "8:00 AM – 10:00 PM"),
        HealthcareFacility(8, "M&G Pharmaceuticals Pharmacy", "Pharmacy", "Adum High St", "Kumasi", "+233 32 202 4890", "8:00 AM – 9:00 PM")
    )
}
