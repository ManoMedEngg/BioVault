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
    val syncState: String = "Pending",
    val lastSyncError: String = ""
)

data class StockReceivedRecord(
    val id: String = "",
    val sNo: Int = 1,
    val department: String = "",
    val vendor: String = "",
    val contactPerson: String = "",
    val contactNumber: String = "",
    val product: String = "",
    val quantity: Int = 0,
    val receivedDate: String = "",
    val syncState: String = "Pending",
    val lastSyncError: String = ""
)

data class StockGivenRecord(
    val id: String = "",
    val sNo: Int = 1,
    val equipment: String = "",
    val department: String = "",
    val quantity: Int = 0,
    val givenOn: String = "",
    val receivedBy: String = "",
    val syncState: String = "Pending",
    val lastSyncError: String = ""
)

data class StockMaintenanceRow(
    val equipmentName: String,
    val department: String,
    val quantityReceived: Int,
    val quantityGiven: Int
) {
    val balanceInStock: Int get() = (quantityReceived - quantityGiven).coerceAtLeast(0)
    val stockStatus: String
        get() = when {
            balanceInStock > 2 -> "In Stock"
            balanceInStock in 1..2 -> "Low Stock"
            else -> "Out of Stock"
        }
}

data class StatusLogItem(
    val id: String = "",
    val logId: String = "",
    val dateTime: String = "",
    val activityType: String = "Breakdown",
    val department: String = "",
    val equipmentName: String = "",
    val assetCode: String = "",
    val serialNumber: String = "",
    val equipmentCondition: String = "Working",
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
    val status: String = "IN-TRANSIT",
    val receivedDateTime: String = "",
    val queriesOrDamage: String = "",
    val syncState: String = "Pending"
)

data class WorkLogEntry(
    val id: String = "",
    val dateTime: String = "",
    val date: String = "",
    val docDate: String = "", // DD-MM-YYYY for One Day = One Page Google Doc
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
    val email: String = "",
    val role: String = "Senior Engineer",
    val hospital: String = "Thiruthani Hospital",
    val phoneNumber: String = "",
    val isRegisteredEngineer: Boolean = false
)

data class ChatMessage(
    val id: String = "",
    val senderName: String = "",
    val senderRole: String = "",
    val senderHospital: String = "",
    val tag: String = "NORMAL",
    val text: String = "",
    val timestamp: String = "",
    val pdfFileName: String = "",
    val pdfLocalPath: String = "",
    val pdfSizeLabel: String = "",
    val ackedBy: String = "",
    val ackTime: String = "",
    val syncState: String = "Pending"
)
