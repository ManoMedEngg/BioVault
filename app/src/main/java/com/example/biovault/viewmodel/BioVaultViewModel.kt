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
import com.example.biovault.ui.theme.AppFontSize
import com.example.biovault.ui.theme.AppFontStyle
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

    var fontSize by mutableStateOf(AppFontSize.NORMAL)
        private set

    var fontStyle by mutableStateOf(AppFontStyle.CLEAN_SANS)
        private set

    fun updateThemeMode(mode: AppThemeMode) {
        themeMode = mode
        viewModelScope.launch(Dispatchers.IO) { securePrefs.saveThemeMode(mode) }
    }

    fun updateFontSize(size: AppFontSize) {
        fontSize = size
        viewModelScope.launch(Dispatchers.IO) { securePrefs.saveFontSize(size) }
    }

    fun updateFontStyle(style: AppFontStyle) {
        fontStyle = style
        viewModelScope.launch(Dispatchers.IO) { securePrefs.saveFontStyle(style) }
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

    val isSeniorEngineer: Boolean
        get() = currentUser?.role?.equals("Senior Engineer", ignoreCase = true) == true

    fun canStartVoiceOrVideoCall(): Boolean {
        if (!isSeniorEngineer) {
            lastSyncMessage = "Only Senior Engineer can send messages or start calls"
            return false
        }
        return true
    }

    var isLocked by mutableStateOf(false)
        private set

    var needsPinSetup by mutableStateOf(false)
        private set

    var savedPin by mutableStateOf<String?>(null)
        private set

    var biometricEnabled by mutableStateOf(true)
        private set

    // Prevents LockScreen from appearing when returning from system Camera/Gallery/PDF Picker
    @Volatile
    var suppressNextAutoLock: Boolean = false
        private set

    fun markExternalPickerLaunched() {
        suppressNextAutoLock = true
    }

    fun clearExternalPickerLockSuppression() {
        suppressNextAutoLock = false
    }

    private val _equipmentList = mutableStateOf<List<EquipmentItem>>(emptyList())
    val equipmentList: List<EquipmentItem> get() = _equipmentList.value

    private val _stockReceivedList = mutableStateOf<List<StockReceivedRecord>>(emptyList())
    val stockReceivedList: List<StockReceivedRecord> get() = _stockReceivedList.value

    private val _stockGivenList = mutableStateOf<List<StockGivenRecord>>(emptyList())
    val stockGivenList: List<StockGivenRecord> get() = _stockGivenList.value

    val stockMaintenanceList: List<StockMaintenanceRow>
        get() {
            val recMap = _stockReceivedList.value.groupBy { it.product.trim() }
            val givMap = _stockGivenList.value.groupBy { it.equipment.trim() }
            val allNames = (recMap.keys + givMap.keys).filter { it.isNotBlank() }.distinct()
            return allNames.map { prod ->
                val recs = recMap[prod].orEmpty()
                val givs = givMap[prod].orEmpty()
                val dept = recs.firstOrNull { it.department.isNotBlank() }?.department
                    ?: givs.firstOrNull { it.department.isNotBlank() }?.department
                    ?: "Biomedical Store"
                StockMaintenanceRow(
                    equipmentName = prod,
                    department = dept,
                    quantityReceived = recs.sumOf { it.quantity },
                    quantityGiven = givs.sumOf { it.quantity }
                )
            }
        }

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

    private var lastDailyDocDate: String = ""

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
                    fontSize = session.fontSize
                    fontStyle = session.fontStyle
                    currentUser = session.user
                    savedPin = session.savedPin
                    biometricEnabled = session.biometricEnabled

                    _equipmentList.value = data.equipment
                    _stockReceivedList.value = data.stockReceived
                    _stockGivenList.value = data.stockGiven
                    _statusLogs.value = data.statusLogs
                    _shippingTokens.value = data.shippingTokens
                    _workLogs.value = data.workLogs
                    _teamContacts.value = data.teamContacts
                    _chatMessages.value = data.chatMessages
                    lastDailyDocDate = data.lastDailyDocDate

                    // Ensure currently logged-in user is also present in Team Contacts
                    session.user?.let { upsertEngineerContact(it, syncRemote = false) }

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
            stockReceived = _stockReceivedList.value,
            stockGiven = _stockGivenList.value,
            statusLogs = _statusLogs.value,
            shippingTokens = _shippingTokens.value,
            workLogs = _workLogs.value,
            teamContacts = _teamContacts.value,
            chatMessages = _chatMessages.value,
            lastDailyDocDate = lastDailyDocDate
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
        needsPinSetup = (savedPin == null)
        isLocked = false
        viewModelScope.launch(Dispatchers.IO) {
            securePrefs.saveUser(profile)
        }
        // Auto-save logged-in engineer into Team Contacts for direct calling
        upsertEngineerContact(profile, syncRemote = true)
    }

    private fun upsertEngineerContact(profile: UserProfile, syncRemote: Boolean) {
        val cleanPhone = profile.mobileNumber.trim()
        val existing = _teamContacts.value.find {
            (it.email.isNotBlank() && it.email.equals(profile.email.trim(), ignoreCase = true)) ||
                (cleanPhone.isNotBlank() && it.phoneNumber.trim() == cleanPhone) ||
                (it.isRegisteredEngineer && it.name.equals(profile.fullName.trim(), ignoreCase = true))
        }
        val contact = TeamContact(
            id = existing?.id ?: UUID.randomUUID().toString(),
            name = profile.fullName.trim(),
            email = profile.email.trim(),
            role = profile.role,
            hospital = profile.hospitalLocation,
            phoneNumber = cleanPhone.ifBlank { existing?.phoneNumber ?: "" },
            isRegisteredEngineer = true
        )
        _teamContacts.value = if (existing != null) {
            _teamContacts.value.map { if (it.id == existing.id) contact else it }
        } else {
            listOf(contact) + _teamContacts.value
        }
        persistStateAsync()

        if (syncRemote) {
            viewModelScope.launch(Dispatchers.IO) {
                val payload = mapOf(
                    "id" to contact.id,
                    "name" to contact.name,
                    "email" to contact.email,
                    "role" to contact.role,
                    "hospital" to contact.hospital,
                    "phoneNumber" to contact.phoneNumber,
                    "mobileNumber" to contact.phoneNumber,
                    "isRegisteredEngineer" to true
                )
                AppsScriptService.syncToWorkspace("UPSERT_CONTACT", payload, profile, sheetName = "Contacts")
                FirebaseSyncHelper.mirrorActionSafe("UPSERT_CONTACT", payload, profile, "biovault_contacts", contact.id)
            }
        }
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

    fun updatePinAndBiometric(newPin: String, biometric: Boolean) {
        savedPin = newPin
        biometricEnabled = biometric
        viewModelScope.launch(Dispatchers.IO) {
            securePrefs.savePinConfig(newPin, biometric)
        }
    }

    fun toggleBiometricOnly(enabled: Boolean) {
        biometricEnabled = enabled
        val pin = savedPin ?: return
        viewModelScope.launch(Dispatchers.IO) {
            securePrefs.savePinConfig(pin, enabled)
        }
    }

    fun lockApp() {
        if (suppressNextAutoLock) return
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
    // 1. EQUIPMENT MASTER + GOOGLE SHEETS SYNC
    // =========================================================================

    fun addEquipment(item: EquipmentItem) {
        if (isSeniorEngineer) return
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
    }

    fun updateEquipment(updated: EquipmentItem) {
        if (isSeniorEngineer) return
        val syncingItem = updated.copy(syncState = "Syncing...", lastSyncError = "")
        _equipmentList.value = _equipmentList.value.map { if (it.id == updated.id) syncingItem else it }
        persistStateAsync()
        syncEquipmentItem(syncingItem, action = "UPDATE_EQUIPMENT")
    }

    fun retryEquipmentSync(id: String) {
        if (isSeniorEngineer) return
        val item = _equipmentList.value.find { it.id == id } ?: return
        val syncingItem = item.copy(syncState = "Syncing...", lastSyncError = "")
        _equipmentList.value = _equipmentList.value.map { if (it.id == id) syncingItem else it }
        persistStateAsync()
        syncEquipmentItem(syncingItem, action = "ADD_EQUIPMENT")
    }

    fun deleteEquipment(id: String) {
        if (isSeniorEngineer) return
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
            val result = AppsScriptService.syncToWorkspace(action, payload, user, sheetName = "Equipment")
            FirebaseSyncHelper.mirrorActionSafe(action, payload, user, "biovault_equipment", item.id)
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
                    "Sheet sync failed (${result.message}). Saved locally — tap Retry."
                }
            }
        }
    }

    // =========================================================================
    // 2. STOCK MAINTENANCE: 3-TAB FORMAT (Materials Resived / Material Given / Stock Maintenance)
    // =========================================================================

    fun addStockReceivedRecord(
        department: String,
        vendor: String,
        contactPerson: String,
        contactNumber: String,
        product: String,
        quantity: Int,
        receivedDate: String
    ) {
        if (isSeniorEngineer) return
        val nextSNo = (_stockReceivedList.value.maxOfOrNull { it.sNo } ?: 0) + 1
        val record = StockReceivedRecord(
            id = UUID.randomUUID().toString(),
            sNo = nextSNo,
            department = department.trim(),
            vendor = vendor.trim(),
            contactPerson = contactPerson.trim(),
            contactNumber = contactNumber.trim(),
            product = product.trim(),
            quantity = quantity.coerceAtLeast(1),
            receivedDate = receivedDate.trim(),
            syncState = "Syncing..."
        )
        _stockReceivedList.value = _stockReceivedList.value + record
        persistStateAsync()
        syncStockReceivedRecord(record)
    }

    fun retryStockReceivedSync(id: String) {
        if (isSeniorEngineer) return
        val rec = _stockReceivedList.value.find { it.id == id } ?: return
        _stockReceivedList.value = _stockReceivedList.value.map { if (it.id == id) it.copy(syncState = "Syncing...", lastSyncError = "") else it }
        persistStateAsync()
        syncStockReceivedRecord(rec)
    }

    private fun syncStockReceivedRecord(record: StockReceivedRecord) {
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        val summaryRow = stockMaintenanceList.find { it.equipmentName.equals(record.product, ignoreCase = true) }
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { syncStatus = "Syncing..." }
            val payload = mapOf(
                "id" to record.id,
                "sNo" to record.sNo,
                "department" to record.department,
                "vendor" to record.vendor,
                "contactPerson" to record.contactPerson,
                "contactNumber" to record.contactNumber,
                "product" to record.product,
                "quantity" to record.quantity,
                "receivedDate" to record.receivedDate,
                "maintenanceSheet" to "Stock Maintenance",
                "maintenanceRow" to mapOf(
                    "equipmentName" to (summaryRow?.equipmentName ?: record.product),
                    "quantityReceived" to (summaryRow?.quantityReceived ?: record.quantity),
                    "quantityGiven" to (summaryRow?.quantityGiven ?: 0),
                    "balanceInStock" to (summaryRow?.balanceInStock ?: record.quantity),
                    "stockStatus" to (summaryRow?.stockStatus ?: "In Stock")
                )
            )
            val result = AppsScriptService.syncToWorkspace("ADD_STOCK_RECEIVED", payload, user, sheetName = "Materials Resived")
            FirebaseSyncHelper.mirrorActionSafe("ADD_STOCK_RECEIVED", payload, user, "biovault_stock_received", record.id)
            withContext(Dispatchers.Main) {
                _stockReceivedList.value = _stockReceivedList.value.map {
                    if (it.id == record.id) {
                        it.copy(
                            syncState = if (result.success) "Synced to Sheet" else "Pending / Retry",
                            lastSyncError = if (result.success) "" else result.message
                        )
                    } else it
                }
                persistStateAsync()
                syncStatus = if (result.success) "Synced to Sheet" else "Pending / Retry"
                lastSyncMessage = if (result.success) {
                    "Saved '${record.product}' to Materials Resived & updated Stock Maintenance"
                } else {
                    "Saved locally; Sheet sync pending: ${result.message}"
                }
            }
        }
    }

    fun deleteStockReceivedRecord(id: String) {
        if (isSeniorEngineer) return
        val target = _stockReceivedList.value.find { it.id == id } ?: return
        _stockReceivedList.value = _stockReceivedList.value.filterNot { it.id == id }
        persistStateAsync()
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            AppsScriptService.syncToWorkspace(
                "DELETE_STOCK_RECEIVED",
                mapOf("id" to id, "product" to target.product, "sNo" to target.sNo),
                user,
                sheetName = "Materials Resived"
            )
            FirebaseSyncHelper.deleteDocSafe("biovault_stock_received", id)
        }
    }

    fun addStockGivenRecord(
        equipment: String,
        department: String,
        quantity: Int,
        givenOn: String,
        receivedBy: String
    ) {
        if (isSeniorEngineer) return
        val nextSNo = (_stockGivenList.value.maxOfOrNull { it.sNo } ?: 0) + 1
        val record = StockGivenRecord(
            id = UUID.randomUUID().toString(),
            sNo = nextSNo,
            equipment = equipment.trim(),
            department = department.trim(),
            quantity = quantity.coerceAtLeast(1),
            givenOn = givenOn.trim(),
            receivedBy = receivedBy.trim(),
            syncState = "Syncing..."
        )
        _stockGivenList.value = _stockGivenList.value + record
        persistStateAsync()
        syncStockGivenRecord(record)
    }

    fun retryStockGivenSync(id: String) {
        if (isSeniorEngineer) return
        val rec = _stockGivenList.value.find { it.id == id } ?: return
        _stockGivenList.value = _stockGivenList.value.map { if (it.id == id) it.copy(syncState = "Syncing...", lastSyncError = "") else it }
        persistStateAsync()
        syncStockGivenRecord(rec)
    }

    private fun syncStockGivenRecord(record: StockGivenRecord) {
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        val summaryRow = stockMaintenanceList.find { it.equipmentName.equals(record.equipment, ignoreCase = true) }
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { syncStatus = "Syncing..." }
            val payload = mapOf(
                "id" to record.id,
                "sNo" to record.sNo,
                "equipment" to record.equipment,
                "department" to record.department,
                "quantity" to record.quantity,
                "givenOn" to record.givenOn,
                "receivedBy" to record.receivedBy,
                "maintenanceSheet" to "Stock Maintenance",
                "maintenanceRow" to mapOf(
                    "equipmentName" to (summaryRow?.equipmentName ?: record.equipment),
                    "quantityReceived" to (summaryRow?.quantityReceived ?: 0),
                    "quantityGiven" to (summaryRow?.quantityGiven ?: record.quantity),
                    "balanceInStock" to (summaryRow?.balanceInStock ?: 0),
                    "stockStatus" to (summaryRow?.stockStatus ?: "Out of Stock")
                )
            )
            val result = AppsScriptService.syncToWorkspace("ADD_STOCK_GIVEN", payload, user, sheetName = "Material Given")
            FirebaseSyncHelper.mirrorActionSafe("ADD_STOCK_GIVEN", payload, user, "biovault_stock_given", record.id)
            withContext(Dispatchers.Main) {
                _stockGivenList.value = _stockGivenList.value.map {
                    if (it.id == record.id) {
                        it.copy(
                            syncState = if (result.success) "Synced to Sheet" else "Pending / Retry",
                            lastSyncError = if (result.success) "" else result.message
                        )
                    } else it
                }
                persistStateAsync()
                syncStatus = if (result.success) "Synced to Sheet" else "Pending / Retry"
                lastSyncMessage = if (result.success) {
                    "Issued '${record.equipment}' to Material Given & updated Stock Maintenance"
                } else {
                    "Saved locally; Sheet sync pending: ${result.message}"
                }
            }
        }
    }

    fun deleteStockGivenRecord(id: String) {
        if (isSeniorEngineer) return
        val target = _stockGivenList.value.find { it.id == id } ?: return
        _stockGivenList.value = _stockGivenList.value.filterNot { it.id == id }
        persistStateAsync()
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            AppsScriptService.syncToWorkspace(
                "DELETE_STOCK_GIVEN",
                mapOf("id" to id, "equipment" to target.equipment, "sNo" to target.sNo),
                user,
                sheetName = "Material Given"
            )
            FirebaseSyncHelper.deleteDocSafe("biovault_stock_given", id)
        }
    }

    // =========================================================================
    // 3. EQUIPMENT STATUS & CAMERA/GALLERY PHOTOS
    // =========================================================================

    fun addStatusLogWithPhotos(log: StatusLogItem, photoUris: List<Uri>) {
        if (isSeniorEngineer) return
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
                    uploadErrorMsg.isNotBlank() -> "Status synced; photo saved locally ($uploadErrorMsg)"
                    else -> "Status synced with ${resolvedPhotoRefs.size} photo(s)"
                }
            }
        }
    }

    fun addSeniorComment(logId: String, comment: String) {
        if (isSeniorEngineer) return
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
        if (isSeniorEngineer) return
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
        if (isSeniorEngineer) return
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
    }

    fun receiveShippingToken(tokenId: String, queries: String) {
        if (isSeniorEngineer) return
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
        if (isSeniorEngineer) return
        _shippingTokens.value = _shippingTokens.value.filterNot { it.id == id }
        persistStateAsync()
    }

    // =========================================================================
    // 5. DAILY WORK LOG (ONE DAY = ONE PAGE GOOGLE DOC + MULTI-PHOTO)
    // =========================================================================

    fun addDailyWorkLogWithPhotos(
        department: String,
        actionType: String,
        details: String,
        hospital: String,
        photoUris: List<Uri>
    ) {
        if (isSeniorEngineer) return
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", hospital, "Engineer")
        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
        val docDateStr = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(now)
        val timeStr = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(now)
        val isNewDay = lastDailyDocDate != docDateStr
        lastDailyDocDate = docDateStr

        val entry = WorkLogEntry(
            id = UUID.randomUUID().toString(),
            dateTime = timeStr,
            date = dateStr,
            docDate = docDateStr,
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
                "docDate" to docDateStr,
                "oneDayOnePage" to true,
                "isNewDay" to isNewDay,
                "docHeading" to "$docDateStr | ${updatedEntry.hospital} | Engineer: ${updatedEntry.user} (${updatedEntry.role})",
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
                            syncState = if (result.success) "Synced to Doc/Sheet" else "Pending / Retry",
                            lastSyncError = uploadErr.ifBlank { if (result.success) "" else result.message }
                        )
                    } else it
                }
                persistStateAsync()
                syncStatus = if (result.success) "Synced to Sheet" else "Pending / Retry"
                lastSyncMessage = if (result.success) {
                    "Daily log for $docDateStr (${entry.department}) synced (${resolvedPhotos.size} photo(s))"
                } else {
                    "Daily log saved locally; sync pending: ${result.message}"
                }
            }
        }
    }

    fun deleteWorkLog(id: String) {
        if (isSeniorEngineer) return
        _workLogs.value = _workLogs.value.filterNot { it.id == id }
        persistStateAsync()
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Engineer")
        viewModelScope.launch(Dispatchers.IO) {
            AppsScriptService.syncToWorkspace("DELETE_DAILY_LOG", mapOf("id" to id), user, sheetName = "DailyLog")
            FirebaseSyncHelper.deleteDocSafe("biovault_daily_logs", id)
        }
    }

    // =========================================================================
    // 6. WHATSAPP-STYLE COMMAND CHAT, REGISTERED CONTACTS & PDF SHARING
    // =========================================================================

    fun addTeamContact(name: String, role: String, hospital: String, phone: String) {
        if (!isSeniorEngineer) return
        val contact = TeamContact(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            email = "",
            role = role,
            hospital = hospital,
            phoneNumber = phone.trim(),
            isRegisteredEngineer = false
        )
        _teamContacts.value = listOf(contact) + _teamContacts.value
        persistStateAsync()
        val user = currentUser ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val payload = mapOf(
                "id" to contact.id,
                "name" to contact.name,
                "role" to contact.role,
                "hospital" to contact.hospital,
                "phoneNumber" to contact.phoneNumber,
                "isRegisteredEngineer" to false
            )
            AppsScriptService.syncToWorkspace("UPSERT_CONTACT", payload, user, sheetName = "Contacts")
            FirebaseSyncHelper.mirrorActionSafe("UPSERT_CONTACT", payload, user, "biovault_contacts", contact.id)
        }
    }

    fun deleteTeamContact(id: String) {
        if (!isSeniorEngineer) return
        _teamContacts.value = _teamContacts.value.filterNot { it.id == id }
        persistStateAsync()
        viewModelScope.launch(Dispatchers.IO) {
            FirebaseSyncHelper.deleteDocSafe("biovault_contacts", id)
        }
    }

    fun sendChatMessage(text: String, tag: String, pdfUri: Uri?) {
        if (!isSeniorEngineer) {
            lastSyncMessage = "Only Senior Engineer can send messages or start calls"
            return
        }
        val user = currentUser ?: UserProfile("Engineer", "eng@biovault.app", "", "Sholingur Hospital", "Senior Engineer")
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
        if (!isSeniorEngineer) return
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
