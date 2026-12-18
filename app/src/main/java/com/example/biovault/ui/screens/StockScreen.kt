package com.example.biovault.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.biovault.data.*
import com.example.biovault.ui.components.*
import com.example.biovault.viewmodel.BioVaultViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(viewModel: BioVaultViewModel) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Materials Resived", "Material Given", "Stock Maintenance")
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = viewModel.currentUser
    val isSenior = viewModel.isSeniorEngineer

    var selectedDept by remember { mutableStateOf("All Departments") }
    var sortByDeptAZ by remember { mutableStateOf(false) }

    var showReceivedDialog by rememberSaveable { mutableStateOf(false) }
    var showGivenDialog by rememberSaveable { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }

    var pendingDeleteReceived by remember { mutableStateOf<StockReceivedRecord?>(null) }
    var pendingDeleteGiven by remember { mutableStateOf<StockGivenRecord?>(null) }

    val availableDepartments = remember(viewModel.stockReceivedList, viewModel.stockGivenList) {
        (viewModel.stockReceivedList.map { it.department } + viewModel.stockGivenList.map { it.department }).distinct()
    }

    val filteredReceived = remember(viewModel.stockReceivedList, selectedDept, sortByDeptAZ) {
        val list = viewModel.stockReceivedList.filter {
            selectedDept == "All Departments" || it.department.equals(selectedDept, ignoreCase = true)
        }
        if (sortByDeptAZ) list.sortedBy { it.department.lowercase() } else list
    }

    val filteredGiven = remember(viewModel.stockGivenList, selectedDept, sortByDeptAZ) {
        val list = viewModel.stockGivenList.filter {
            selectedDept == "All Departments" || it.department.equals(selectedDept, ignoreCase = true)
        }
        if (sortByDeptAZ) list.sortedBy { it.department.lowercase() } else list
    }

    val filteredMaintenance = remember(viewModel.stockMaintenanceList, selectedDept, sortByDeptAZ) {
        val list = viewModel.stockMaintenanceList.filter {
            selectedDept == "All Departments" || it.department.equals(selectedDept, ignoreCase = true)
        }
        if (sortByDeptAZ) list.sortedBy { it.department.lowercase() } else list
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Stock Maintenance") },
                actions = {
                    Box {
                        IconButton(onClick = { showExportMenu = true }) {
                            Icon(Icons.Default.Download, contentDescription = "Export Stock")
                        }
                        DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Download PDF (Downloads)") },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                onClick = {
                                    showExportMenu = false
                                    scope.launch {
                                        val hospitalName = user?.hospitalLocation ?: "Sholingur Hospital"
                                        val engName = user?.fullName ?: ""
                                        when (selectedTab) {
                                            0 -> PdfExportHelper.exportTablePdfAndOpen(
                                                context = context,
                                                filePrefix = "BioVault_Materials_Resived",
                                                reportTitle = "Materials Resived ($selectedDept)",
                                                hospitalName = hospitalName,
                                                engineerName = engName,
                                                columns = listOf(
                                                    PdfColumn("S.No", 0.7f),
                                                    PdfColumn("Vendor", 1.8f),
                                                    PdfColumn("Contact", 1.8f),
                                                    PdfColumn("Product", 2.2f),
                                                    PdfColumn("Qty", 0.8f),
                                                    PdfColumn("Date", 1.3f)
                                                ),
                                                rows = filteredReceived.map {
                                                    listOf(
                                                        it.sNo.toString(),
                                                        it.vendor,
                                                        "${it.contactPerson} ${it.contactNumber}".trim(),
                                                        "${it.product} (${it.department})",
                                                        it.quantity.toString(),
                                                        it.receivedDate
                                                    )
                                                }
                                            )
                                            1 -> PdfExportHelper.exportTablePdfAndOpen(
                                                context = context,
                                                filePrefix = "BioVault_Material_Given",
                                                reportTitle = "Material Given ($selectedDept)",
                                                hospitalName = hospitalName,
                                                engineerName = engName,
                                                columns = listOf(
                                                    PdfColumn("S.No", 0.7f),
                                                    PdfColumn("Equipment", 2.4f),
                                                    PdfColumn("Department", 2.0f),
                                                    PdfColumn("Qty", 0.8f),
                                                    PdfColumn("Given On", 1.4f),
                                                    PdfColumn("Received By", 1.8f)
                                                ),
                                                rows = filteredGiven.map {
                                                    listOf(
                                                        it.sNo.toString(),
                                                        it.equipment,
                                                        it.department,
                                                        it.quantity.toString(),
                                                        it.givenOn,
                                                        it.receivedBy
                                                    )
                                                }
                                            )
                                            else -> {
                                                val totalRec = filteredMaintenance.sumOf { it.quantityReceived }
                                                val totalGiv = filteredMaintenance.sumOf { it.quantityGiven }
                                                val totalBal = filteredMaintenance.sumOf { it.balanceInStock }
                                                val availPct = if (totalRec > 0) "${(totalBal * 100) / totalRec}%" else "0%"
                                                PdfExportHelper.exportTablePdfAndOpen(
                                                    context = context,
                                                    filePrefix = "BioVault_Stock_Maintenance",
                                                    reportTitle = "Stock Maintenance Summary ($selectedDept)",
                                                    hospitalName = hospitalName,
                                                    engineerName = engName,
                                                    columns = listOf(
                                                        PdfColumn("Equipment Name", 2.8f),
                                                        PdfColumn("Qty Received", 1.2f),
                                                        PdfColumn("Qty Given", 1.2f),
                                                        PdfColumn("Balance In-Hand", 1.3f),
                                                        PdfColumn("Stock Status", 1.5f)
                                                    ),
                                                    rows = filteredMaintenance.map {
                                                        listOf(
                                                            it.equipmentName,
                                                            it.quantityReceived.toString(),
                                                            it.quantityGiven.toString(),
                                                            it.balanceInStock.toString(),
                                                            it.stockStatus
                                                        )
                                                    },
                                                    summaryChips = listOf(
                                                        "Tracked" to filteredMaintenance.size.toString(),
                                                        "Received" to totalRec.toString(),
                                                        "Issued" to totalGiv.toString(),
                                                        "Balance" to totalBal.toString(),
                                                        "Availability" to availPct
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share CSV") },
                                leadingIcon = { Icon(Icons.Default.TableChart, contentDescription = null) },
                                onClick = {
                                    showExportMenu = false
                                    val csv = when (selectedTab) {
                                        0 -> buildString {
                                            appendLine("S.No,Vendor,Contact Person,Contact Number,Product,Quantity,Received Date,Department")
                                            filteredReceived.forEach {
                                                appendLine("${it.sNo},\"${it.vendor}\",\"${it.contactPerson}\",\"${it.contactNumber}\",\"${it.product}\",${it.quantity},${it.receivedDate},\"${it.department}\"")
                                            }
                                        }
                                        1 -> buildString {
                                            appendLine("S.No,Equipment,Department,Quantity,Given On,Received By")
                                            filteredGiven.forEach {
                                                appendLine("${it.sNo},\"${it.equipment}\",\"${it.department}\",${it.quantity},${it.givenOn},\"${it.receivedBy}\"")
                                            }
                                        }
                                        else -> buildString {
                                            appendLine("Equipment Name,Quantity Received,Quantity Given,Balance in Stock,Stock Status")
                                            filteredMaintenance.forEach {
                                                appendLine("\"${it.equipmentName}\",${it.quantityReceived},${it.quantityGiven},${it.balanceInStock},${it.stockStatus}")
                                            }
                                        }
                                    }
                                    exportToCsvIntent(context, tabs[selectedTab], csv)
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isSenior && selectedTab != 2) {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == 0) showReceivedDialog = true else showGivenDialog = true
                    },
                    modifier = Modifier.testTag("add_stock_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = if (selectedTab == 0) "Add Materials Resived" else "Add Material Given")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, maxLines = 1, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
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

                when (selectedTab) {
                    0 -> MaterialsResivedTab(
                        list = filteredReceived,
                        isSenior = isSenior,
                        onRetrySync = { viewModel.retryStockReceivedSync(it.id) },
                        onDelete = { pendingDeleteReceived = it }
                    )
                    1 -> MaterialGivenTab(
                        list = filteredGiven,
                        isSenior = isSenior,
                        onRetrySync = { viewModel.retryStockGivenSync(it.id) },
                        onDelete = { pendingDeleteGiven = it }
                    )
                    else -> StockMaintenanceSummaryTab(
                        rows = filteredMaintenance,
                        isSenior = isSenior,
                        onQuickReceive = { showReceivedDialog = true },
                        onQuickIssue = { showGivenDialog = true }
                    )
                }
            }
        }
    }

    if (!isSenior && showReceivedDialog) {
        AddMaterialsResivedDialog(
            onDismiss = { showReceivedDialog = false },
            onSave = { dept, vendor, person, contact, product, qty, date ->
                viewModel.addStockReceivedRecord(dept, vendor, person, contact, product, qty, date)
                showReceivedDialog = false
            }
        )
    }

    if (!isSenior && showGivenDialog) {
        AddMaterialGivenDialog(
            knownProducts = viewModel.stockMaintenanceList.map { it.equipmentName },
            onDismiss = { showGivenDialog = false },
            onSave = { equipment, dept, qty, date, receiver ->
                viewModel.addStockGivenRecord(equipment, dept, qty, date, receiver)
                showGivenDialog = false
            }
        )
    }

    if (!isSenior) {
        pendingDeleteReceived?.let { rec ->
            ConfirmDeleteDialog(
                title = "Delete Received Entry",
                itemLabel = "#${rec.sNo} ${rec.product} (Qty: ${rec.quantity})",
                onConfirm = {
                    viewModel.deleteStockReceivedRecord(rec.id)
                    pendingDeleteReceived = null
                },
                onDismiss = { pendingDeleteReceived = null }
            )
        }

        pendingDeleteGiven?.let { giv ->
            ConfirmDeleteDialog(
                title = "Delete Given Entry",
                itemLabel = "#${giv.sNo} ${giv.equipment} (Qty: ${giv.quantity})",
                onConfirm = {
                    viewModel.deleteStockGivenRecord(giv.id)
                    pendingDeleteGiven = null
                },
                onDismiss = { pendingDeleteGiven = null }
            )
        }
    }
}

@Composable
private fun MaterialsResivedTab(
    list: List<StockReceivedRecord>,
    isSenior: Boolean,
    onRetrySync: (StockReceivedRecord) -> Unit,
    onDelete: (StockReceivedRecord) -> Unit
) {
    if (list.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Default.Inventory,
            title = "No Materials Resived Entries",
            subtitle = if (isSenior) {
                "Read-only view. Materials received entries logged by Junior Engineers will appear here."
            } else {
                "Tap + to record received materials (Vendor, Contact Person, Contact Number, Product, Quantity, Received Date)."
            }
        )
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { item ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("S.No ${item.sNo} • ${item.product}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Surface(color = Color(0xFF10B981).copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "Qty: ${item.quantity}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF10B981),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (item.department.isNotBlank()) {
                            Text("Department: ${item.department}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Text("Vendor: ${item.vendor.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall)
                        Text("Contact: ${item.contactPerson.ifBlank { "-" }} | ${item.contactNumber.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Received Date: ${item.receivedDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ItemSyncBadge(
                                syncState = item.syncState,
                                errorText = item.lastSyncError,
                                onRetry = if (isSenior) null else ({ onRetrySync(item) })
                            )
                            if (!isSenior) {
                                IconButton(onClick = { onDelete(item) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Received Entry", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MaterialGivenTab(
    list: List<StockGivenRecord>,
    isSenior: Boolean,
    onRetrySync: (StockGivenRecord) -> Unit,
    onDelete: (StockGivenRecord) -> Unit
) {
    if (list.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Default.Outbound,
            title = "No Material Given Entries",
            subtitle = if (isSenior) {
                "Read-only view. Materials issued to hospital departments will appear here."
            } else {
                "Tap + to issue stock to a Department (Equipment, Department, Quantity, Given On, Received By)."
            }
        )
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { item ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("S.No ${item.sNo} • ${item.equipment}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Surface(color = Color(0xFFF59E0B).copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "Qty: ${item.quantity}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFF59E0B),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text("Department: ${item.department}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text("Given On: ${item.givenOn} | Received By: ${item.receivedBy}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ItemSyncBadge(
                                syncState = item.syncState,
                                errorText = item.lastSyncError,
                                onRetry = if (isSenior) null else ({ onRetrySync(item) })
                            )
                            if (!isSenior) {
                                IconButton(onClick = { onDelete(item) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Given Entry", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockMaintenanceSummaryTab(
    rows: List<StockMaintenanceRow>,
    isSenior: Boolean,
    onQuickReceive: () -> Unit,
    onQuickIssue: () -> Unit
) {
    val trackedCount = rows.size
    val totalReceived = rows.sumOf { it.quantityReceived }
    val totalIssued = rows.sumOf { it.quantityGiven }
    val totalBalance = rows.sumOf { it.balanceInStock }
    val availabilityPct = if (totalReceived > 0) ((totalBalance * 100) / totalReceived) else 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 5 KPI Cards matching STOCK LIST - Sholingur format
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StockSummaryKpi("Tracked Equipment", trackedCount.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    StockSummaryKpi("Total Received", totalReceived.toString(), Color(0xFF10B981), Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StockSummaryKpi("Total Issued", totalIssued.toString(), Color(0xFFF59E0B), Modifier.weight(1f))
                    StockSummaryKpi("Current Balance", totalBalance.toString(), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                    StockSummaryKpi("Availability %", "$availabilityPct%", Color(0xFF38BDF8), Modifier.weight(1f))
                }
                if (!isSenior) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onQuickReceive, modifier = Modifier.weight(1f)) {
                            Text("+ Receive Stock", maxLines = 1)
                        }
                        Button(onClick = onQuickIssue, modifier = Modifier.weight(1f)) {
                            Text("+ Issue Stock", maxLines = 1)
                        }
                    }
                }
            }
        }

        if (rows.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Analytics,
                    title = "Stock Maintenance Summary Empty",
                    subtitle = "Add entries in Materials Resived and Material Given to auto-calculate In-Hand stock balances."
                )
            }
        } else {
            // Table Header
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Equipment", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(2.2f))
                        Text("Rec", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.8f))
                        Text("Giv", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.8f))
                        Text("Bal", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.8f))
                        Text("Status", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.4f))
                    }
                }
            }

            items(rows, key = { it.equipmentName }) { row ->
                val statusColor = when (row.stockStatus) {
                    "In Stock" -> Color(0xFF10B981)
                    "Low Stock" -> Color(0xFFF59E0B)
                    else -> Color(0xFFEF4444)
                }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(2.2f)) {
                            Text(row.equipmentName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(row.department, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(row.quantityReceived.toString(), style = MaterialTheme.typography.bodyMedium, color = Color(0xFF10B981), fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.8f))
                        Text(row.quantityGiven.toString(), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.8f))
                        Text(row.balanceInStock.toString(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.8f))
                        Surface(
                            color = statusColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.weight(1.4f)
                        ) {
                            Text(
                                text = row.stockStatus,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockSummaryKpi(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}

@Composable
private fun AddMaterialsResivedDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, Int, String) -> Unit
) {
    val today = remember { SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date()) }
    var dept by rememberSaveable { mutableStateOf("") }
    var vendor by rememberSaveable { mutableStateOf("") }
    var person by rememberSaveable { mutableStateOf("") }
    var contact by rememberSaveable { mutableStateOf("") }
    var product by rememberSaveable { mutableStateOf("") }
    var qty by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(today) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 520.dp).imePadding(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Add Materials Resived", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                DepartmentSelectorDropdown(selectedDepartment = dept, onDepartmentSelected = { dept = it })
                OutlinedTextField(value = vendor, onValueChange = { vendor = it }, label = { Text("Vendor *") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = person, onValueChange = { person = it }, label = { Text("Contact Person") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Contact Number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = product, onValueChange = { product = it }, label = { Text("Product / Equipment Name *") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = qty, onValueChange = { if (it.all { ch -> ch.isDigit() }) qty = it }, label = { Text("Quantity *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Received Date (DD-MM-YYYY)") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = {
                        val q = qty.toIntOrNull() ?: 0
                        when {
                            dept.isBlank() -> errorMsg = "Select a Department."
                            vendor.isBlank() -> errorMsg = "Enter Vendor."
                            product.isBlank() -> errorMsg = "Enter Product name."
                            q <= 0 -> errorMsg = "Enter Quantity > 0."
                            else -> onSave(dept, vendor, person, contact, product, q, date)
                        }
                    }) { Text("Save & Sync") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddMaterialGivenDialog(
    knownProducts: List<String>,
    onDismiss: () -> Unit,
    onSave: (String, String, Int, String, String) -> Unit
) {
    val today = remember { SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date()) }
    var equipment by rememberSaveable { mutableStateOf("") }
    var dept by rememberSaveable { mutableStateOf("") }
    var qty by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(today) }
    var receiver by rememberSaveable { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 520.dp).imePadding(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Add Material Given", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (knownProducts.isNotEmpty()) {
                    var expanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                        OutlinedTextField(
                            value = equipment.ifBlank { "Pick from Stock (or type below)" },
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor()
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            knownProducts.forEach { prod ->
                                DropdownMenuItem(text = { Text(prod) }, onClick = { equipment = prod; expanded = false })
                            }
                        }
                    }
                }
                OutlinedTextField(value = equipment, onValueChange = { equipment = it }, label = { Text("Equipment / Product *") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(), singleLine = true)
                DepartmentSelectorDropdown(selectedDepartment = dept, onDepartmentSelected = { dept = it }, label = "Issued To Department *")
                OutlinedTextField(value = qty, onValueChange = { if (it.all { ch -> ch.isDigit() }) qty = it }, label = { Text("Quantity *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Given On (DD-MM-YYYY)") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = receiver, onValueChange = { receiver = it }, label = { Text("Received By (Staff Name) *") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = {
                        val q = qty.toIntOrNull() ?: 0
                        when {
                            equipment.isBlank() -> errorMsg = "Enter Equipment / Product name."
                            dept.isBlank() -> errorMsg = "Select Department."
                            q <= 0 -> errorMsg = "Enter Quantity > 0."
                            receiver.isBlank() -> errorMsg = "Enter Received By staff name."
                            else -> onSave(equipment, dept, q, date, receiver)
                        }
                    }) { Text("Save & Sync") }
                }
            }
        }
    }
}
