package com.example.biovault.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.biovault.data.EquipmentItem
import com.example.biovault.data.PdfColumn
import com.example.biovault.data.PdfExportHelper
import com.example.biovault.ui.components.*
import com.example.biovault.viewmodel.BioVaultViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EquipmentScreen(viewModel: BioVaultViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isSenior = viewModel.isSeniorEngineer

    var searchQuery by remember { mutableStateOf("") }
    var selectedDept by remember { mutableStateOf("All Departments") }
    var sortByDeptAZ by remember { mutableStateOf(false) }

    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var editingEquipment by remember { mutableStateOf<EquipmentItem?>(null) }
    var pendingDeleteEquipment by remember { mutableStateOf<EquipmentItem?>(null) }
    var showExportMenu by remember { mutableStateOf(false) }

    val availableDepartments = remember(viewModel.equipmentList) {
        viewModel.equipmentList.map { it.department }.distinct()
    }

    val filteredList = remember(viewModel.equipmentList, searchQuery, selectedDept, sortByDeptAZ) {
        val filtered = viewModel.equipmentList.filter { eq ->
            val matchesDept = selectedDept == "All Departments" || eq.department.equals(selectedDept, ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() ||
                eq.equipmentName.contains(searchQuery, ignoreCase = true) ||
                eq.assetCode.contains(searchQuery, ignoreCase = true) ||
                eq.serialNumber.contains(searchQuery, ignoreCase = true) ||
                eq.department.contains(searchQuery, ignoreCase = true)
            matchesDept && matchesSearch
        }
        if (sortByDeptAZ) {
            filtered.sortedWith(compareBy<EquipmentItem> { it.department.lowercase() }.thenBy { it.equipmentName.lowercase() })
        } else {
            filtered
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Equipment Master (${filteredList.size})") },
                actions = {
                    Box {
                        IconButton(onClick = { showExportMenu = true }) {
                            Icon(Icons.Default.Download, contentDescription = "Export Equipment")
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
                                            filePrefix = "BioVault_Equipment",
                                            reportTitle = "Equipment Master ($selectedDept)",
                                            hospitalName = viewModel.currentUser?.hospitalLocation ?: "Sholingur Hospital",
                                            engineerName = viewModel.currentUser?.fullName ?: "",
                                            columns = listOf(
                                                PdfColumn("S.No", 0.7f),
                                                PdfColumn("Department", 2.0f),
                                                PdfColumn("Equipment", 2.4f),
                                                PdfColumn("Make/Model", 2.0f),
                                                PdfColumn("Serial No", 1.8f),
                                                PdfColumn("Asset Code", 1.8f)
                                            ),
                                            rows = filteredList.mapIndexed { idx, eq ->
                                                listOf(
                                                    (idx + 1).toString(),
                                                    eq.department,
                                                    eq.equipmentName,
                                                    listOf(eq.make, eq.model).filter { it.isNotBlank() }.joinToString(" - "),
                                                    eq.serialNumber,
                                                    eq.assetCode
                                                )
                                            },
                                            summaryChips = listOf(
                                                "Total Assets" to filteredList.size.toString(),
                                                "Filter" to selectedDept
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
                                        appendLine("S.No,Department,Equipment Name,Make,Model,Serial Number,Asset Code,Sync Status")
                                        filteredList.forEachIndexed { idx, eq ->
                                            appendLine("${idx + 1},\"${eq.department}\",\"${eq.equipmentName}\",\"${eq.make}\",\"${eq.model}\",\"${eq.serialNumber}\",\"${eq.assetCode}\",\"${eq.syncState}\"")
                                        }
                                    }
                                    exportToCsvIntent(context, "Equipment_Master", csv)
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isSenior) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_equipment_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Equipment")
                }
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
            viewModel.lastSyncMessage?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.clearSyncMessage() }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search Asset Code, Serial, Name or Dept") },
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

            if (filteredList.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.Devices,
                    title = "No Equipment Recorded Yet",
                    subtitle = if (isSenior) {
                        "Read-only view. Equipment added by Junior Engineers will appear here."
                    } else {
                        "Tap + to add hospital equipment with its mandatory Department and sync directly to Google Sheets."
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredList, key = { it.id }) { eq ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = eq.equipmentName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = eq.assetCode,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "Dept: ${eq.department}",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (eq.make.isNotBlank() || eq.model.isNotBlank()) {
                                    Text("Make / Model: ${eq.make} ${if (eq.model.isNotBlank()) "- ${eq.model}" else ""}", style = MaterialTheme.typography.bodyMedium)
                                }
                                if (eq.serialNumber.isNotBlank()) {
                                    Text("Serial No: ${eq.serialNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                ItemSyncBadge(
                                    syncState = eq.syncState,
                                    errorText = eq.lastSyncError,
                                    onRetry = if (isSenior) null else ({ viewModel.retryEquipmentSync(eq.id) })
                                )

                                if (!isSenior) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { editingEquipment = eq }) {
                                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Edit")
                                        }
                                        TextButton(onClick = { pendingDeleteEquipment = eq }) {
                                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Delete", color = MaterialTheme.colorScheme.error)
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

    if (!isSenior && showAddDialog) {
        EquipmentFormDialog(
            initial = null,
            onDismiss = { showAddDialog = false },
            onSave = { eq ->
                viewModel.addEquipment(eq)
                showAddDialog = false
            }
        )
    }

    if (!isSenior) {
        editingEquipment?.let { target ->
            EquipmentFormDialog(
                initial = target,
                onDismiss = { editingEquipment = null },
                onSave = { updated ->
                    viewModel.updateEquipment(updated)
                    editingEquipment = null
                }
            )
        }

        pendingDeleteEquipment?.let { eq ->
            ConfirmDeleteDialog(
                title = "Delete Equipment",
                itemLabel = "${eq.equipmentName} (${eq.assetCode})",
                onConfirm = {
                    viewModel.deleteEquipment(eq.id)
                    pendingDeleteEquipment = null
                },
                onDismiss = { pendingDeleteEquipment = null }
            )
        }
    }
}

@Composable
fun EquipmentFormDialog(
    initial: EquipmentItem?,
    onDismiss: () -> Unit,
    onSave: (EquipmentItem) -> Unit
) {
    // Stable local saveable states; zero network/sorting/validation churn per keystroke
    var dept by rememberSaveable(initial?.id) { mutableStateOf(initial?.department ?: "") }
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.equipmentName ?: "") }
    var make by rememberSaveable(initial?.id) { mutableStateOf(initial?.make ?: "") }
    var model by rememberSaveable(initial?.id) { mutableStateOf(initial?.model ?: "") }
    var serial by rememberSaveable(initial?.id) { mutableStateOf(initial?.serialNumber ?: "") }
    var assetCode by rememberSaveable(initial?.id) { mutableStateOf(initial?.assetCode ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .imePadding(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (initial == null) "Add Equipment Item" else "Edit Equipment Item",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                DepartmentSelectorDropdown(
                    selectedDepartment = dept,
                    onDepartmentSelected = { dept = it }
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Equipment Name *") },
                    placeholder = { Text("Enter equipment name") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = make,
                    onValueChange = { make = it },
                    label = { Text("Make / Brand") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = serial,
                    onValueChange = { serial = it },
                    label = { Text("Serial Number") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("equipment_serial_input"),
                    singleLine = true
                )
                OutlinedTextField(
                    value = assetCode,
                    onValueChange = { assetCode = it },
                    label = { Text("Asset Code *") },
                    placeholder = { Text("e.g. PHS/ICU/01/001") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("equipment_asset_code_input"),
                    singleLine = true
                )

                // Fixed-height error slot avoids vertical jitter when validation runs on Save
                Box(modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 20.dp)) {
                    if (validationError != null) {
                        Text(
                            text = validationError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            when {
                                dept.isBlank() -> validationError = "Please select or enter a Department."
                                name.isBlank() -> validationError = "Please enter Equipment Name."
                                assetCode.isBlank() -> validationError = "Please enter Asset Code."
                                else -> {
                                    validationError = null
                                    onSave(
                                        EquipmentItem(
                                            id = initial?.id ?: "",
                                            department = dept.trim(),
                                            equipmentName = name.trim(),
                                            make = make.trim(),
                                            model = model.trim(),
                                            serialNumber = serial.trim(),
                                            assetCode = assetCode.trim(),
                                            hospital = initial?.hospital ?: ""
                                        )
                                    )
                                }
                            }
                        },
                        modifier = Modifier.testTag("save_equipment_button")
                    ) {
                        Text(if (initial == null) "Save & Sync" else "Update & Sync")
                    }
                }
            }
        }
    }
}
