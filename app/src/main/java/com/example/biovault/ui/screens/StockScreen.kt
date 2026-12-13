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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.biovault.data.StockItem
import com.example.biovault.data.StockTransaction
import com.example.biovault.ui.components.*
import com.example.biovault.viewmodel.BioVaultViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(viewModel: BioVaultViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Stock Inventory", "Received / Given History")
    val context = LocalContext.current

    var selectedDept by remember { mutableStateOf("All Departments") }
    var sortByDeptAZ by remember { mutableStateOf(false) }

    var showAddReceivedDialog by remember { mutableStateOf(false) }
    var receiveMoreTarget by remember { mutableStateOf<StockItem?>(null) }
    var issueStockTarget by remember { mutableStateOf<StockItem?>(null) }
    var editStockTarget by remember { mutableStateOf<StockItem?>(null) }
    var pendingDeleteStock by remember { mutableStateOf<StockItem?>(null) }
    var pendingDeleteTx by remember { mutableStateOf<StockTransaction?>(null) }

    val availableDepartments = remember(viewModel.stockItems) {
        viewModel.stockItems.map { it.department }.distinct()
    }

    val filteredStock = remember(viewModel.stockItems, selectedDept, sortByDeptAZ) {
        val filtered = viewModel.stockItems.filter { item ->
            selectedDept == "All Departments" || item.department.equals(selectedDept, ignoreCase = true)
        }
        if (sortByDeptAZ) {
            filtered.sortedWith(compareBy<StockItem> { it.department.lowercase() }.thenBy { it.productName.lowercase() })
        } else {
            filtered
        }
    }

    val filteredTransactions = remember(viewModel.stockTransactions, selectedDept, sortByDeptAZ) {
        val filtered = viewModel.stockTransactions.filter { tx ->
            selectedDept == "All Departments" || tx.department.equals(selectedDept, ignoreCase = true)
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
                title = { Text("Stock Management (${filteredStock.size})") },
                actions = {
                    IconButton(onClick = {
                        val csv = buildString {
                            appendLine("Product Name,Department,Vendor,Received,Given,In-Hand,Last Issued To,Last Updated,Sync Status")
                            filteredStock.forEach {
                                appendLine("\"${it.productName}\",\"${it.department}\",\"${it.vendor}\",${it.receivedQty},${it.givenQty},${it.inHandQty},\"${it.lastIssuedTo}\",\"${it.lastUpdated}\",\"${it.syncState}\"")
                            }
                        }
                        exportToCsvIntent(context, "BioVault_Stock_InHand", csv)
                    }) {
                        Icon(Icons.Default.Download, contentDescription = "Export Stock CSV")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddReceivedDialog = true },
                modifier = Modifier.testTag("add_stock_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Received Stock")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, maxLines = 1) }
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

                if (selectedTab == 0) {
                    if (filteredStock.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Default.Inventory,
                            title = "No Stock Items Recorded",
                            subtitle = "Tap + to log received biomedical stock with Received, Given, and auto-calculated In-Hand balances."
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredStock, key = { it.id }) { item ->
                                StockBalanceCard(
                                    item = item,
                                    onAddReceived = { receiveMoreTarget = item },
                                    onIssueGiven = { issueStockTarget = item },
                                    onEdit = { editStockTarget = item },
                                    onRetrySync = { viewModel.retryStockSync(item.id) },
                                    onDelete = { pendingDeleteStock = item }
                                )
                            }
                        }
                    }
                } else {
                    if (filteredTransactions.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Default.ReceiptLong,
                            title = "No Stock Movements Yet",
                            subtitle = "Receipts and issues recorded in Stock Inventory will appear here."
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredTransactions, key = { it.id }) { tx ->
                                val isReceived = tx.type == "RECEIVED"
                                val badgeColor = if (isReceived) Color(0xFF10B981) else Color(0xFFF59E0B)
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(tx.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                            Surface(color = badgeColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                                Text(
                                                    text = "${tx.type} ${if (isReceived) "+" else "-"}${tx.quantity}",
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = badgeColor,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Text("Dept: ${tx.department}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                        if (tx.partyName.isNotBlank()) {
                                            Text(
                                                text = if (isReceived) "Vendor: ${tx.partyName}" else "Issued To: ${tx.partyName}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(tx.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            IconButton(onClick = { pendingDeleteTx = tx }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete Entry", tint = MaterialTheme.colorScheme.error)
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
    }

    if (showAddReceivedDialog || receiveMoreTarget != null) {
        AddReceivedStockDialog(
            presetItem = receiveMoreTarget,
            onDismiss = {
                showAddReceivedDialog = false
                receiveMoreTarget = null
            },
            onSave = { product, dept, qty, vendor, person, contact, date, notes ->
                viewModel.addStockReceived(product, dept, qty, vendor, person, contact, date, notes)
                showAddReceivedDialog = false
                receiveMoreTarget = null
            }
        )
    }

    issueStockTarget?.let { target ->
        IssueStockDialog(
            item = target,
            onDismiss = { issueStockTarget = null },
            onIssue = { qty, targetDept, receiver, date ->
                viewModel.recordStockGiven(target.id, qty, targetDept, receiver, date)
                issueStockTarget = null
            }
        )
    }

    editStockTarget?.let { target ->
        EditStockBalanceDialog(
            item = target,
            onDismiss = { editStockTarget = null },
            onSave = { rec, giv, notes ->
                viewModel.updateStockQuantities(target.id, rec, giv, notes)
                editStockTarget = null
            }
        )
    }

    pendingDeleteStock?.let { item ->
        ConfirmDeleteDialog(
            title = "Delete Stock Item",
            itemLabel = "${item.productName} (${item.department})",
            onConfirm = {
                viewModel.deleteStockItem(item.id)
                pendingDeleteStock = null
            },
            onDismiss = { pendingDeleteStock = null }
        )
    }

    pendingDeleteTx?.let { tx ->
        ConfirmDeleteDialog(
            title = "Delete Stock Movement",
            itemLabel = "${tx.type} ${tx.quantity}x ${tx.productName}",
            onConfirm = {
                viewModel.deleteStockTransaction(tx.id)
                pendingDeleteTx = null
            },
            onDismiss = { pendingDeleteTx = null }
        )
    }
}

@Composable
private fun StockBalanceCard(
    item: StockItem,
    onAddReceived: () -> Unit,
    onIssueGiven: () -> Unit,
    onEdit: () -> Unit,
    onRetrySync: () -> Unit,
    onDelete: () -> Unit
) {
    val inHand = item.inHandQty
    val (statusLabel, statusColor) = when {
        inHand > 2 -> "In Stock" to Color(0xFF10B981)
        inHand in 1..2 -> "Low Stock" to Color(0xFFF59E0B)
        else -> "Out of Stock" to Color(0xFFEF4444)
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(item.department, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Surface(color = statusColor.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = statusLabel,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Received / Given / In-Hand summary row
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StockMetricColumn("Received", item.receivedQty.toString(), Color(0xFF10B981))
                    StockMetricColumn("Given", item.givenQty.toString(), Color(0xFFF59E0B))
                    StockMetricColumn("In-Hand", inHand.toString(), MaterialTheme.colorScheme.primary)
                }
            }

            if (item.vendor.isNotBlank()) {
                Text("Vendor: ${item.vendor}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item.lastIssuedTo.isNotBlank()) {
                Text("Last Issued To: ${item.lastIssuedTo}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item.notes.isNotBlank()) {
                Text("Notes: ${item.notes}", style = MaterialTheme.typography.bodySmall)
            }

            ItemSyncBadge(syncState = item.syncState, errorText = item.lastSyncError, onRetry = onRetrySync)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onAddReceived,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text("+ Received", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }
                Button(
                    onClick = onIssueGiven,
                    enabled = inHand > 0,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text("+ Given", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Reconcile Stock")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Stock", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun StockMetricColumn(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun AddReceivedStockDialog(
    presetItem: StockItem?,
    onDismiss: () -> Unit,
    onSave: (String, String, Int, String, String, String, String, String) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    var product by remember { mutableStateOf(presetItem?.productName ?: "") }
    var dept by remember { mutableStateOf(presetItem?.department ?: "") }
    var qty by remember { mutableStateOf("") }
    var vendor by remember { mutableStateOf(presetItem?.vendor ?: "") }
    var person by remember { mutableStateOf(presetItem?.contactPerson ?: "") }
    var contact by remember { mutableStateOf(presetItem?.contactNumber ?: "") }
    var date by remember { mutableStateOf(today) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (presetItem == null) "Add Stock Received" else "Receive More: ${presetItem.productName}") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DepartmentSelectorDropdown(
                    selectedDepartment = dept,
                    onDepartmentSelected = { dept = it; errorMsg = null }
                )
                OutlinedTextField(
                    value = product,
                    onValueChange = { product = it; errorMsg = null },
                    label = { Text("Item / Spare Name *") },
                    enabled = presetItem == null,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = qty,
                    onValueChange = { if (it.all { ch -> ch.isDigit() }) qty = it; errorMsg = null },
                    label = { Text("Received Quantity *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(value = vendor, onValueChange = { vendor = it }, label = { Text("Vendor / Supplier") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = person, onValueChange = { person = it }, label = { Text("Contact Person") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Contact Number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (Optional)") }, modifier = Modifier.fillMaxWidth())
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val q = qty.toIntOrNull() ?: 0
                when {
                    dept.isBlank() -> errorMsg = "Select a Department."
                    product.isBlank() -> errorMsg = "Enter Item Name."
                    q <= 0 -> errorMsg = "Enter Received Quantity > 0."
                    else -> onSave(product, dept, q, vendor, person, contact, date, notes)
                }
            }) { Text("Save Received") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun IssueStockDialog(
    item: StockItem,
    onDismiss: () -> Unit,
    onIssue: (Int, String, String, String) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    var targetDept by remember { mutableStateOf(item.department) }
    var qty by remember { mutableStateOf("") }
    var receiver by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(today) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Issue Stock: ${item.productName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Available In-Hand: ${item.inHandQty}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                DepartmentSelectorDropdown(
                    selectedDepartment = targetDept,
                    onDepartmentSelected = { targetDept = it },
                    label = "Issued To Department *"
                )
                OutlinedTextField(
                    value = qty,
                    onValueChange = { if (it.all { ch -> ch.isDigit() }) qty = it; errorMsg = null },
                    label = { Text("Quantity Given *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = receiver,
                    onValueChange = { receiver = it; errorMsg = null },
                    label = { Text("Received By (Staff Name) *") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val q = qty.toIntOrNull() ?: 0
                when {
                    q <= 0 -> errorMsg = "Enter quantity > 0."
                    q > item.inHandQty -> errorMsg = "Cannot issue $q; only ${item.inHandQty} in-hand."
                    targetDept.isBlank() -> errorMsg = "Select target department."
                    receiver.isBlank() -> errorMsg = "Enter receiving staff name."
                    else -> onIssue(q, targetDept, receiver, date)
                }
            }) { Text("Confirm Issue") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditStockBalanceDialog(
    item: StockItem,
    onDismiss: () -> Unit,
    onSave: (Int, Int, String) -> Unit
) {
    var rec by remember { mutableStateOf(item.receivedQty.toString()) }
    var giv by remember { mutableStateOf(item.givenQty.toString()) }
    var notes by remember { mutableStateOf(item.notes) }

    val rVal = rec.toIntOrNull() ?: 0
    val gVal = giv.toIntOrNull() ?: 0
    val calcInHand = (rVal - gVal).coerceAtLeast(0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reconcile: ${item.productName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = rec,
                    onValueChange = { if (it.all { ch -> ch.isDigit() }) rec = it },
                    label = { Text("Total Received") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = giv,
                    onValueChange = { if (it.all { ch -> ch.isDigit() }) giv = it },
                    label = { Text("Total Given") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text("Calculated In-Hand: $calcInHand", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { onSave(rVal, gVal, notes) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
