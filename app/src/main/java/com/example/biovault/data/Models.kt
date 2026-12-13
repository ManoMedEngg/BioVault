package com.example.biovault.data

val HOSPITAL_DEPARTMENTS = listOf(
    "ICU",
    "OT (Operation Theatre)",
    "NICU / PICU",
    "Dialysis",
    "Emergency / Casualty",
    "Radiology / Imaging",
    "Lab / Pathology",
    "General Ward",
    "Biomedical Store"
)

data class UserProfile(
    val fullName: String = "",
    val email: String = "",
    val mobileNumber: String = "",
    val hospitalLocation: String = "Sholingur Hospital",
    val role: String = "Junior Engineer"
)

data class EquipmentItem(
    val id: String = "",
    val department: String = "",
    val equipmentName: String = "",
    val make: String = "",
    val model: String = "",
    val serialNumber: String = "",
    val assetCode: String = "",
    val hospital: String = "Sholingur Hospital",
    val syncState: String = "Pending", // "Synced to Sheet", "Syncing...", "Pending / Retry"
    val lastSyncError: String = ""
)

data class StockItem(
    val id: String = "",
    val department: String = "",
    val productName: String = "",
    val vendor: String = "",
    val contactPerson: String = "",
    val contactNumber: String = "",
    val receivedQty: Int = 0,
    val givenQty: Int = 0,
    val lastIssuedTo: String = "",
    val lastUpdated: String = "",
    val notes: String = "",
    val syncState: String = "Pending",
    val lastSyncError: String = ""
) {
    val inHandQty: Int get() = (receivedQty - givenQty).coerceAtLeast(0)
}

data class StockTransaction(
    val id: String = "",
    val stockId: String = "",
    val productName: String = "",
    val department: String = "",
    val type: String = "RECEIVED", // "RECEIVED" or "GIVEN"
    val quantity: Int = 0,
    val partyName: String = "", // Vendor or Staff Receiver
    val contactNumber: String = "",
    val date: String = ""
)

data class StatusLogItem(
    val id: String = "",
    val logId: String = "",
    val dateTime: String = "",
    val activityType: String = "Breakdown", // Installation, General Check, PM, Calibration, Breakdown
    val department: String = "",
    val equipmentName: String = "",
    val assetCode: String = "",
    val serialNumber: String = "",
    val equipmentCondition: String = "Working", // Working, Under Observation, Down
    val issueOrWorkDone: String = "",
    val sparePartsUsed: String = "",
    val nextDueDate: String = "",
    val photoUrls: List<String> = emptyList(),
    val seniorComment: String = "",
    val syncState: String = "Pending",
    val lastSyncError: String = ""
)

data class ShippingToken(
    val id: String = "",
    val tokenNumber: String = "",
    val direction: String = "Sholingur -> Thiruthani",
    val department: String = "",
    val equipmentName: String = "",
    val serialNumber: String = "",
    val assetCode: String = "",
    val accessoriesIncluded: String = "",
    val senderNotes: String = "",
    val sentDateTime: String = "",
    val status: String = "IN-TRANSIT", // IN-TRANSIT, RECEIVED
    val receivedDateTime: String = "",
    val queriesOrDamage: String = "",
    val syncState: String = "Pending"
)

data class WorkLogEntry(
    val id: String = "",
    val dateTime: String = "",
    val date: String = "",
    val department: String = "",
    val user: String = "",
    val role: String = "",
    val hospital: String = "",
    val actionType: String = "DAILY_WORK",
    val details: String = "",
    val photoUrls: List<String> = emptyList(),
    val seniorReview: String = "",
    val syncState: String = "Pending",
    val lastSyncError: String = ""
)

data class TeamContact(
    val id: String = "",
    val name: String = "",
    val role: String = "Senior Engineer",
    val hospital: String = "Thiruthani Hospital",
    val phoneNumber: String = ""
)

data class ChatMessage(
    val id: String = "",
    val senderName: String = "",
    val senderRole: String = "",
    val senderHospital: String = "",
    val tag: String = "NORMAL", // NORMAL, COMMAND, URGENT, INSPECTION
    val text: String = "",
    val timestamp: String = "",
    val pdfFileName: String = "",
    val pdfLocalPath: String = "",
    val pdfSizeLabel: String = "",
    val ackedBy: String = "",
    val ackTime: String = "",
    val syncState: String = "Pending"
)
