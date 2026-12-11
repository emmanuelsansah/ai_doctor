package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MedicalReportRecord
import com.example.data.model.UiState
import com.example.ui.theme.BrandNavy

@Composable
fun ReportExplainerScreen(
    reports: List<MedicalReportRecord>,
    analysisState: UiState<MedicalReportRecord?>?,
    onAnalyzeText: (String) -> Unit,
    onAnalyzeImage: (Bitmap, String?) -> Unit,
    onAnalyzePdf: (ByteArray, String?) -> Unit,
    onDeleteReport: (String) -> Unit,
    onClearStatus: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var pastedText by remember { mutableStateOf("") }
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    // Zero-permission Photo Picker for lab report images
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        localError = null
        onClearStatus()
        try {
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.isMutableRequired = true
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            selectedBitmap = bitmap
            selectedFileName = uri.lastPathSegment ?: "report_image.jpg"
        } catch (e: Exception) {
            localError = "Unable to load selected image: ${e.localizedMessage}"
        }
    }

    // Storage Access Framework document picker for PDF reports
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        localError = null
        onClearStatus()
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null || bytes.isEmpty()) {
                localError = "Selected PDF is empty."
                return@rememberLauncherForActivityResult
            }
            if (bytes.size > 18 * 1024 * 1024) {
                localError = "PDF exceeds 18 MB limit. Please select a smaller report."
                return@rememberLauncherForActivityResult
            }
            val name = uri.lastPathSegment ?: "medical_report.pdf"
            selectedFileName = name
            selectedBitmap = null
            onAnalyzePdf(bytes, name)
        } catch (e: Exception) {
            localError = "Unable to read PDF: ${e.localizedMessage}"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text("MEDICAL REPORT EXPLAINER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text("AI Lab & Report Analysis", style = MaterialTheme.typography.headlineMedium, color = BrandNavy)
            Text(
                "Pick a photo or PDF of your lab report, or paste results below. Gemini AI explains key terms, highlights flagged values, and prepares questions for your doctor.",
                style = MaterialTheme.typography.bodyMedium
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
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f).testTag("pick_report_image_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick Photo")
                    }
                    OutlinedButton(
                        onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.weight(1f).testTag("pick_report_pdf_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick PDF")
                    }
                }

                if (selectedBitmap != null) {
                    Image(
                        bitmap = selectedBitmap!!.asImageBitmap(),
                        contentDescription = "Selected medical report preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Button(
                        onClick = { onAnalyzeImage(selectedBitmap!!, selectedFileName) },
                        enabled = analysisState !is UiState.Loading,
                        modifier = Modifier.fillMaxWidth().testTag("analyze_selected_image_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Analyze Selected Image")
                    }
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = pastedText,
                    onValueChange = { pastedText = it },
                    label = { Text("Or paste lab results / report text") },
                    placeholder = { Text("e.g. Hb: 13.5 g/dL, WBC: 11.4 x10^3/uL, Fasting Glucose: 6.2 mmol/L...") },
                    modifier = Modifier.fillMaxWidth().testTag("report_text_input"),
                    minLines = 3,
                    maxLines = 6
                )
                Button(
                    onClick = {
                        localError = null
                        onAnalyzeText(pastedText)
                    },
                    enabled = pastedText.isNotBlank() && analysisState !is UiState.Loading,
                    modifier = Modifier.fillMaxWidth().testTag("analyze_report_text_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Explain Pasted Report")
                }
            }
        }

        if (localError != null) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(localError!!, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
            }
        }

        when (analysisState) {
            is UiState.Loading -> {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Gemini AI is reading and explaining your report...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            is UiState.Error -> {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(analysisState.message, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
            is UiState.Success -> {
                analysisState.data?.let { latest ->
                    ReportDetailCard(report = latest, highlightNew = true, onDelete = null)
                }
            }
            null -> Unit
        }

        Text("Saved Report History", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = BrandNavy)
        if (reports.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(14.dp)) {
                Text(
                    "No analyzed reports saved yet. Upload a lab photo, PDF, or paste results above.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            reports.forEach { report ->
                ReportDetailCard(
                    report = report,
                    highlightNew = false,
                    onDelete = { onDeleteReport(report.id) }
                )
            }
        }
    }
}

@Composable
private fun ReportDetailCard(
    report: MedicalReportRecord,
    highlightNew: Boolean,
    onDelete: (() -> Unit)?
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (highlightNew) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(report.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BrandNavy)
                    Text("${report.reportDate} · Source: ${report.sourceType.uppercase()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete report", tint = MaterialTheme.colorScheme.outline)
                    }
                }
            }

            Text(report.summary, style = MaterialTheme.typography.bodyMedium)

            if (report.keyFindings.isNotEmpty()) {
                Text("Key Findings", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = BrandNavy)
                report.keyFindings.forEach { item ->
                    Text("• $item", style = MaterialTheme.typography.bodySmall)
                }
            }

            if (report.abnormalFindings.isNotEmpty()) {
                Text("Flagged / Out-of-Range Values", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                report.abnormalFindings.forEach { finding ->
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(6.dp)) {
                        Text(finding, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (report.questionsForDoctor.isNotEmpty()) {
                Text("Questions to Ask Your Doctor", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = BrandNavy)
                report.questionsForDoctor.forEach { q ->
                    Text("• $q", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
