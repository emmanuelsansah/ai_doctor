package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.*
import com.example.supabase.SupabaseConfig
import com.example.supabase.SupabaseSessionManager
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class SupabaseDataSource(private val context: Context) {

    private companion object {
        const val TAG = "SupabaseDataSource"
        val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        const val POLL_INTERVAL_MS = 10_000L
    }

    private val changeSignals = MutableSharedFlow<String>(extraBufferCapacity = 32)

    private fun notifyTableChanged(table: String) {
        changeSignals.tryEmit(table)
    }

    private fun todayDateString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    private fun nowTimeLabel(): String =
        SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault()).format(Date())

    private fun nowDateTimeLabel(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())

    private suspend fun requireAuthHeader(): Pair<String, String> {
        val token = SupabaseSessionManager.getValidAccessToken(context)
            ?: throw IllegalStateException("Supabase session expired. Please sign in again.")
        val uid = SupabaseSessionManager.currentUserId(context)
            ?: throw IllegalStateException("Supabase user ID unavailable.")
        return token to uid
    }

    private suspend fun executeGetArray(url: HttpUrl): JSONArray = withContext(Dispatchers.IO) {
        val (token, _) = requireAuthHeader()
        val req = Request.Builder()
            .url(url)
            .get()
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $token")
            .build()
        SupabaseSessionManager.httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(SupabaseSessionManager.parseSupabaseError(body, "Database read failed (${resp.code})"))
            }
            if (body.isBlank()) JSONArray() else JSONArray(body)
        }
    }

    private suspend fun executePost(
        url: HttpUrl,
        jsonBody: JSONObject,
        prefer: String = "return=representation"
    ): JSONArray = withContext(Dispatchers.IO) {
        val (token, _) = requireAuthHeader()
        val req = Request.Builder()
            .url(url)
            .post(jsonBody.toString().toRequestBody(JSON_MEDIA))
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .header("Prefer", prefer)
            .build()
        SupabaseSessionManager.httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(SupabaseSessionManager.parseSupabaseError(body, "Database insert failed (${resp.code})"))
            }
            if (body.isBlank()) JSONArray() else JSONArray(body)
        }
    }

    private suspend fun executePatch(url: HttpUrl, jsonBody: JSONObject): Unit = withContext(Dispatchers.IO) {
        val (token, _) = requireAuthHeader()
        val req = Request.Builder()
            .url(url)
            .patch(jsonBody.toString().toRequestBody(JSON_MEDIA))
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .header("Prefer", "return=minimal")
            .build()
        SupabaseSessionManager.httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(SupabaseSessionManager.parseSupabaseError(body, "Database update failed (${resp.code})"))
            }
        }
    }

    private suspend fun executeDelete(url: HttpUrl): Unit = withContext(Dispatchers.IO) {
        val (token, _) = requireAuthHeader()
        val req = Request.Builder()
            .url(url)
            .delete()
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $token")
            .build()
        SupabaseSessionManager.httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(SupabaseSessionManager.parseSupabaseError(body, "Database delete failed (${resp.code})"))
            }
        }
    }

    private fun <T> reactiveTableFlow(
        table: String,
        fetcher: suspend () -> T
    ): Flow<T> = channelFlow {
        suspend fun refresh() {
            try {
                send(fetcher())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Supabase fetch error for $table", e)
                throw e
            }
        }
        refresh()
        val signalJob = launch {
            changeSignals.collect { changed ->
                if (changed == table || changed == "*") {
                    refresh()
                }
            }
        }
        val pollJob = launch {
            while (isActive) {
                delay(POLL_INTERVAL_MS)
                try {
                    send(fetcher())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Background poll failed for $table", e)
                }
            }
        }
        signalJob.join()
        pollJob.cancel()
    }

    // --- User Profile ---
    fun observeUserProfile(userId: String): Flow<UserProfile?> = reactiveTableFlow("users") {
        val url = SupabaseSessionManager.buildRestUrl("users") {
            addQueryParameter("user_id", "eq.$userId")
            addQueryParameter("limit", "1")
        }
        val arr = executeGetArray(url)
        if (arr.length() == 0) null else parseUserProfile(arr.getJSONObject(0))
    }

    suspend fun createUserProfile(
        name: String,
        role: String,
        specialty: String?,
        qualifications: String?,
        regNumber: String?,
        contactNumber: String?,
        bio: String?,
        availability: String?,
        allergies: List<String>,
        existingConditions: List<String>
    ): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val email = SupabaseSessionManager.getSession(context)?.email
            ?: throw IllegalStateException("Google email unavailable.")
        val cleanRole = if (role == "doctor") "doctor" else "patient"
        val cleanName = name.trim().take(80).ifBlank { email.substringBefore("@").take(40) }

        val userObj = JSONObject()
            .put("user_id", uid)
            .put("name", cleanName)
            .put("email", email.take(160))
            .put("role", cleanRole)
            .put("country_code", "GH")
            .put("premium_active", false)
            .put("allergies", JSONArray(allergies.take(20)))
            .put("existing_conditions", JSONArray(existingConditions.take(20)))
        specialty?.trim()?.take(80)?.takeIf { it.isNotBlank() }?.let { userObj.put("specialty", it) }
        qualifications?.trim()?.take(160)?.takeIf { it.isNotBlank() }?.let { userObj.put("qualifications", it) }
        regNumber?.trim()?.take(64)?.takeIf { it.isNotBlank() }?.let { userObj.put("reg_number", it) }
        contactNumber?.trim()?.take(40)?.takeIf { it.isNotBlank() }?.let { userObj.put("contact_number", it) }
        bio?.trim()?.take(500)?.takeIf { it.isNotBlank() }?.let { userObj.put("bio", it) }

        val userUrl = SupabaseSessionManager.buildRestUrl("users") {
            addQueryParameter("on_conflict", "user_id")
        }
        executePost(userUrl, userObj, prefer = "resolution=merge-duplicates,return=minimal")
        notifyTableChanged("users")

        if (cleanRole == "doctor") {
            val docObj = JSONObject()
                .put("doctor_id", uid)
                .put("full_name", cleanName)
                .put("specialty", specialty?.trim()?.take(80)?.ifBlank { "General Practitioner" } ?: "General Practitioner")
                .put("qualifications", qualifications?.trim()?.take(160)?.ifBlank { "MBChB" } ?: "MBChB")
                .put("contact_number", contactNumber?.trim()?.take(40)?.ifBlank { "+233 00 000 0000" } ?: "+233 00 000 0000")
                .put("availability", availability?.trim()?.take(120)?.ifBlank { "Mon–Fri, 9:00 AM – 5:00 PM" } ?: "Mon–Fri, 9:00 AM – 5:00 PM")
                .put("verification_status", "pending")
            regNumber?.trim()?.take(64)?.takeIf { it.isNotBlank() }?.let { docObj.put("reg_number", it) }
            bio?.trim()?.take(500)?.takeIf { it.isNotBlank() }?.let { docObj.put("bio", it) }

            val docUrl = SupabaseSessionManager.buildRestUrl("doctors") {
                addQueryParameter("on_conflict", "doctor_id")
            }
            executePost(docUrl, docObj, prefer = "resolution=ignore-duplicates,return=minimal")
            notifyTableChanged("doctors")
        }
    }

    suspend fun updatePatientMedicalInfo(
        name: String,
        allergies: List<String>,
        existingConditions: List<String>
    ): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val cleanName = name.trim().take(80).ifBlank { throw IllegalArgumentException("Name cannot be empty.") }
        val url = SupabaseSessionManager.buildRestUrl("users") {
            addQueryParameter("user_id", "eq.$uid")
        }
        val body = JSONObject()
            .put("name", cleanName)
            .put("allergies", JSONArray(allergies.map { it.trim() }.filter { it.isNotBlank() }.take(20)))
            .put("existing_conditions", JSONArray(existingConditions.map { it.trim() }.filter { it.isNotBlank() }.take(20)))
        executePatch(url, body)
        notifyTableChanged("users")
    }

    suspend fun updateDoctorProfile(
        fullName: String,
        specialty: String,
        qualifications: String,
        contactNumber: String,
        bio: String,
        availability: String
    ): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val cleanName = fullName.trim().take(80)
        val cleanSpec = specialty.trim().take(80)
        val cleanQual = qualifications.trim().take(160)
        val cleanPhone = contactNumber.trim().take(40)
        val cleanBio = bio.trim().take(500)
        val cleanAvail = availability.trim().take(120)
        require(cleanName.length >= 2 && cleanSpec.length >= 2 && cleanQual.length >= 2 && cleanPhone.length >= 4) {
            "Please enter valid name, specialty, qualifications, and phone number."
        }
        executePatch(
            SupabaseSessionManager.buildRestUrl("users") { addQueryParameter("user_id", "eq.$uid") },
            JSONObject()
                .put("name", cleanName)
                .put("specialty", cleanSpec)
                .put("qualifications", cleanQual)
                .put("contact_number", cleanPhone)
                .put("bio", cleanBio)
        )
        executePatch(
            SupabaseSessionManager.buildRestUrl("doctors") { addQueryParameter("doctor_id", "eq.$uid") },
            JSONObject()
                .put("full_name", cleanName)
                .put("specialty", cleanSpec)
                .put("qualifications", cleanQual)
                .put("contact_number", cleanPhone)
                .put("bio", cleanBio)
                .put("availability", cleanAvail)
        )
        notifyTableChanged("users")
        notifyTableChanged("doctors")
    }

    // --- Doctors ---
    fun observeVerifiedDoctors(): Flow<List<DoctorProfile>> = reactiveTableFlow("doctors") {
        val url = SupabaseSessionManager.buildRestUrl("doctors") {
            addQueryParameter("verification_status", "eq.verified")
            addQueryParameter("order", "full_name.asc")
        }
        parseList(executeGetArray(url), ::parseDoctorProfile)
    }

    fun observeOwnDoctorProfile(uid: String): Flow<DoctorProfile?> = reactiveTableFlow("doctors") {
        val url = SupabaseSessionManager.buildRestUrl("doctors") {
            addQueryParameter("doctor_id", "eq.$uid")
            addQueryParameter("limit", "1")
        }
        val arr = executeGetArray(url)
        if (arr.length() == 0) null else parseDoctorProfile(arr.getJSONObject(0))
    }

    fun observeAllDoctorsAdmin(): Flow<List<DoctorProfile>> = reactiveTableFlow("doctors") {
        val url = SupabaseSessionManager.buildRestUrl("doctors") {
            addQueryParameter("order", "created_at.desc")
        }
        parseList(executeGetArray(url), ::parseDoctorProfile)
    }

    suspend fun verifyDoctor(doctorId: String, approved: Boolean): Result<Unit> = runSafe {
        val url = SupabaseSessionManager.buildRestUrl("doctors") {
            addQueryParameter("doctor_id", "eq.$doctorId")
        }
        executePatch(url, JSONObject().put("verification_status", if (approved) "verified" else "rejected"))
        notifyTableChanged("doctors")
    }

    suspend fun adminSeedOfficialDoctors(): Result<Unit> = runSafe {
        val samples = listOf(
            JSONObject()
                .put("doctor_id", "sample_dr_mensah")
                .put("full_name", "Dr. Kwame Mensah")
                .put("specialty", "General Practitioner")
                .put("qualifications", "MBChB, University of Ghana Medical School")
                .put("reg_number", "MDC-GH-10482")
                .put("contact_number", "+233 24 123 4567")
                .put("bio", "General practitioner with 12 years of community primary care experience in Accra.")
                .put("availability", "Mon–Fri · 8:00 AM – 4:00 PM")
                .put("verification_status", "verified"),
            JSONObject()
                .put("doctor_id", "sample_dr_owusu")
                .put("full_name", "Dr. Akosua Owusu")
                .put("specialty", "Pediatrician")
                .put("qualifications", "MD, FWACP (Paediatrics)")
                .put("reg_number", "MDC-GH-11904")
                .put("contact_number", "+233 20 987 6543")
                .put("bio", "Pediatrician focusing on child nutrition, immunizations, and preventive family guidance.")
                .put("availability", "Mon–Sat · 9:00 AM – 3:00 PM")
                .put("verification_status", "verified"),
            JSONObject()
                .put("doctor_id", "sample_dr_annan")
                .put("full_name", "Dr. Kofi Boateng")
                .put("specialty", "Cardiologist")
                .put("qualifications", "MBChB, MRCP (UK)")
                .put("reg_number", "MDC-GH-09321")
                .put("contact_number", "+233 27 555 0192")
                .put("bio", "Consultant cardiologist specializing in hypertension management and preventive heart wellness.")
                .put("availability", "Tue–Fri · 10:00 AM – 5:00 PM")
                .put("verification_status", "verified")
        )
        val url = SupabaseSessionManager.buildRestUrl("doctors") {
            addQueryParameter("on_conflict", "doctor_id")
        }
        samples.forEach { sample ->
            executePost(url, sample, prefer = "resolution=ignore-duplicates,return=minimal")
        }
        notifyTableChanged("doctors")
    }

    // --- Medications ---
    fun observeMedications(userId: String): Flow<List<MedicationRecord>> = reactiveTableFlow("medications") {
        val url = SupabaseSessionManager.buildRestUrl("medications") {
            addQueryParameter("user_id", "eq.$userId")
            addQueryParameter("order", "created_at.desc")
        }
        parseList(executeGetArray(url), ::parseMedication)
    }

    suspend fun addMedication(
        name: String,
        dosage: String,
        scheduleTime: String,
        frequency: String,
        notes: String?
    ): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val cleanName = name.trim().take(100)
        val cleanDosage = dosage.trim().take(60)
        val cleanTime = scheduleTime.trim().take(40)
        val cleanFreq = frequency.trim().take(60)
        require(cleanName.isNotBlank() && cleanDosage.isNotBlank() && cleanTime.isNotBlank() && cleanFreq.isNotBlank()) {
            "Please enter medication name, dosage, time, and frequency."
        }
        val body = JSONObject()
            .put("user_id", uid)
            .put("name", cleanName)
            .put("dosage", cleanDosage)
            .put("schedule_time", cleanTime)
            .put("frequency", cleanFreq)
            .put("active", true)
            .put("taken_today", false)
        notes?.trim()?.take(250)?.takeIf { it.isNotBlank() }?.let { body.put("notes", it) }

        executePost(SupabaseSessionManager.buildRestUrl("medications"), body)
        notifyTableChanged("medications")
    }

    suspend fun toggleMedicationTaken(medId: String, takenToday: Boolean): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val url = SupabaseSessionManager.buildRestUrl("medications") {
            addQueryParameter("id", "eq.$medId")
            addQueryParameter("user_id", "eq.$uid")
        }
        executePatch(
            url,
            JSONObject()
                .put("taken_today", takenToday)
                .put("last_taken_date", if (takenToday) todayDateString() else "")
        )
        notifyTableChanged("medications")
    }

    suspend fun deleteMedication(medId: String): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val url = SupabaseSessionManager.buildRestUrl("medications") {
            addQueryParameter("id", "eq.$medId")
            addQueryParameter("user_id", "eq.$uid")
        }
        executeDelete(url)
        notifyTableChanged("medications")
    }

    // --- Vitals ---
    fun observeVitals(userId: String): Flow<List<VitalRecord>> = reactiveTableFlow("vitals") {
        val url = SupabaseSessionManager.buildRestUrl("vitals") {
            addQueryParameter("user_id", "eq.$userId")
            addQueryParameter("order", "created_at.desc")
        }
        parseList(executeGetArray(url), ::parseVital)
    }

    suspend fun addVital(
        type: String,
        value: String,
        unit: String,
        status: String,
        notes: String?
    ): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val cleanVal = value.trim().take(30)
        val cleanUnit = unit.trim().take(20)
        require(cleanVal.isNotBlank() && cleanUnit.isNotBlank()) { "Please enter a vital reading value." }
        val body = JSONObject()
            .put("user_id", uid)
            .put("type", type)
            .put("value", cleanVal)
            .put("unit", cleanUnit)
            .put("status", status)
            .put("recorded_at_label", nowDateTimeLabel())
        notes?.trim()?.take(250)?.takeIf { it.isNotBlank() }?.let { body.put("notes", it) }

        executePost(SupabaseSessionManager.buildRestUrl("vitals"), body)
        notifyTableChanged("vitals")
    }

    suspend fun deleteVital(vitalId: String): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val url = SupabaseSessionManager.buildRestUrl("vitals") {
            addQueryParameter("id", "eq.$vitalId")
            addQueryParameter("user_id", "eq.$uid")
        }
        executeDelete(url)
        notifyTableChanged("vitals")
    }

    // --- Reports ---
    fun observeReports(userId: String): Flow<List<MedicalReportRecord>> = reactiveTableFlow("reports") {
        val url = SupabaseSessionManager.buildRestUrl("reports") {
            addQueryParameter("user_id", "eq.$userId")
            addQueryParameter("order", "created_at.desc")
        }
        parseList(executeGetArray(url), ::parseReport)
    }

    suspend fun saveAnalyzedReport(sourceType: String, result: AnalyzedReportResult): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val body = JSONObject()
            .put("user_id", uid)
            .put("title", result.title.take(120))
            .put("report_date", todayDateString())
            .put("source_type", sourceType)
            .put("summary", result.summary.take(2000))
            .put("key_findings", JSONArray(result.keyFindings.take(20)))
            .put("abnormal_findings", JSONArray(result.abnormalFindings.take(20)))
            .put("questions_for_doctor", JSONArray(result.questionsForDoctor.take(10)))
        executePost(SupabaseSessionManager.buildRestUrl("reports"), body)
        notifyTableChanged("reports")
    }

    suspend fun deleteReport(reportId: String): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val url = SupabaseSessionManager.buildRestUrl("reports") {
            addQueryParameter("id", "eq.$reportId")
            addQueryParameter("user_id", "eq.$uid")
        }
        executeDelete(url)
        notifyTableChanged("reports")
    }

    // --- Transactions & Premium ---
    fun observeTransactions(userId: String): Flow<List<TransactionRecord>> = reactiveTableFlow("transactions") {
        val url = SupabaseSessionManager.buildRestUrl("transactions") {
            addQueryParameter("user_id", "eq.$userId")
            addQueryParameter("order", "created_at.desc")
        }
        parseList(executeGetArray(url), ::parseTransaction)
    }

    suspend fun activateAccessPass(paymentMethod: String): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 30) }
        val expiresAt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.time)
        val reference = "AD-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"

        val txBody = JSONObject()
            .put("user_id", uid)
            .put("reference", reference)
            .put("amount_minor", 2500L)
            .put("currency", "GHS")
            .put("plan_name", "30-Day Doctor Access Pass")
            .put("payment_method", paymentMethod.take(40))
            .put("status", "success")

        executePost(SupabaseSessionManager.buildRestUrl("transactions"), txBody)
        executePatch(
            SupabaseSessionManager.buildRestUrl("users") { addQueryParameter("user_id", "eq.$uid") },
            JSONObject().put("premium_active", true).put("premium_expires_at", expiresAt)
        )
        notifyTableChanged("transactions")
        notifyTableChanged("users")
    }

    // --- Care Requests & Shared Profiles ---
    fun observePatientCareRequests(patientId: String): Flow<List<CareRequest>> = reactiveTableFlow("care_requests") {
        val url = SupabaseSessionManager.buildRestUrl("care_requests") {
            addQueryParameter("patient_id", "eq.$patientId")
            addQueryParameter("order", "created_at.desc")
        }
        parseList(executeGetArray(url), ::parseCareRequest)
    }

    fun observeDoctorCareRequests(doctorId: String): Flow<List<CareRequest>> = reactiveTableFlow("care_requests") {
        val url = SupabaseSessionManager.buildRestUrl("care_requests") {
            addQueryParameter("doctor_id", "eq.$doctorId")
            addQueryParameter("order", "created_at.desc")
        }
        parseList(executeGetArray(url), ::parseCareRequest)
    }

    suspend fun sendCareRequest(
        patient: UserProfile,
        doctor: DoctorProfile,
        message: String,
        shareHealthProfile: Boolean,
        vitalsSummary: String,
        medicationsSummary: String
    ): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val cleanMsg = message.trim().take(1000)
        require(cleanMsg.isNotBlank()) { "Message cannot be empty." }

        val reqBody = JSONObject()
            .put("patient_id", uid)
            .put("patient_name", patient.name.take(80))
            .put("patient_email", patient.email.take(160))
            .put("doctor_id", doctor.doctorId)
            .put("doctor_name", doctor.fullName.take(80))
            .put("specialty", doctor.specialty.take(80))
            .put("contact_number", doctor.contactNumber.take(40))
            .put("message", cleanMsg)
            .put("share_health_profile", shareHealthProfile)
            .put("status", "pending")
        executePost(SupabaseSessionManager.buildRestUrl("care_requests"), reqBody)
        notifyTableChanged("care_requests")

        if (shareHealthProfile) {
            val profileId = "${uid}_${doctor.doctorId}"
            val sharedObj = JSONObject()
                .put("id", profileId)
                .put("patient_id", uid)
                .put("patient_name", patient.name.take(80))
                .put("doctor_id", doctor.doctorId)
                .put("member_uids", JSONArray(listOf(uid, doctor.doctorId)))
                .put("allergies", JSONArray(patient.allergies.take(20)))
                .put("existing_conditions", JSONArray(patient.existingConditions.take(20)))
                .put("vitals_summary", vitalsSummary.take(1000))
                .put("medications_summary", medicationsSummary.take(1000))
            val sharedUrl = SupabaseSessionManager.buildRestUrl("shared_profiles") {
                addQueryParameter("on_conflict", "id")
            }
            executePost(sharedUrl, sharedObj, prefer = "resolution=merge-duplicates,return=minimal")
            notifyTableChanged("shared_profiles")
        }
    }

    suspend fun replyCareRequest(
        request: CareRequest,
        replyText: String,
        acceptConnection: Boolean
    ): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val cleanReply = replyText.trim().take(1000)
        require(cleanReply.isNotBlank()) { "Reply cannot be empty." }
        val status = if (acceptConnection) "connected" else "declined"

        executePatch(
            SupabaseSessionManager.buildRestUrl("care_requests") { addQueryParameter("id", "eq.${request.id}") },
            JSONObject()
                .put("doctor_reply", cleanReply)
                .put("status", status)
                .put("replied_at_label", nowDateTimeLabel())
        )
        notifyTableChanged("care_requests")

        if (acceptConnection) {
            val convId = "${request.patientId}_${uid}"
            val members = JSONArray(listOf(request.patientId, uid))
            val convBody = JSONObject()
                .put("id", convId)
                .put("patient_id", request.patientId)
                .put("patient_name", request.patientName.take(80))
                .put("doctor_id", uid)
                .put("doctor_name", request.doctorName.take(80))
                .put("specialty", request.specialty.take(80))
                .put("doctor_phone", request.contactNumber.take(40))
                .put("member_uids", members)
                .put("last_message", cleanReply.take(1000))
                .put("last_message_at_label", nowTimeLabel())

            val convUrl = SupabaseSessionManager.buildRestUrl("conversations") {
                addQueryParameter("on_conflict", "id")
            }
            executePost(convUrl, convBody, prefer = "resolution=merge-duplicates,return=minimal")

            val msgBody = JSONObject()
                .put("conversation_id", convId)
                .put("sender_id", uid)
                .put("sender_name", request.doctorName.take(80))
                .put("member_uids", members)
                .put("text", cleanReply)
                .put("sent_at_label", nowTimeLabel())
            executePost(SupabaseSessionManager.buildRestUrl("chat_messages"), msgBody)
            notifyTableChanged("conversations")
            notifyTableChanged("chat_messages")
        }
    }

    fun observeSharedProfilesForDoctor(doctorId: String): Flow<List<SharedHealthProfile>> = reactiveTableFlow("shared_profiles") {
        val url = SupabaseSessionManager.buildRestUrl("shared_profiles") {
            addQueryParameter("member_uids", "cs.{$doctorId}")
        }
        parseList(executeGetArray(url), ::parseSharedProfile)
    }

    // --- Appointments ---
    fun observePatientAppointments(patientId: String): Flow<List<AppointmentRecord>> = reactiveTableFlow("appointments") {
        val url = SupabaseSessionManager.buildRestUrl("appointments") {
            addQueryParameter("patient_id", "eq.$patientId")
            addQueryParameter("order", "created_at.desc")
        }
        parseList(executeGetArray(url), ::parseAppointment)
    }

    fun observeDoctorAppointments(doctorId: String): Flow<List<AppointmentRecord>> = reactiveTableFlow("appointments") {
        val url = SupabaseSessionManager.buildRestUrl("appointments") {
            addQueryParameter("doctor_id", "eq.$doctorId")
            addQueryParameter("order", "created_at.desc")
        }
        parseList(executeGetArray(url), ::parseAppointment)
    }

    suspend fun bookAppointment(
        patient: UserProfile,
        doctor: DoctorProfile,
        date: String,
        time: String,
        reason: String,
        consultationType: String
    ): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val cleanReason = reason.trim().take(500)
        require(date.isNotBlank() && time.isNotBlank() && cleanReason.isNotBlank()) {
            "Please select date, time, and reason for visit."
        }
        val body = JSONObject()
            .put("patient_id", uid)
            .put("patient_name", patient.name.take(80))
            .put("doctor_id", doctor.doctorId)
            .put("doctor_name", doctor.fullName.take(80))
            .put("specialty", doctor.specialty.take(80))
            .put("date", date.take(30))
            .put("time", time.take(30))
            .put("reason", cleanReason)
            .put("consultation_type", consultationType)
            .put("status", "pending")
        executePost(SupabaseSessionManager.buildRestUrl("appointments"), body)
        notifyTableChanged("appointments")
    }

    suspend fun updateAppointmentStatus(
        appointmentId: String,
        newStatus: String,
        doctorNotes: String?
    ): Result<Unit> = runSafe {
        val body = JSONObject().put("status", newStatus)
        if (doctorNotes != null && newStatus != "cancelled") {
            body.put("doctor_notes", doctorNotes.trim().take(500))
        }
        val url = SupabaseSessionManager.buildRestUrl("appointments") {
            addQueryParameter("id", "eq.$appointmentId")
        }
        executePatch(url, body)
        notifyTableChanged("appointments")
    }

    // --- Conversations & Chat ---
    fun observeConversations(userId: String): Flow<List<Conversation>> = reactiveTableFlow("conversations") {
        val url = SupabaseSessionManager.buildRestUrl("conversations") {
            addQueryParameter("member_uids", "cs.{$userId}")
            addQueryParameter("order", "updated_at.desc")
        }
        parseList(executeGetArray(url), ::parseConversation)
    }

    fun observeMessages(conversationId: String): Flow<List<ChatThreadMessage>> = reactiveTableFlow("chat_messages") {
        val url = SupabaseSessionManager.buildRestUrl("chat_messages") {
            addQueryParameter("conversation_id", "eq.$conversationId")
            addQueryParameter("order", "created_at.asc")
        }
        parseList(executeGetArray(url), ::parseChatMessage)
    }

    suspend fun openOrCreateConversation(
        patientId: String,
        patientName: String,
        doctor: DoctorProfile
    ): Result<String> {
        return try {
            requireAuthHeader()
            val convId = "${patientId}_${doctor.doctorId}"
            val checkUrl = SupabaseSessionManager.buildRestUrl("conversations") {
                addQueryParameter("id", "eq.$convId")
                addQueryParameter("limit", "1")
            }
            if (executeGetArray(checkUrl).length() == 0) {
                val convBody = JSONObject()
                    .put("id", convId)
                    .put("patient_id", patientId)
                    .put("patient_name", patientName.take(80))
                    .put("doctor_id", doctor.doctorId)
                    .put("doctor_name", doctor.fullName.take(80))
                    .put("specialty", doctor.specialty.take(80))
                    .put("doctor_phone", doctor.contactNumber.take(40))
                    .put("member_uids", JSONArray(listOf(patientId, doctor.doctorId)))
                    .put("last_message", "Care conversation started")
                    .put("last_message_at_label", nowTimeLabel())
                executePost(SupabaseSessionManager.buildRestUrl("conversations"), convBody)
                notifyTableChanged("conversations")
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendChatMessage(
        conversation: Conversation,
        senderName: String,
        text: String
    ): Result<Unit> = runSafe {
        val (_, uid) = requireAuthHeader()
        val cleanText = text.trim().take(2000)
        require(cleanText.isNotBlank()) { "Message cannot be blank." }
        val timeLabel = nowTimeLabel()
        val msgBody = JSONObject()
            .put("conversation_id", conversation.id)
            .put("sender_id", uid)
            .put("sender_name", senderName.take(80))
            .put("member_uids", JSONArray(conversation.memberUids))
            .put("text", cleanText)
            .put("sent_at_label", timeLabel)
        executePost(SupabaseSessionManager.buildRestUrl("chat_messages"), msgBody)

        executePatch(
            SupabaseSessionManager.buildRestUrl("conversations") { addQueryParameter("id", "eq.${conversation.id}") },
            JSONObject()
                .put("last_message", cleanText.take(1000))
                .put("last_message_at_label", timeLabel)
        )
        notifyTableChanged("chat_messages")
        notifyTableChanged("conversations")
    }

    private inline fun runSafe(block: () -> Unit): Result<Unit> {
        return try {
            block()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- JSON Parsers ---
    private fun <T> parseList(arr: JSONArray, mapper: (JSONObject) -> T): List<T> =
        (0 until arr.length()).map { mapper(arr.getJSONObject(it)) }

    private fun JSONObject.optStringList(key: String): List<String> {
        val arr = optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun parseIsoTimestamp(raw: String?): Timestamp? {
        if (raw.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = fmt.parse(raw) ?: continue
                return Timestamp(date.time / 1000L, 0)
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun parseUserProfile(j: JSONObject) = UserProfile(
        userId = j.optString("user_id"),
        name = j.optString("name"),
        email = j.optString("email"),
        role = j.optString("role", "patient"),
        countryCode = j.optNullableString("country_code") ?: "GH",
        premiumActive = j.optBoolean("premium_active", false),
        premiumExpiresAt = j.optNullableString("premium_expires_at"),
        specialty = j.optNullableString("specialty"),
        qualifications = j.optNullableString("qualifications"),
        regNumber = j.optNullableString("reg_number"),
        contactNumber = j.optNullableString("contact_number"),
        bio = j.optNullableString("bio"),
        allergies = j.optStringList("allergies"),
        existingConditions = j.optStringList("existing_conditions"),
        createdAt = parseIsoTimestamp(j.optNullableString("created_at")),
        updatedAt = parseIsoTimestamp(j.optNullableString("updated_at"))
    )

    private fun parseDoctorProfile(j: JSONObject) = DoctorProfile(
        doctorId = j.optString("doctor_id"),
        fullName = j.optString("full_name"),
        specialty = j.optString("specialty"),
        qualifications = j.optString("qualifications"),
        regNumber = j.optNullableString("reg_number"),
        contactNumber = j.optString("contact_number"),
        bio = j.optNullableString("bio"),
        availability = j.optNullableString("availability"),
        verificationStatus = j.optString("verification_status", "pending"),
        createdAt = parseIsoTimestamp(j.optNullableString("created_at")),
        updatedAt = parseIsoTimestamp(j.optNullableString("updated_at"))
    )

    private fun parseMedication(j: JSONObject) = MedicationRecord(
        id = j.optString("id"),
        userId = j.optString("user_id"),
        name = j.optString("name"),
        dosage = j.optString("dosage"),
        scheduleTime = j.optString("schedule_time"),
        frequency = j.optString("frequency"),
        active = j.optBoolean("active", true),
        takenToday = j.optBoolean("taken_today", false),
        lastTakenDate = j.optNullableString("last_taken_date"),
        notes = j.optNullableString("notes"),
        createdAt = parseIsoTimestamp(j.optNullableString("created_at")),
        updatedAt = parseIsoTimestamp(j.optNullableString("updated_at"))
    )

    private fun parseVital(j: JSONObject) = VitalRecord(
        id = j.optString("id"),
        userId = j.optString("user_id"),
        type = j.optString("type"),
        value = j.optString("value"),
        unit = j.optString("unit"),
        status = j.optString("status", "Normal"),
        notes = j.optNullableString("notes"),
        recordedAtLabel = j.optString("recorded_at_label"),
        createdAt = parseIsoTimestamp(j.optNullableString("created_at")),
        updatedAt = parseIsoTimestamp(j.optNullableString("updated_at"))
    )

    private fun parseReport(j: JSONObject) = MedicalReportRecord(
        id = j.optString("id"),
        userId = j.optString("user_id"),
        title = j.optString("title"),
        reportDate = j.optString("report_date"),
        sourceType = j.optString("source_type", "text"),
        summary = j.optString("summary"),
        keyFindings = j.optStringList("key_findings"),
        abnormalFindings = j.optStringList("abnormal_findings"),
        questionsForDoctor = j.optStringList("questions_for_doctor"),
        createdAt = parseIsoTimestamp(j.optNullableString("created_at")),
        updatedAt = parseIsoTimestamp(j.optNullableString("updated_at"))
    )

    private fun parseTransaction(j: JSONObject) = TransactionRecord(
        id = j.optString("id"),
        userId = j.optString("user_id"),
        reference = j.optString("reference"),
        amountMinor = j.optLong("amount_minor"),
        currency = j.optString("currency", "GHS"),
        planName = j.optString("plan_name"),
        paymentMethod = j.optString("payment_method"),
        status = j.optString("status", "success"),
        createdAt = parseIsoTimestamp(j.optNullableString("created_at")),
        updatedAt = parseIsoTimestamp(j.optNullableString("updated_at"))
    )

    private fun parseCareRequest(j: JSONObject) = CareRequest(
        id = j.optString("id"),
        patientId = j.optString("patient_id"),
        patientName = j.optString("patient_name"),
        patientEmail = j.optString("patient_email"),
        doctorId = j.optString("doctor_id"),
        doctorName = j.optString("doctor_name"),
        specialty = j.optString("specialty"),
        contactNumber = j.optString("contact_number"),
        message = j.optString("message"),
        shareHealthProfile = j.optBoolean("share_health_profile", false),
        status = j.optString("status", "pending"),
        doctorReply = j.optNullableString("doctor_reply"),
        repliedAtLabel = j.optNullableString("replied_at_label"),
        createdAt = parseIsoTimestamp(j.optNullableString("created_at")),
        updatedAt = parseIsoTimestamp(j.optNullableString("updated_at"))
    )

    private fun parseAppointment(j: JSONObject) = AppointmentRecord(
        id = j.optString("id"),
        patientId = j.optString("patient_id"),
        patientName = j.optString("patient_name"),
        doctorId = j.optString("doctor_id"),
        doctorName = j.optString("doctor_name"),
        specialty = j.optString("specialty"),
        date = j.optString("date"),
        time = j.optString("time"),
        reason = j.optString("reason"),
        consultationType = j.optString("consultation_type", "In-Person"),
        status = j.optString("status", "pending"),
        doctorNotes = j.optNullableString("doctor_notes"),
        createdAt = parseIsoTimestamp(j.optNullableString("created_at")),
        updatedAt = parseIsoTimestamp(j.optNullableString("updated_at"))
    )

    private fun parseConversation(j: JSONObject) = Conversation(
        id = j.optString("id"),
        patientId = j.optString("patient_id"),
        patientName = j.optString("patient_name"),
        doctorId = j.optString("doctor_id"),
        doctorName = j.optString("doctor_name"),
        specialty = j.optString("specialty"),
        doctorPhone = j.optNullableString("doctor_phone"),
        memberUids = j.optStringList("member_uids"),
        lastMessage = j.optString("last_message"),
        lastMessageAtLabel = j.optString("last_message_at_label"),
        createdAt = parseIsoTimestamp(j.optNullableString("created_at")),
        updatedAt = parseIsoTimestamp(j.optNullableString("updated_at"))
    )

    private fun parseChatMessage(j: JSONObject) = ChatThreadMessage(
        id = j.optString("id"),
        senderId = j.optString("sender_id"),
        senderName = j.optString("sender_name"),
        memberUids = j.optStringList("member_uids"),
        text = j.optString("text"),
        sentAtLabel = j.optString("sent_at_label"),
        createdAt = parseIsoTimestamp(j.optNullableString("created_at"))
    )

    private fun parseSharedProfile(j: JSONObject) = SharedHealthProfile(
        id = j.optString("id"),
        patientId = j.optString("patient_id"),
        patientName = j.optString("patient_name"),
        doctorId = j.optString("doctor_id"),
        memberUids = j.optStringList("member_uids"),
        allergies = j.optStringList("allergies"),
        existingConditions = j.optStringList("existing_conditions"),
        vitalsSummary = j.optString("vitals_summary"),
        medicationsSummary = j.optString("medications_summary"),
        createdAt = parseIsoTimestamp(j.optNullableString("created_at")),
        updatedAt = parseIsoTimestamp(j.optNullableString("updated_at"))
    )
}
