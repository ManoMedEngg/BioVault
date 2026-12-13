package com.example.biovault.data

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class PersistedAppState(
    val equipment: List<EquipmentItem> = emptyList(),
    val stockReceived: List<StockReceivedRecord> = emptyList(),
    val stockGiven: List<StockGivenRecord> = emptyList(),
    val statusLogs: List<StatusLogItem> = emptyList(),
    val shippingTokens: List<ShippingToken> = emptyList(),
    val workLogs: List<WorkLogEntry> = emptyList(),
    val teamContacts: List<TeamContact> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val lastDailyDocDate: String = ""
)

class LocalDataStore(context: Context) {
    private val storeFile = File(context.applicationContext.filesDir, "biovault_store_v3.json")

    @Synchronized
    fun load(): PersistedAppState {
        return try {
            if (!storeFile.exists()) return PersistedAppState()
            val raw = storeFile.readText()
            if (raw.isBlank()) return PersistedAppState()
            val root = JSONObject(raw)

            PersistedAppState(
                equipment = parseList(root.optJSONArray("equipment")) { o ->
                    EquipmentItem(
                        id = o.optString("id"),
                        department = o.optString("department"),
                        equipmentName = o.optString("equipmentName"),
                        make = o.optString("make"),
                        model = o.optString("model"),
                        serialNumber = o.optString("serialNumber"),
                        assetCode = o.optString("assetCode"),
                        hospital = o.optString("hospital", "Sholingur Hospital"),
                        syncState = o.optString("syncState", "Pending / Retry"),
                        lastSyncError = o.optString("lastSyncError", "")
                    )
                },
                stockReceived = parseList(root.optJSONArray("stockReceived")) { o ->
                    StockReceivedRecord(
                        id = o.optString("id"),
                        sNo = o.optInt("sNo", 1),
                        department = o.optString("department"),
                        vendor = o.optString("vendor"),
                        contactPerson = o.optString("contactPerson"),
                        contactNumber = o.optString("contactNumber"),
                        product = o.optString("product"),
                        quantity = o.optInt("quantity", 0),
                        receivedDate = o.optString("receivedDate"),
                        syncState = o.optString("syncState", "Pending / Retry"),
                        lastSyncError = o.optString("lastSyncError", "")
                    )
                },
                stockGiven = parseList(root.optJSONArray("stockGiven")) { o ->
                    StockGivenRecord(
                        id = o.optString("id"),
                        sNo = o.optInt("sNo", 1),
                        equipment = o.optString("equipment"),
                        department = o.optString("department"),
                        quantity = o.optInt("quantity", 0),
                        givenOn = o.optString("givenOn"),
                        receivedBy = o.optString("receivedBy"),
                        syncState = o.optString("syncState", "Pending / Retry"),
                        lastSyncError = o.optString("lastSyncError", "")
                    )
                },
                statusLogs = parseList(root.optJSONArray("statusLogs")) { o ->
                    StatusLogItem(
                        id = o.optString("id"),
                        logId = o.optString("logId"),
                        dateTime = o.optString("dateTime"),
                        activityType = o.optString("activityType"),
                        department = o.optString("department"),
                        equipmentName = o.optString("equipmentName"),
                        assetCode = o.optString("assetCode"),
                        serialNumber = o.optString("serialNumber"),
                        equipmentCondition = o.optString("equipmentCondition"),
                        issueOrWorkDone = o.optString("issueOrWorkDone"),
                        sparePartsUsed = o.optString("sparePartsUsed"),
                        nextDueDate = o.optString("nextDueDate"),
                        photoUrls = parseStringArray(o.optJSONArray("photoUrls")),
                        seniorComment = o.optString("seniorComment"),
                        syncState = o.optString("syncState", "Pending / Retry"),
                        lastSyncError = o.optString("lastSyncError", "")
                    )
                },
                shippingTokens = parseList(root.optJSONArray("shippingTokens")) { o ->
                    ShippingToken(
                        id = o.optString("id"),
                        tokenNumber = o.optString("tokenNumber"),
                        direction = o.optString("direction"),
                        department = o.optString("department"),
                        equipmentName = o.optString("equipmentName"),
                        serialNumber = o.optString("serialNumber"),
                        assetCode = o.optString("assetCode"),
                        accessoriesIncluded = o.optString("accessoriesIncluded"),
                        senderNotes = o.optString("senderNotes"),
                        sentDateTime = o.optString("sentDateTime"),
                        status = o.optString("status", "IN-TRANSIT"),
                        receivedDateTime = o.optString("receivedDateTime"),
                        queriesOrDamage = o.optString("queriesOrDamage"),
                        syncState = o.optString("syncState", "Pending / Retry")
                    )
                },
                workLogs = parseList(root.optJSONArray("workLogs")) { o ->
                    WorkLogEntry(
                        id = o.optString("id"),
                        dateTime = o.optString("dateTime"),
                        date = o.optString("date"),
                        docDate = o.optString("docDate"),
                        department = o.optString("department"),
                        user = o.optString("user"),
                        role = o.optString("role"),
                        hospital = o.optString("hospital"),
                        actionType = o.optString("actionType"),
                        details = o.optString("details"),
                        photoUrls = parseStringArray(o.optJSONArray("photoUrls")),
                        seniorReview = o.optString("seniorReview"),
                        syncState = o.optString("syncState", "Pending / Retry"),
                        lastSyncError = o.optString("lastSyncError", "")
                    )
                },
                teamContacts = parseList(root.optJSONArray("teamContacts")) { o ->
                    TeamContact(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        email = o.optString("email"),
                        role = o.optString("role"),
                        hospital = o.optString("hospital"),
                        phoneNumber = o.optString("phoneNumber"),
                        isRegisteredEngineer = o.optBoolean("isRegisteredEngineer", false)
                    )
                },
                chatMessages = parseList(root.optJSONArray("chatMessages")) { o ->
                    ChatMessage(
                        id = o.optString("id"),
                        senderName = o.optString("senderName"),
                        senderRole = o.optString("senderRole"),
                        senderHospital = o.optString("senderHospital"),
                        tag = o.optString("tag", "NORMAL"),
                        text = o.optString("text"),
                        timestamp = o.optString("timestamp"),
                        pdfFileName = o.optString("pdfFileName"),
                        pdfLocalPath = o.optString("pdfLocalPath"),
                        pdfSizeLabel = o.optString("pdfSizeLabel"),
                        ackedBy = o.optString("ackedBy"),
                        ackTime = o.optString("ackTime"),
                        syncState = o.optString("syncState", "Pending / Retry")
                    )
                },
                lastDailyDocDate = root.optString("lastDailyDocDate", "")
            )
        } catch (t: Throwable) {
            Log.e("LocalDataStore", "Failed to load local store; returning empty state", t)
            PersistedAppState()
        }
    }

    @Synchronized
    fun save(state: PersistedAppState) {
        try {
            val root = JSONObject().apply {
                put("lastDailyDocDate", state.lastDailyDocDate)
                put("equipment", JSONArray().apply {
                    state.equipment.forEach { e ->
                        put(JSONObject().apply {
                            put("id", e.id)
                            put("department", e.department)
                            put("equipmentName", e.equipmentName)
                            put("make", e.make)
                            put("model", e.model)
                            put("serialNumber", e.serialNumber)
                            put("assetCode", e.assetCode)
                            put("hospital", e.hospital)
                            put("syncState", e.syncState)
                            put("lastSyncError", e.lastSyncError)
                        })
                    }
                })
                put("stockReceived", JSONArray().apply {
                    state.stockReceived.forEach { s ->
                        put(JSONObject().apply {
                            put("id", s.id)
                            put("sNo", s.sNo)
                            put("department", s.department)
                            put("vendor", s.vendor)
                            put("contactPerson", s.contactPerson)
                            put("contactNumber", s.contactNumber)
                            put("product", s.product)
                            put("quantity", s.quantity)
                            put("receivedDate", s.receivedDate)
                            put("syncState", s.syncState)
                            put("lastSyncError", s.lastSyncError)
                        })
                    }
                })
                put("stockGiven", JSONArray().apply {
                    state.stockGiven.forEach { g ->
                        put(JSONObject().apply {
                            put("id", g.id)
                            put("sNo", g.sNo)
                            put("equipment", g.equipment)
                            put("department", g.department)
                            put("quantity", g.quantity)
                            put("givenOn", g.givenOn)
                            put("receivedBy", g.receivedBy)
                            put("syncState", g.syncState)
                            put("lastSyncError", g.lastSyncError)
                        })
                    }
                })
                put("statusLogs", JSONArray().apply {
                    state.statusLogs.forEach { l ->
                        put(JSONObject().apply {
                            put("id", l.id)
                            put("logId", l.logId)
                            put("dateTime", l.dateTime)
                            put("activityType", l.activityType)
                            put("department", l.department)
                            put("equipmentName", l.equipmentName)
                            put("assetCode", l.assetCode)
                            put("serialNumber", l.serialNumber)
                            put("equipmentCondition", l.equipmentCondition)
                            put("issueOrWorkDone", l.issueOrWorkDone)
                            put("sparePartsUsed", l.sparePartsUsed)
                            put("nextDueDate", l.nextDueDate)
                            put("photoUrls", JSONArray(l.photoUrls))
                            put("seniorComment", l.seniorComment)
                            put("syncState", l.syncState)
                            put("lastSyncError", l.lastSyncError)
                        })
                    }
                })
                put("shippingTokens", JSONArray().apply {
                    state.shippingTokens.forEach { s ->
                        put(JSONObject().apply {
                            put("id", s.id)
                            put("tokenNumber", s.tokenNumber)
                            put("direction", s.direction)
                            put("department", s.department)
                            put("equipmentName", s.equipmentName)
                            put("serialNumber", s.serialNumber)
                            put("assetCode", s.assetCode)
                            put("accessoriesIncluded", s.accessoriesIncluded)
                            put("senderNotes", s.senderNotes)
                            put("sentDateTime", s.sentDateTime)
                            put("status", s.status)
                            put("receivedDateTime", s.receivedDateTime)
                            put("queriesOrDamage", s.queriesOrDamage)
                            put("syncState", s.syncState)
                        })
                    }
                })
                put("workLogs", JSONArray().apply {
                    state.workLogs.forEach { w ->
                        put(JSONObject().apply {
                            put("id", w.id)
                            put("dateTime", w.dateTime)
                            put("date", w.date)
                            put("docDate", w.docDate)
                            put("department", w.department)
                            put("user", w.user)
                            put("role", w.role)
                            put("hospital", w.hospital)
                            put("actionType", w.actionType)
                            put("details", w.details)
                            put("photoUrls", JSONArray(w.photoUrls))
                            put("seniorReview", w.seniorReview)
                            put("syncState", w.syncState)
                            put("lastSyncError", w.lastSyncError)
                        })
                    }
                })
                put("teamContacts", JSONArray().apply {
                    state.teamContacts.forEach { c ->
                        put(JSONObject().apply {
                            put("id", c.id)
                            put("name", c.name)
                            put("email", c.email)
                            put("role", c.role)
                            put("hospital", c.hospital)
                            put("phoneNumber", c.phoneNumber)
                            put("isRegisteredEngineer", c.isRegisteredEngineer)
                        })
                    }
                })
                put("chatMessages", JSONArray().apply {
                    state.chatMessages.forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("senderName", m.senderName)
                            put("senderRole", m.senderRole)
                            put("senderHospital", m.senderHospital)
                            put("tag", m.tag)
                            put("text", m.text)
                            put("timestamp", m.timestamp)
                            put("pdfFileName", m.pdfFileName)
                            put("pdfLocalPath", m.pdfLocalPath)
                            put("pdfSizeLabel", m.pdfSizeLabel)
                            put("ackedBy", m.ackedBy)
                            put("ackTime", m.ackTime)
                            put("syncState", m.syncState)
                        })
                    }
                })
            }
            storeFile.writeText(root.toString())
        } catch (t: Throwable) {
            Log.e("LocalDataStore", "Failed to save local store", t)
        }
    }

    private fun <T> parseList(arr: JSONArray?, mapper: (JSONObject) -> T): List<T> {
        if (arr == null) return emptyList()
        val list = mutableListOf<T>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(mapper(obj))
        }
        return list
    }

    private fun parseStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "")
            if (s.isNotBlank()) list.add(s)
        }
        return list
    }
}
