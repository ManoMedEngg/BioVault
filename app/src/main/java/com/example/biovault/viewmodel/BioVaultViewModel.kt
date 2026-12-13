package com.example.biovault.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.biovault.data.*
import com.example.biovault.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

class BioVaultViewModel(application: Application) : AndroidViewModel(application) {

    private val securePrefs = SecurePreferences(application)
    private val localStore = LocalDataStore(application)

    var isInitialized by mutableStateOf(false)
        private set

    var startupError by mutableStateOf<String?>(null)
        private set

    var themeMode by mutableStateOf(AppThemeMode.NIGHT_DUTY_DARK)
        private set

    fun updateThemeMode(mode: AppThemeMode) {
        themeMode = mode
        viewModelScope.launch(Dispatchers.IO) {
            securePrefs.saveThemeMode(mode)
        }
    }

    var syncStatus by mutableStateOf("Ready")
        private set

    var lastSyncMessage by mutableStateOf<String?>(null)
        private set

    fun clearSyncMessage() {
        lastSyncMessage = null
    }

    var currentUser by mutableStateOf<UserProfile?>(null)
        private set

    var isLocked by mutableStateOf(false)
        private set

    var needsPinSetup by mutableStateOf(false)
        private set

    var savedPin by mutableStateOf<String?>(null)
        private set

    var biometricEnabled by mutableStateOf(true)
        private set

    // Empty-by-default lists (populated only from real user entries persisted locally)
    private val _equipmentList = mutableStateOf<List<EquipmentItem>>(emptyList())
    val equipmentList: List<EquipmentItem> get() = _equipmentList.value

    private val _stockItems = mutableStateOf<List<StockItem>>(emptyList())
    val stockItems: List<StockItem> get() = _stockItems.value

    private val _stockTransactions = mutableStateOf<List<StockTransaction>>(emptyList())
    val stockTransactions: List<StockTransaction> get() = _stockTransactions.value

    private val _statusLogs = mutableStateOf<List<StatusLogItem>>(emptyList())
    val statusLogs: List<StatusLogItem> get() = _statusLogs.value

    private val _shippingTokens = mutableStateOf<List<ShippingToken>>(emptyList())
    val shippingTokens: List<ShippingToken> get() = _shippingTokens.value

    private val _workLogs = mutableStateOf<List<WorkLogEntry>>(emptyList())
    val workLogs: List<WorkLogEntry> get() = _workLogs.value

    private val _teamContacts = mutableStateOf<List<TeamContact>>(emptyList())
    val teamContacts: List<TeamContact> get() = _teamContacts.value

    private val _chatMessages = mutableStateOf<List<ChatMessage>>(emptyList())
    val chatMessages: List<ChatMessage> get() = _chatMessages.value

    init {
        initializeAsync()
    }

    private fun initializeAsync() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val session = securePrefs.loadSession()
                val data = localStore.load()
                FirebaseSyncHelper.initSafe(getApplication())

                withContext(Dispatchers.Main) {
                    themeMode = session.themeMode
                    currentUser = session.user
                    savedPin = session.savedPin
                    biometricEnabled = session.biometricEnabled

                    _equipmentList.value = data.equipment
                    _stockItems.value = data.stockItems
                    _stockTransactions.value = data.stockTransactions
                    _statusLogs.value = data.statusLogs
                    _shippingTokens.value = data.shippingTokens
                    _workLogs.value = data.workLogs
                    _teamContacts.value = data.teamContacts
                    _chatMessages.value = data.chatMessages

                    when {
                        session.user != null && session.savedPin == null -> {
                            needsPinSetup = true
                            isLocked = false
                        }
                        session.user != null && session.savedPin != null -> {
                            needsPinSetup = false
                            isLocked = true
                        }
                        else -> {
                            needsPinSetup = false
                            isLocked = false
                        }
                    }
                    isInitialized = true
                }
            } catch (t: Throwable) {
                Log.e("BioVaultVM", "Startup initialization failed", t)
                withContext(Dispatchers.Main) {
                    startupError = t.localizedMessage ?: t::class.java.simpleName
                    isInitialized = true
                }
            }
        }
    }

    private fun persistStateAsync() {
        val snapshot = PersistedAppState(
            equipment = _equipmentList.value,
            stockItems = _stockItems.value,
            stockTransactions = _stockTransactions.value,
            statusLogs = _statusLogs.value,
            shippingTokens = _shippingTokens.value,
            workLogs = _workLogs.value,
            teamContacts = _teamContacts.value,
            chatMessages = _chatMessages.value
        )
        viewModelScope.launch(Dispatchers.IO) {
            localStore.save(snapshot)
        }
    }

    fun reportStartupError(message: String) {
        startupError = message
    }

    fun clearErrorAndResetSession() {
        startupError = null
        logout()
        isInitialized = true
    }

    fun login(profile: UserProfile) {
        currentUser = profile
        if (savedPin == null) {
            needsPinSetup = true
            isLocked = false
        } else {
            needsPinSetup = false
            isLocked = false
        }
        viewModelScope.launch(Dispatchers.IO) {
            securePrefs.saveUser(profile)
        }
        appendWorkLogEntry(
            department = "Biomedical Store",
            actionType = "USER_LOGIN",
            details = "Logged in as ${profile.fullName} (${profile.role}) at ${profile.hospitalLocation}",
            sync = false
        )
    }

    fun configurePin(pin: String, biometric: Boolean) {
        savedPin = pin
        biometricEnabled = biometric
        needsPinSetup = false
        isLocked = false
        viewModelScope.launch(Dispatchers.IO) {
            securePrefs.savePinConfig(pin, biometric)
        }
    }

    fun lockApp() {
        if (currentUser != null && savedPin != null) {
            isLocked = true
        }
    }

    fun unlockApp() {
        isLocked = false
    }

    fun logout() {
        currentUser = null
        savedPin = null
        needsPinSetup = false
        isLocked = false
        viewModelScope.launch(Dispatchers.IO) {
            securePrefs.clearSession()
        }
    }

    // =========================================================================
    // 1. EQUIPMENT MASTER + DIRECT GOOGLE SHEETS SYNC
    // =========================================================================

    fun addEquipment(item: EquipmentItem) {
        val user = currentUser
        val newItem = item.copy(
            id = UUID.randomUUID().toString(),
            hospital = item.hospital.ifBlank { user?.hospitalLocation ?: "Sholingur Hospital" },
            syncState = "Syncing...",
            lastSyncError = ""
        )
        _equipmentList.value = listOf(newItem) + _equipmentList.value
        persistStateAsync()
        syncEquipmentItem(newItem, action = "ADD_EQUIPMENT")
        appendWorkLogEntry(
            department = newItem.department,
            actionType = "ADD_EQUIPMENT",
            details = "Added ${newItem.equipmentName} (${newItem.assetCode}) in ${newItem.department}",
            sync = false
        )
    }

    fun updateEquipment(updated: EquipmentItem) {
        val syncingItem = updated.copy(syncState = "Syncing...", lastSyncError = "")
        _equipmentList.value = _equipmentList.value.map { if (it.id == updated.id) syncingItem else it }
        persistStateAsync()
        syncEquipmentItem(syncingItem, action = "UPDATE_EQUIPMENT")
        appendWorkLogEntry(
            department = updated.department,
            actionType = "UPDATE_EQUIPMENT",
            details = "Updated ${updated.equipmentName} (${updated.assetCode})",
            sync = false
        )
    }

    fun retryEquipmentSync(id: String) {
        val item = _equipmentList.value.find { it.id == id } ?: return
        val syncingItem = item.copy(syncState = "Syncing...", lastSyncError = "")
        _equipmentList.value = _equipmentList.value.map { if (it.id == id) syncingItem else it }
        persistStateAsync()
        syncEquipmentItem(syncingItem, action = "ADD_EQUIPMENT")
    }

    fun deleteEquipment(id: String) {
        val item = _equipmentList.value.find { it.id == id } ?: return
        _equipmentList.value = _equipmentList.value.filterNot { it.id == id }
        persistStateAsync()
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", item.hospital, "Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { syncStatus = "Syncing..." }
            val result = AppsScriptService.syncToWorkspace(
                action = "DELETE_EQUIPMENT",
                payload = mapOf(
                    "id" to item.id,
                    "assetCode" to item.assetCode,
                    "equipmentName" to item.equipmentName,
                    "department" to item.department
                ),
                user = user,
                sheetName = "Equipment"
            )
            FirebaseSyncHelper.deleteDocSafe("biovault_equipment", item.id)
            withContext(Dispatchers.Main) {
                syncStatus = if (result.success) "Synced to Sheet" else "Pending / Retry"
                lastSyncMessage = if (result.success) {
                    "Deleted ${item.equipmentName} from Equipment Sheet"
                } else {
                    "Removed locally; Sheet delete failed: ${result.message}"
                }
            }
        }
        appendWorkLogEntry(
            department = item.department,
            actionType = "DELETE_EQUIPMENT",
            details = "Deleted ${item.equipmentName} (${item.assetCode}) from ${item.department}",
            sync = false
        )
    }

    private fun syncEquipmentItem(item: EquipmentItem, action: String) {
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", item.hospital, "Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { syncStatus = "Syncing..." }
            val payload = mapOf(
                "id" to item.id,
                "department" to item.department,
                "equipmentName" to item.equipmentName,
                "name" to item.equipmentName,
                "make" to item.make,
                "model" to item.model,
                "serialNumber" to item.serialNumber,
                "assetCode" to item.assetCode,
                "hospital" to item.hospital
            )
            val result = AppsScriptService.syncToWorkspace(
                action = action,
                payload = payload,
                user = user,
                sheetName = "Equipment"
            )
            FirebaseSyncHelper.mirrorActionSafe(
                action = action,
                payload = payload,
                user = user,
                collectionName = "biovault_equipment",
                docId = item.id
            )
            withContext(Dispatchers.Main) {
                _equipmentList.value = _equipmentList.value.map {
                    if (it.id == item.id) {
                        it.copy(
                            syncState = if (result.success) "Synced to Sheet" else "Pending / Retry",
                            lastSyncError = if (result.success) "" else result.message
                        )
                    } else it
                }
                persistStateAsync()
                syncStatus = if (result.success) "Synced to Sheet" else "Pending / Retry"
                lastSyncMessage = if (result.success) {
                    "Equipment '${item.equipmentName}' synced to Google Sheet"
                } else {
                    "Sheet sync failed (${result.message}). Saved locally — tap Retry on card."
                }
            }
        }
    }

    // =========================================================================
    // 2. STOCK MANAGEMENT: RECEIVED, GIVEN, AND IN-HAND
    // =========================================================================

    fun addStockReceived(
        productName: String,
        department: String,
        quantity: Int,
        vendor: String,
        contactPerson: String,
        contactNumber: String,
        date: String,
        notes: String
    ) {
        val safeQty = quantity.coerceAtLeast(0)
        val existing = _stockItems.value.find {
            it.productName.equals(productName.trim(), ignoreCase = true) &&
                it.department.equals(department.trim(), ignoreCase = true)
        }
        val targetItem = if (existing != null) {
            existing.copy(
                vendor = vendor.ifBlank { existing.vendor },
                contactPerson = contactPerson.ifBlank { existing.contactPerson },
                contactNumber = contactNumber.ifBlank { existing.contactNumber },
                receivedQty = existing.receivedQty + safeQty,
                lastUpdated = date,
                notes = notes.ifBlank { existing.notes },
                syncState = "Syncing...",
                lastSyncError = ""
            )
        } else {
            StockItem(
                id = UUID.randomUUID().toString(),
                department = department.trim(),
                productName = productName.trim(),
                vendor = vendor.trim(),
                contactPerson = contactPerson.trim(),
                contactNumber = contactNumber.trim(),
                receivedQty = safeQty,
                givenQty = 0,
                lastIssuedTo = "",
                lastUpdated = date,
                notes = notes.trim(),
                syncState = "Syncing...",
                lastSyncError = ""
            )
        }

        _stockItems.value = if (existing != null) {
            _stockItems.value.map { if (it.id == existing.id) targetItem else it }
        } else {
            listOf(targetItem) + _stockItems.value
        }

        val tx = StockTransaction(
            id = UUID.randomUUID().toString(),
            stockId = targetItem.id,
            productName = targetItem.productName,
            department = targetItem.department,
            type = "RECEIVED",
            quantity = safeQty,
            partyName = vendor.ifBlank { contactPerson },
            contactNumber = contactNumber,
            date = date
        )
        _stockTransactions.value = listOf(tx) + _stockTransactions.value
        persistStateAsync()
        syncStockItem(targetItem, action = "ADD_STOCK_RECEIVED")
        appendWorkLogEntry(
            department = targetItem.department,
            actionType = "STOCK_RECEIVED",
            details = "Received +$safeQty ${targetItem.productName} (In-Hand: ${targetItem.inHandQty})",
            sync = false
        )
    }

    fun recordStockGiven(
        stockId: String,
        quantity: Int,
        targetDepartment: String,
        receivedBy: String,
        date: String
    ) {
        val existing = _stockItems.value.find { it.id == stockId } ?: return
        val safeQty = quantity.coerceAtLeast(1)
        val updated = existing.copy(
            givenQty = existing.givenQty + safeQty,
            lastIssuedTo = "$receivedBy (${targetDepartment.ifBlank { existing.department }})",
            lastUpdated = date,
            syncState = "Syncing...",
            lastSyncError = ""
        )
        _stockItems.value = _stockItems.value.map { if (it.id == stockId) updated else it }

        val tx = StockTransaction(
            id = UUID.randomUUID().toString(),
            stockId = updated.id,
            productName = updated.productName,
            department = targetDepartment.ifBlank { updated.department },
            type = "GIVEN",
            quantity = safeQty,
            partyName = receivedBy,
            contactNumber = "",
            date = date
        )
        _stockTransactions.value = listOf(tx) + _stockTransactions.value
        persistStateAsync()
        syncStockItem(updated, action = "ADD_STOCK_GIVEN")
        appendWorkLogEntry(
            department = tx.department,
            actionType = "STOCK_GIVEN",
            details = "Issued $safeQty ${updated.productName} to $receivedBy (${tx.department}). In-Hand: ${updated.inHandQty}",
            sync = false
        )
    }

    fun updateStockQuantities(stockId: String, receivedQty: Int, givenQty: Int, notes: String) {
        val existing = _stockItems.value.find { it.id == stockId } ?: return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val updated = existing.copy(
            receivedQty = receivedQty.coerceAtLeast(0),
            givenQty = givenQty.coerceAtLeast(0),
            lastUpdated = today,
            notes = notes,
            syncState = "Syncing...",
            lastSyncError = ""
        )
        _stockItems.value = _stockItems.value.map { if (it.id == stockId) updated else it }
        persistStateAsync()
        syncStockItem(updated, action = "UPDATE_STOCK")
    }

    fun retryStockSync(stockId: String) {
        val item = _stockItems.value.find { it.id == stockId } ?: return
        val updated = item.copy(syncState = "Syncing...", lastSyncError = "")
        _stockItems.value = _stockItems.value.map { if (it.id == stockId) updated else it }
        persistStateAsync()
        syncStockItem(updated, action = "UPDATE_STOCK")
    }

    fun deleteStockItem(stockId: String) {
        val item = _stockItems.value.find { it.id == stockId } ?: return
        _stockItems.value = _stockItems.value.filterNot { it.id == stockId }
        _stockTransactions.value = _stockTransactions.value.filterNot { it.stockId == stockId }
        persistStateAsync()
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            AppsScriptService.syncToWorkspace(
                action = "DELETE_STOCK",
                payload = mapOf("id" to item.id, "productName" to item.productName, "department" to item.department),
                user = user,
                sheetName = "Stock"
            )
            FirebaseSyncHelper.deleteDocSafe("biovault_stock", item.id)
        }
    }

    fun deleteStockTransaction(txId: String) {
        _stockTransactions.value = _stockTransactions.value.filterNot { it.id == txId }
        persistStateAsync()
    }

    private fun syncStockItem(item: StockItem, action: String) {
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { syncStatus = "Syncing..." }
            val payload = mapOf(
                "id" to item.id,
                "department" to item.department,
                "productName" to item.productName,
                "product" to item.productName,
                "vendor" to item.vendor,
                "receivedQty" to item.receivedQty,
                "givenQty" to item.givenQty,
                "inHandQty" to item.inHandQty,
                "lastIssuedTo" to item.lastIssuedTo,
                "lastUpdated" to item.lastUpdated,
                "notes" to item.notes
            )
            val result = AppsScriptService.syncToWorkspace(
                action = action,
                payload = payload,
                user = user,
                sheetName = "Stock"
            )
            FirebaseSyncHelper.mirrorActionSafe(
                action = action,
                payload = payload,
                user = user,
                collectionName = "biovault_stock",
                docId = item.id
            )
            withContext(Dispatchers.Main) {
                _stockItems.value = _stockItems.value.map {
                    if (it.id == item.id) {
                        it.copy(
                            syncState = if (result.success) "Synced to Sheet" else "Pending / Retry",
                            lastSyncError = if (result.success) "" else result.message
                        )
                    } else it
                }
                persistStateAsync()
                syncStatus = if (result.success) "Synced to Sheet" else "Pending / Retry"
                lastSyncMessage = if (result.success) {
                    "Stock '${item.productName}' synced (In-Hand: ${item.inHandQty})"
                } else {
                    "Stock saved locally; Sheet sync pending: ${result.message}"
                }
            }
        }
    }

    // =========================================================================
    // 3. EQUIPMENT STATUS & CAMERA/GALLERY PHOTOS
    // =========================================================================

    fun addStatusLogWithPhotos(log: StatusLogItem, photoUris: List<Uri>) {
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        val nextIndex = (_statusLogs.value.size + 1)
        val newLog = log.copy(
            id = UUID.randomUUID().toString(),
            logId = "LOG-${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}-${String.format("%03d", nextIndex)}",
            syncState = "Syncing..."
        )
        _statusLogs.value = listOf(newLog) + _statusLogs.value
        persistStateAsync()

        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { syncStatus = "Syncing..." }
            val resolvedPhotoRefs = mutableListOf<String>()
            var uploadErrorMsg = ""

            photoUris.forEachIndexed { idx, uri ->
                val fileName = "biovault_status_${System.currentTimeMillis()}_$idx.jpg"
                val (localPath, bytes) = AppsScriptService.persistAndPreparePhoto(getApplication(), uri, fileName)
                if (bytes != null) {
                    val (driveUrl, err) = AppsScriptService.uploadPhotoBytes(fileName, "image/jpeg", bytes, user)
                    if (!driveUrl.isNullOrBlank()) {
                        resolvedPhotoRefs.add(driveUrl)
                    } else {
                        if (!localPath.isNullOrBlank()) resolvedPhotoRefs.add(localPath)
                        if (!err.isNullOrBlank()) uploadErrorMsg = err
                    }
                } else if (!localPath.isNullOrBlank()) {
                    resolvedPhotoRefs.add(localPath)
                }
            }

            val updatedLog = newLog.copy(photoUrls = resolvedPhotoRefs)
            val payload = mapOf(
                "id" to updatedLog.id,
                "logId" to updatedLog.logId,
                "dateTime" to updatedLog.dateTime,
                "activityType" to updatedLog.activityType,
                "department" to updatedLog.department,
                "equipmentName" to updatedLog.equipmentName,
                "assetCode" to updatedLog.assetCode,
                "serialNumber" to updatedLog.serialNumber,
                "equipmentCondition" to updatedLog.equipmentCondition,
                "issueOrWorkDone" to updatedLog.issueOrWorkDone,
                "sparePartsUsed" to updatedLog.sparePartsUsed,
                "nextDueDate" to updatedLog.nextDueDate,
                "photoUrls" to resolvedPhotoRefs
            )
            val result = AppsScriptService.syncToWorkspace("ADD_STATUS_LOG", payload, user, sheetName = "EquipmentStatus")
            FirebaseSyncHelper.mirrorActionSafe("ADD_STATUS_LOG", payload, user, "biovault_status_logs", updatedLog.id)

            withContext(Dispatchers.Main) {
                _statusLogs.value = _statusLogs.value.map {
                    if (it.id == updatedLog.id) {
                        updatedLog.copy(
                            syncState = if (result.success) "Synced to Sheet" else "Pending / Retry",
                            lastSyncError = uploadErrorMsg.ifBlank { if (result.success) "" else result.message }
                        )
                    } else it
                }
                persistStateAsync()
                syncStatus = if (result.success) "Synced to Sheet" else "Pending / Retry"
                lastSyncMessage = when {
                    !result.success -> "Status saved locally; Sheet sync failed: ${result.message}"
                    uploadErrorMsg.isNotBlank() -> "Status synced; photo kept locally ($uploadErrorMsg)"
                    else -> "Status log synced with ${resolvedPhotoRefs.size} photo(s)"
                }
            }
        }

        appendWorkLogEntry(
            department = newLog.department,
            actionType = "STATUS_${newLog.activityType.uppercase()}",
            details = "${newLog.activityType} for ${newLog.equipmentName} (${newLog.assetCode}) - ${newLog.equipmentCondition}: ${newLog.issueOrWorkDone}",
            sync = false
        )
    }

    fun addSeniorComment(logId: String, comment: String) {
        _statusLogs.value = _statusLogs.value.map {
            if (it.logId == logId || it.id == logId) it.copy(seniorComment = comment) else it
        }
        persistStateAsync()
        val user = currentUser ?: UserProfile("Senior Engineer", "senior@biovault.app", "", "Thiruthani Hospital", "Senior Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            AppsScriptService.syncToWorkspace("SENIOR_COMMENT", mapOf("logId" to logId, "comment" to comment), user, sheetName = "EquipmentStatus")
        }
    }

    fun deleteStatusLog(id: String) {
        _statusLogs.value = _statusLogs.value.filterNot { it.id == id }
        persistStateAsync()
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            AppsScriptService.syncToWorkspace("DELETE_STATUS_LOG", mapOf("id" to id), user, sheetName = "EquipmentStatus")
            FirebaseSyncHelper.deleteDocSafe("biovault_status_logs", id)
        }
    }

    // =========================================================================
    // 4. SHIPPING TOKENS
    // =========================================================================

    fun addShippingToken(token: ShippingToken) {
        val nextNum = _shippingTokens.value.size + 1
        val newToken = token.copy(
            id = UUID.randomUUID().toString(),
            tokenNumber = "SHP-${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}-${String.format("%03d", nextNum)}",
            sentDateTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date()),
            syncState = "Syncing..."
        )
        _shippingTokens.value = listOf(newToken) + _shippingTokens.value
        persistStateAsync()
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            val payload = mapOf(
                "id" to newToken.id,
                "tokenNumber" to newToken.tokenNumber,
                "direction" to newToken.direction,
                "department" to newToken.department,
                "equipmentName" to newToken.equipmentName,
                "assetCode" to newToken.assetCode,
                "serialNumber" to newToken.serialNumber,
                "accessoriesIncluded" to newToken.accessoriesIncluded,
                "senderNotes" to newToken.senderNotes
            )
            val res = AppsScriptService.syncToWorkspace("SHIPPING_DISPATCH", payload, user, sheetName = "Shipping")
            withContext(Dispatchers.Main) {
                _shippingTokens.value = _shippingTokens.value.map {
                    if (it.id == newToken.id) it.copy(syncState = if (res.success) "Synced to Sheet" else "Pending / Retry") else it
                }
                persistStateAsync()
            }
        }
        appendWorkLogEntry(
            department = newToken.department.ifBlank { "Biomedical Store" },
            actionType = "SHIPPING_DISPATCH",
            details = "Dispatched ${newToken.tokenNumber}: ${newToken.equipmentName} (${newToken.direction})",
            sync = false
        )
    }

    fun receiveShippingToken(tokenId: String, queries: String) {
        val timeNow = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        _shippingTokens.value = _shippingTokens.value.map {
            if (it.id == tokenId || it.tokenNumber == tokenId) {
                it.copy(status = "RECEIVED", receivedDateTime = timeNow, queriesOrDamage = queries)
            } else it
        }
        persistStateAsync()
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Thiruthani Hospital", "Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            AppsScriptService.syncToWorkspace(
                "SHIPPING_RECEIVE",
                mapOf("token" to tokenId, "queries" to queries, "receivedDateTime" to timeNow),
                user,
                sheetName = "Shipping"
            )
        }
    }

    fun deleteShippingToken(id: String) {
        _shippingTokens.value = _shippingTokens.value.filterNot { it.id == id }
        persistStateAsync()
    }

    // =========================================================================
    // 5. DAILY WORK LOG (ALL DEPARTMENTS + MULTI-PHOTO)
    // =========================================================================

    fun addDailyWorkLogWithPhotos(
        department: String,
        actionType: String,
        details: String,
        hospital: String,
        photoUris: List<Uri>
    ) {
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", hospital, "Engineer")
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val entry = WorkLogEntry(
            id = UUID.randomUUID().toString(),
            dateTime = timeStr,
            date = dateStr,
            department = department,
            user = user.fullName,
            role = user.role,
            hospital = hospital.ifBlank { user.hospitalLocation },
            actionType = actionType,
            details = details,
            photoUrls = emptyList(),
            seniorReview = if (user.role == "Senior Engineer") "Reviewed by Senior" else "Pending Review",
            syncState = "Syncing..."
        )
        _workLogs.value = listOf(entry) + _workLogs.value
        persistStateAsync()

        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { syncStatus = "Syncing..." }
            val resolvedPhotos = mutableListOf<String>()
            var uploadErr = ""

            photoUris.forEachIndexed { idx, uri ->
                val fileName = "biovault_daily_${System.currentTimeMillis()}_$idx.jpg"
                val (localPath, bytes) = AppsScriptService.persistAndPreparePhoto(getApplication(), uri, fileName)
                if (bytes != null) {
                    val (driveUrl, err) = AppsScriptService.uploadPhotoBytes(fileName, "image/jpeg", bytes, user)
                    if (!driveUrl.isNullOrBlank()) {
                        resolvedPhotos.add(driveUrl)
                    } else {
                        if (!localPath.isNullOrBlank()) resolvedPhotos.add(localPath)
                        if (!err.isNullOrBlank()) uploadErr = err
                    }
                } else if (!localPath.isNullOrBlank()) {
                    resolvedPhotos.add(localPath)
                }
            }

            val updatedEntry = entry.copy(photoUrls = resolvedPhotos)
            val payload = mapOf(
                "id" to updatedEntry.id,
                "dateTime" to updatedEntry.dateTime,
                "date" to updatedEntry.date,
                "department" to updatedEntry.department,
                "actionType" to updatedEntry.actionType,
                "details" to updatedEntry.details,
                "hospital" to updatedEntry.hospital,
                "photoUrls" to resolvedPhotos
            )
            val result = AppsScriptService.syncToWorkspace("DAILY_LOG", payload, user, sheetName = "DailyLog")
            FirebaseSyncHelper.mirrorActionSafe("DAILY_LOG", payload, user, "biovault_daily_logs", updatedEntry.id)

            withContext(Dispatchers.Main) {
                _workLogs.value = _workLogs.value.map {
                    if (it.id == updatedEntry.id) {
                        updatedEntry.copy(
                            syncState = if (result.success) "Synced to Sheet" else "Pending / Retry",
                            lastSyncError = uploadErr.ifBlank { if (result.success) "" else result.message }
                        )
                    } else it
                }
                persistStateAsync()
                syncStatus = if (result.success) "Synced to Sheet" else "Pending / Retry"
                lastSyncMessage = if (result.success) {
                    "Daily log for ${entry.department} synced (${resolvedPhotos.size} photo(s))"
                } else {
                    "Daily log saved locally; Sheet sync pending: ${result.message}"
                }
            }
        }
    }

    private fun appendWorkLogEntry(
        department: String,
        actionType: String,
        details: String,
        sync: Boolean = true
    ) {
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val entry = WorkLogEntry(
            id = UUID.randomUUID().toString(),
            dateTime = timeStr,
            date = dateStr,
            department = department,
            user = user.fullName,
            role = user.role,
            hospital = user.hospitalLocation,
            actionType = actionType,
            details = details,
            seniorReview = if (user.role == "Senior Engineer") "Reviewed by Senior" else "Pending Review",
            syncState = if (sync) "Syncing..." else "Synced to Sheet"
        )
        _workLogs.value = listOf(entry) + _workLogs.value
        persistStateAsync()
    }

    fun deleteWorkLog(id: String) {
        _workLogs.value = _workLogs.value.filterNot { it.id == id }
        persistStateAsync()
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            AppsScriptService.syncToWorkspace("DELETE_DAILY_LOG", mapOf("id" to id), user, sheetName = "DailyLog")
            FirebaseSyncHelper.deleteDocSafe("biovault_daily_logs", id)
        }
    }

    // =========================================================================
    // 6. WHATSAPP-STYLE COMMAND CHAT, CONTACTS & PDF SHARING
    // =========================================================================

    fun addTeamContact(name: String, role: String, hospital: String, phone: String) {
        val contact = TeamContact(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            role = role,
            hospital = hospital,
            phoneNumber = phone.trim()
        )
        _teamContacts.value = listOf(contact) + _teamContacts.value
        persistStateAsync()
    }

    fun deleteTeamContact(id: String) {
        _teamContacts.value = _teamContacts.value.filterNot { it.id == id }
        persistStateAsync()
    }

    fun sendChatMessage(text: String, tag: String, pdfUri: Uri?) {
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Junior Engineer")
        val timeNow = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
        val msgId = UUID.randomUUID().toString()

        viewModelScope.launch(Dispatchers.IO) {
            var pdfName = ""
            var pdfPath = ""
            var pdfSize = ""

            if (pdfUri != null) {
                val copied = copyPdfToInternalDir(getApplication(), pdfUri)
                if (copied != null) {
                    pdfName = copied.first
                    pdfPath = copied.second
                    pdfSize = copied.third
                }
            }

            val message = ChatMessage(
                id = msgId,
                senderName = user.fullName,
                senderRole = user.role,
                senderHospital = user.hospitalLocation,
                tag = tag,
                text = text.trim().ifBlank { if (pdfName.isNotBlank()) "Shared PDF Document: $pdfName" else "" },
                timestamp = timeNow,
                pdfFileName = pdfName,
                pdfLocalPath = pdfPath,
                pdfSizeLabel = pdfSize,
                syncState = "Syncing..."
            )

            withContext(Dispatchers.Main) {
                _chatMessages.value = _chatMessages.value + message
                persistStateAsync()
            }

            val payload = mapOf(
                "id" to message.id,
                "tag" to message.tag,
                "text" to message.text,
                "timestamp" to message.timestamp,
                "pdfFileName" to message.pdfFileName,
                "pdfSizeLabel" to message.pdfSizeLabel
            )
            val result = AppsScriptService.syncToWorkspace("CHAT_MESSAGE", payload, user, sheetName = "TeamChat")
            FirebaseSyncHelper.mirrorActionSafe("CHAT_MESSAGE", payload, user, "biovault_team_chat", message.id)

            withContext(Dispatchers.Main) {
                _chatMessages.value = _chatMessages.value.map {
                    if (it.id == msgId) it.copy(syncState = if (result.success) "Synced" else "Local") else it
                }
                persistStateAsync()
            }
        }
    }

    fun acknowledgeChatMessage(messageId: String) {
        val user = currentUser ?: return
        val ackTime = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
        _chatMessages.value = _chatMessages.value.map {
            if (it.id == messageId) it.copy(ackedBy = "${user.fullName} (${user.role})", ackTime = ackTime) else it
        }
        persistStateAsync()
        viewModelScope.launch(Dispatchers.IO) {
            val payload = mapOf("messageId" to messageId, "ackedBy" to user.fullName, "ackTime" to ackTime)
            AppsScriptService.syncToWorkspace("CHAT_ACK", payload, user, sheetName = "TeamChat")
            FirebaseSyncHelper.mirrorActionSafe("CHAT_ACK", payload, user, "biovault_team_chat_acks")
        }
    }

    fun deleteChatMessage(messageId: String) {
        _chatMessages.value = _chatMessages.value.filterNot { it.id == messageId }
        persistStateAsync()
        viewModelScope.launch(Dispatchers.IO) {
            FirebaseSyncHelper.deleteDocSafe("biovault_team_chat", messageId)
        }
    }

    private fun copyPdfToInternalDir(context: Context, uri: Uri): Triple<String, String, String>? {
        return try {
            var displayName = "BioVault_Doc_${System.currentTimeMillis()}.pdf"
            var sizeBytes = 0L

            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                    if (sizeIdx >= 0) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }

            val docsDir = File(context.filesDir, "chat_docs").apply { mkdirs() }
            val safeFileName = "${System.currentTimeMillis()}_${displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
            val outFile = File(docsDir, safeFileName)

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            val actualBytes = if (sizeBytes > 0) sizeBytes else outFile.length()
            val sizeLabel = when {
                actualBytes >= 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", actualBytes / (1024f * 1024f))
                actualBytes >= 1024 -> "${actualBytes / 1024} KB"
                else -> "$actualBytes B"
            }

            Triple(displayName, outFile.absolutePath, sizeLabel)
        } catch (t: Throwable) {
            Log.e("BioVaultVM", "Failed to copy PDF attachment", t)
            null
        }
    }
}
