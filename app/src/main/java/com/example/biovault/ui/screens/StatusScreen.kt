package com.example.biovault.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.biovault.data.EquipmentItem
import com.example.biovault.data.PdfColumn
import com.example.biovault.data.PdfExportHelper
import com.example.biovault.data.StatusLogItem
import com.example.biovault.ui.components.*
import com.example.biovault.viewmodel.BioVaultViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusScreen(viewModel: BioVaultViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = viewModel.currentUser
    val isSenior = user?.role == "Senior Engineer"

    var selectedDept by remember { mutableStateOf("All Departments") }
    var sortByDeptAZ by remember { mutableStateOf(false) }

    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var selectedLightboxUrl by remember { mutableStateOf<String?>(null) }
    var commentDialogLogId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteLog by remember { mutableStateOf<StatusLogItem?>(null) }
    var showExportMenu by remember { mutableStateOf(false) }

    val availableDepartments = remember(viewModel.statusLogs) {
        viewModel.statusLogs.map { it.department }.distinct()
    }

    val filteredLogs = remember(viewModel.statusLogs, selectedDept, sortByDeptAZ) {
        val filtered = viewModel.statusLogs.filter { log ->
            selectedDept == "All Departments" || log.department.equals(selectedDept, ignoreCase = true)
        }
        if (sortByDeptAZ) {
            filtered.sortedBy { it.department.lowercase() }
        } else {
            filtered
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Equipment Status (${filteredLogs.size})") },
                actions = {
                    Box {
                        IconButton(onClick = { showExportMenu = true }) {
                            Icon(Icons.Default.Download, contentDescription = "Export Breakdown History")
                        }
                        DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Download PDF (Downloads)") },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                onClick = {
                                    showExportMenu = false
                                    scope.launch {
                                        PdfExportHelper.exportTablePdfAndOpen(
                                            context = context,
                                            filePrefix = "BioVault_Breakdown_Status",
                                            reportTitle = "Breakdown & Status History ($selectedDept)",
                                            hospitalName = user?.hospitalLocation ?: "Sholingur Hospital",
                                            engineerName = user?.fullName ?: "",
                                            columns = listOf(
                                                PdfColumn("Log ID", 1.6f),
                                                PdfColumn("Date/Time", 1.5f),
                                                PdfColumn("Dept", 1.5f),
                                                PdfColumn("Equipment", 2.0f),
                                                PdfColumn("Cond.", 1.1f),
                                                PdfColumn("Work / Fault", 2.8f)
                                            ),
                                            rows = filteredLogs.map { log ->
                                                listOf(
                                                    log.logId,
                                                    log.dateTime,
                                                    log.department,
                                                    "${log.activityType}: ${log.equipmentName} (${log.assetCode})",
                                                    log.equipmentCondition,
                                                    log.issueOrWorkDone
                                                )
                                            },
                                            summaryChips = listOf(
                                                "Total Logs" to filteredLogs.size.toString(),
                                                "Down Units" to filteredLogs.count { it.equipmentCondition == "Down" }.toString()
                                            )
                                        )
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share CSV") },
                                leadingIcon = { Icon(Icons.Default.TableChart, contentDescription = null) },
                                onClick = {
                                    showExportMenu = false
                                    val csv = buildString {
                                        appendLine("Log ID,Date Time,Activity Type,Department,Equipment Name,Asset Code,Condition,Issue / Work Done,Spare Parts,Next Due Date")
                                        filteredLogs.forEach {
                                            appendLine("${it.logId},${it.dateTime},${it.activityType},\"${it.department}\",\"${it.equipmentName}\",${it.assetCode},${it.equipmentCondition},\"${it.issueOrWorkDone}\",\"${it.sparePartsUsed}\",${it.nextDueDate}")
                                        }
                                    }
                                    exportToCsvIntent(context, "Equipment_Status_Logs", csv)
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("add_status_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Log Status / Breakdown")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DepartmentFilterAndSortBar(
                availableDepartments = availableDepartments,
                selectedDepartment = selectedDept,
                onSelectDepartment = { selectedDept = it },
                sortByDepartmentAZ = sortByDeptAZ,
                onToggleSort = { sortByDeptAZ = !sortByDeptAZ }
            )

            if (filteredLogs.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.Build,
                    title = "No Status or Breakdown Logs",
                    subtitle = "Tap + to record a Breakdown, PM, Calibration, or General Check with Camera or Gallery photos."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredLogs, key = { it.id }) { log ->
                        val conditionColor = when (log.equipmentCondition) {
                            "Working" -> Color(0xFF10B981)
                            "Under Observation" -> Color(0xFFF59E0B)
                            else -> Color(0xFFEF4444)
                        }

                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(log.logId, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Surface(color = conditionColor.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            text = log.equipmentCondition,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = conditionColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Text("${log.activityType} - ${log.equipmentName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Dept: ${log.department} | Asset: ${log.assetCode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                Text("Work / Issue: ${log.issueOrWorkDone}", style = MaterialTheme.typography.bodyMedium)

                                if (log.sparePartsUsed.isNotBlank()) {
                                    Text("Spare Parts: ${log.sparePartsUsed}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                if (log.photoUrls.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(log.photoUrls) { ref ->
                                            val modelData: Any = if (ref.startsWith("/")) File(ref) else ref
                                            AsyncImage(
                                                model = modelData,
                                                contentDescription = "Status Photo",
                                                modifier = Modifier
                                                    .size(76.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { selectedLightboxUrl = ref },
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                    }
                                }

                                if (log.seniorComment.isNotBlank()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text("Senior Engineer Review:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                            Text(log.seniorComment, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }

                                ItemSyncBadge(syncState = log.syncState, errorText = log.lastSyncError)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(log.dateTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row {
                                        if (isSenior && log.seniorComment.isBlank()) {
                                            TextButton(onClick = { commentDialogLogId = log.logId }) {
                                                Text("Add Review")
                                            }
                                        }
                                        IconButton(onClick = { pendingDeleteLog = log }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete Status Log", tint = MaterialTheme.colorScheme.error)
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

    if (showAddDialog) {
        AddStatusLogDialog(
            equipmentList = viewModel.equipmentList,
            onBeforeExternalPicker = { viewModel.markExternalPickerLaunched() },
            onDismiss = { showAddDialog = false },
            onSave = { log, uris ->
                viewModel.addStatusLogWithPhotos(log, uris)
                showAddDialog = false
            }
        )
    }

    if (commentDialogLogId != null) {
        var commentText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { commentDialogLogId = null },
            title = { Text("Senior Engineer Comment") },
            text = {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    label = { Text("Review / Instructions") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (commentText.isNotBlank() && commentDialogLogId != null) {
                        viewModel.addSeniorComment(commentDialogLogId!!, commentText)
                        commentDialogLogId = null
                    }
                }) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { commentDialogLogId = null }) { Text("Cancel") } }
        )
    }

    pendingDeleteLog?.let { log ->
        ConfirmDeleteDialog(
            title = "Delete Status Log",
            itemLabel = "${log.logId} - ${log.equipmentName}",
            onConfirm = {
                viewModel.deleteStatusLog(log.id)
                pendingDeleteLog = null
            },
            onDismiss = { pendingDeleteLog = null }
        )
    }

    selectedLightboxUrl?.let { url ->
        PhotoLightbox(imageRef = url, onDismiss = { selectedLightboxUrl = null })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStatusLogDialog(
    equipmentList: List<EquipmentItem>,
    onBeforeExternalPicker: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (StatusLogItem, List<Uri>) -> Unit
) {
    var activityType by rememberSaveable { mutableStateOf("Breakdown") }
    var condition by rememberSaveable { mutableStateOf("Down") }
    var dept by rememberSaveable { mutableStateOf("") }
    var eqName by rememberSaveable { mutableStateOf("") }
    var assetCode by rememberSaveable { mutableStateOf("") }
    var serialNumber by rememberSaveable { mutableStateOf("") }
    var issue by rememberSaveable { mutableStateOf("") }
    var parts by rememberSaveable { mutableStateOf("") }
    var nextDue by rememberSaveable { mutableStateOf("") }
    var attachedUriStrings by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val activities = listOf("Breakdown", "General Check", "PM", "Calibration", "Installation")
    val conditions = listOf("Working", "Under Observation", "Down")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .imePadding(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Log Equipment Status", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                Text("Activity Type", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activities.forEach { act ->
                        FilterChip(selected = activityType == act, onClick = { activityType = act }, label = { Text(act) })
                    }
                }

                if (equipmentList.isNotEmpty()) {
                    var expanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                        OutlinedTextField(
                            value = if (eqName.isNotBlank()) "$eqName ($assetCode)" else "Pick from Equipment Master (optional)",
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor()
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            equipmentList.forEach { eq ->
                                DropdownMenuItem(
                                    text = { Text("${eq.equipmentName} (${eq.assetCode}) - ${eq.department}") },
                                    onClick = {
                                        eqName = eq.equipmentName
                                        assetCode = eq.assetCode
                                        serialNumber = eq.serialNumber
                                        dept = eq.department
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                DepartmentSelectorDropdown(
                    selectedDepartment = dept,
                    onDepartmentSelected = { dept = it }
                )

                OutlinedTextField(
                    value = eqName,
                    onValueChange = { eqName = it },
                    label = { Text("Equipment Name *") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = assetCode,
                    onValueChange = { assetCode = it },
                    label = { Text("Asset Code") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Text("Severity / Condition", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    conditions.forEach { cond ->
                        FilterChip(selected = condition == cond, onClick = { condition = cond }, label = { Text(cond) })
                    }
                }

                OutlinedTextField(
                    value = issue,
                    onValueChange = { issue = it },
                    label = { Text("Fault / Action Taken / Work Done *") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )

                OutlinedTextField(
                    value = parts,
                    onValueChange = { parts = it },
                    label = { Text("Spare Parts Used (Optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = nextDue,
                    onValueChange = { nextDue = it },
                    label = { Text("Next Due Date (DD-MM-YYYY, Optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                PhotoAttachmentSection(
                    attachedUriStrings = attachedUriStrings,
                    onAddUriStrings = { added ->
                        attachedUriStrings = (attachedUriStrings + added).distinct()
                    },
                    onRemoveUriString = { removed ->
                        attachedUriStrings = attachedUriStrings.filterNot { it == removed }
                    },
                    onBeforeExternalPicker = onBeforeExternalPicker,
                    allowMultiple = true
                )

                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = {
                        when {
                            dept.isBlank() -> errorMsg = "Select a Department."
                            eqName.isBlank() -> errorMsg = "Enter Equipment Name."
                            issue.isBlank() -> errorMsg = "Enter Fault / Work Done."
                            else -> {
                                val timeStr = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(Date())
                                onSave(
                                    StatusLogItem(
                                        id = "",
                                        logId = "",
                                        dateTime = timeStr,
                                        activityType = activityType,
                                        department = dept.trim(),
                                        equipmentName = eqName.trim(),
                                        assetCode = assetCode.trim(),
                                        serialNumber = serialNumber.trim(),
                                        equipmentCondition = condition,
                                        issueOrWorkDone = issue.trim(),
                                        sparePartsUsed = parts.trim(),
                                        nextDueDate = nextDue.trim(),
                                        photoUrls = emptyList(),
                                        seniorComment = ""
                                    ),
                                    attachedUriStrings.map { Uri.parse(it) }
                                )
                            }
                        }
                    }) { Text("Submit & Upload") }
                }
            }
        }
    }
}
