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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.biovault.data.WorkLogEntry
import com.example.biovault.ui.components.*
import com.example.biovault.viewmodel.BioVaultViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(viewModel: BioVaultViewModel) {
    val context = LocalContext.current
    var showAddLogDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedDept by remember { mutableStateOf("All Departments") }
    var sortByDeptAZ by remember { mutableStateOf(false) }
    var selectedLightboxUrl by remember { mutableStateOf<String?>(null) }
    var pendingDeleteLog by remember { mutableStateOf<WorkLogEntry?>(null) }

    val availableDepartments = remember(viewModel.workLogs) {
        viewModel.workLogs.map { it.department }.filter { it.isNotBlank() }.distinct()
    }

    val filteredLogs = remember(viewModel.workLogs, searchQuery, selectedDept, sortByDeptAZ) {
        val filtered = viewModel.workLogs.filter { log ->
            val matchesDept = selectedDept == "All Departments" || log.department.equals(selectedDept, ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() ||
                log.details.contains(searchQuery, ignoreCase = true) ||
                log.actionType.contains(searchQuery, ignoreCase = true) ||
                log.department.contains(searchQuery, ignoreCase = true) ||
                log.user.contains(searchQuery, ignoreCase = true)
            matchesDept && matchesSearch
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
                title = { Text("Daily Work Log (${filteredLogs.size})") },
                actions = {
                    IconButton(onClick = {
                        val csv = buildString {
                            appendLine("Date Time,Department,User,Role,Hospital,Action Type,Details,Photos Count,Senior Review")
                            filteredLogs.forEach {
                                appendLine("${it.dateTime},\"${it.department}\",\"${it.user}\",${it.role},\"${it.hospital}\",${it.actionType},\"${it.details}\",${it.photoUrls.size},\"${it.seniorReview}\"")
                            }
                        }
                        exportToCsvIntent(context, "BioVault_Daily_Log", csv)
                    }) {
                        Icon(Icons.Default.Download, contentDescription = "Export Daily Log CSV")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddLogDialog = true },
                modifier = Modifier.testTag("add_daily_log_fab")
            ) {
                Icon(Icons.Default.EditNote, contentDescription = "Add Daily Work Update")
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
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search logs by department, keyword or engineer") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            DepartmentFilterAndSortBar(
                availableDepartments = availableDepartments,
                selectedDepartment = selectedDept,
                onSelectDepartment = { selectedDept = it },
                sortByDepartmentAZ = sortByDeptAZ,
                onToggleSort = { sortByDeptAZ = !sortByDeptAZ }
            )

            if (filteredLogs.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.ReceiptLong,
                    title = "No Daily Work Logs Yet",
                    subtitle = "Tap the note button to log department-wise biomedical updates with multiple camera or gallery photos."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredLogs, key = { it.id }) { log ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = log.department.ifBlank { "General" },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = log.actionType,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Text(log.dateTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                Text(log.details, style = MaterialTheme.typography.bodyMedium)

                                if (log.photoUrls.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(log.photoUrls) { ref ->
                                            val modelData: Any = if (ref.startsWith("/")) File(ref) else ref
                                            AsyncImage(
                                                model = modelData,
                                                contentDescription = "Daily Log Photo",
                                                modifier = Modifier
                                                    .size(72.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { selectedLightboxUrl = ref },
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                    }
                                }

                                ItemSyncBadge(syncState = log.syncState, errorText = log.lastSyncError)

                                HorizontalDivider()

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${log.user} (${log.role})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(log.hospital, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                    }
                                    IconButton(onClick = { pendingDeleteLog = log }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Daily Log", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddLogDialog) {
        AddDailyLogDialog(
            defaultHospital = viewModel.currentUser?.hospitalLocation ?: "Sholingur Hospital",
            onDismiss = { showAddLogDialog = false },
            onSave = { dept, actionType, details, hospital, uris ->
                viewModel.addDailyWorkLogWithPhotos(dept, actionType, details, hospital, uris)
                showAddLogDialog = false
            }
        )
    }

    pendingDeleteLog?.let { log ->
        ConfirmDeleteDialog(
            title = "Delete Daily Log",
            itemLabel = "${log.department}: ${log.details.take(36)}",
            onConfirm = {
                viewModel.deleteWorkLog(log.id)
                pendingDeleteLog = null
            },
            onDismiss = { pendingDeleteLog = null }
        )
    }

    selectedLightboxUrl?.let { ref ->
        PhotoLightbox(imageRef = ref, onDismiss = { selectedLightboxUrl = null })
    }
}

@Composable
private fun AddDailyLogDialog(
    defaultHospital: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, List<Uri>) -> Unit
) {
    var department by remember { mutableStateOf("") }
    var actionType by remember { mutableStateOf("Daily Check") }
    var hospital by remember { mutableStateOf(defaultHospital) }
    var details by remember { mutableStateOf("") }
    var attachedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val workTypes = listOf("Daily Check", "PM", "Repair", "Calibration", "Inventory", "Handover")
    val hospitals = listOf("Sholingur Hospital", "Thiruthani Hospital")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Daily Work Update") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DepartmentSelectorDropdown(
                    selectedDepartment = department,
                    onDepartmentSelected = { department = it; errorMsg = null }
                )

                Text("Hospital Site", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    hospitals.forEach { h ->
                        FilterChip(selected = hospital == h, onClick = { hospital = h }, label = { Text(h.removeSuffix(" Hospital")) })
                    }
                }

                Text("Work Category", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    workTypes.forEach { wt ->
                        FilterChip(selected = actionType == wt, onClick = { actionType = wt }, label = { Text(wt) })
                    }
                }

                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it; errorMsg = null },
                    label = { Text("Work Summary / Observations *") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )

                PhotoAttachmentSection(
                    attachedUris = attachedUris,
                    onAddUris = { added -> attachedUris = attachedUris + added },
                    onRemoveUri = { removed -> attachedUris = attachedUris.filterNot { it == removed } },
                    allowMultiple = true
                )

                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when {
                    department.isBlank() -> errorMsg = "Select or enter a Department."
                    details.isBlank() -> errorMsg = "Enter work summary details."
                    else -> onSave(department.trim(), actionType, details.trim(), hospital, attachedUris)
                }
            }) { Text("Save & Sync Log") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
