package com.example.biovault.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.biovault.data.ChatMessage
import com.example.biovault.data.TeamContact
import com.example.biovault.ui.components.ConfirmDeleteDialog
import com.example.biovault.ui.components.EmptyStateCard
import com.example.biovault.ui.components.dialPhoneNumber
import com.example.biovault.ui.components.openOrSharePdf
import com.example.biovault.ui.components.startVideoCall
import com.example.biovault.viewmodel.BioVaultViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamCommandChatScreen(
    viewModel: BioVaultViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val user = viewModel.currentUser
    val isSenior = viewModel.isSeniorEngineer
    val listState = rememberLazyListState()

    var messageText by rememberSaveable { mutableStateOf("") }
    var selectedTag by rememberSaveable { mutableStateOf("NORMAL") }
    var filterMode by remember { mutableStateOf("ALL") }
    var pendingPdfUriString by rememberSaveable { mutableStateOf<String?>(null) }

    var showAddContactDialog by remember { mutableStateOf(false) }
    var showQuickDialDialog by remember { mutableStateOf(false) }
    var showVideoCallDialog by remember { mutableStateOf(false) }
    var pendingDeleteMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var pendingDeleteContact by remember { mutableStateOf<TeamContact?>(null) }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && isSenior) {
            pendingPdfUriString = uri.toString()
        }
    }

    val filteredMessages = remember(viewModel.chatMessages, filterMode) {
        when (filterMode) {
            "ALL" -> viewModel.chatMessages
            "PDF" -> viewModel.chatMessages.filter { it.pdfFileName.isNotBlank() }
            else -> viewModel.chatMessages.filter { it.tag == filterMode }
        }
    }

    LaunchedEffect(filteredMessages.size) {
        if (filteredMessages.isNotEmpty()) {
            listState.animateScrollToItem(filteredMessages.size - 1)
        }
    }

    fun launchVoiceCall(phone: String) {
        if (!viewModel.canStartVoiceOrVideoCall()) {
            scope.launch { snackbarHostState.showSnackbar("Only Senior Engineer can send messages or start calls") }
            return
        }
        dialPhoneNumber(context, phone)
    }

    fun launchVideoCall(contactName: String? = null, meetingUrl: String? = null) {
        if (!viewModel.canStartVoiceOrVideoCall()) {
            scope.launch { snackbarHostState.showSnackbar("Only Senior Engineer can send messages or start calls") }
            return
        }
        startVideoCall(
            context = context,
            contactName = contactName,
            meetingUrl = meetingUrl
        ) { feedback ->
            scope.launch { snackbarHostState.showSnackbar(feedback) }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text("Team Command Chat", fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(
                            text = "${viewModel.teamContacts.size} Contact(s) • ${if (isSenior) "Senior Command & Calls" else "Junior Read & ACK"}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (isSenior) {
                        IconButton(
                            onClick = { showAddContactDialog = true },
                            modifier = Modifier.testTag("chat_add_contact_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = "Add Team Contact")
                        }
                        IconButton(
                            onClick = {
                                if (viewModel.canStartVoiceOrVideoCall()) {
                                    showQuickDialDialog = true
                                }
                            },
                            modifier = Modifier.testTag("chat_voice_call_button")
                        ) {
                            Icon(Icons.Default.Call, contentDescription = "Voice Call Team Member")
                        }
                        IconButton(
                            onClick = {
                                if (viewModel.canStartVoiceOrVideoCall()) {
                                    showVideoCallDialog = true
                                }
                            },
                            modifier = Modifier.testTag("chat_video_call_button")
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = "Video Call Team Member")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            // Registered Team & Saved Contacts Directory Cards
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isSenior) {
                        AssistChip(
                            onClick = { showQuickDialDialog = true },
                            leadingIcon = { Icon(Icons.Default.Call, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(16.dp)) },
                            label = { Text("Voice (${viewModel.teamContacts.size})") }
                        )
                        AssistChip(
                            onClick = { showVideoCallDialog = true },
                            leadingIcon = { Icon(Icons.Default.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)) },
                            label = { Text("Video Call") }
                        )
                        AssistChip(
                            onClick = { showAddContactDialog = true },
                            leadingIcon = { Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("+ Contact") }
                        )
                    }

                    viewModel.teamContacts.forEach { contact ->
                        val shortRole = if (contact.role.contains("Senior", ignoreCase = true)) "Senior" else if (contact.role.contains("Junior", ignoreCase = true)) "Junior" else contact.role
                        val shortHosp = contact.hospital.substringBefore(" ")
                        Surface(
                            color = if (contact.isRegisteredEngineer) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Column {
                                    Text(
                                        text = "${contact.name} • $shortRole",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "$shortHosp • ${contact.phoneNumber.ifBlank { "No number" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                if (isSenior) {
                                    IconButton(
                                        onClick = { launchVoiceCall(contact.phoneNumber) },
                                        modifier = Modifier.testTag("contact_voice_call_${contact.id}")
                                    ) {
                                        Icon(
                                            Icons.Default.Call,
                                            contentDescription = "Voice Call ${contact.name}",
                                            tint = Color(0xFF10B981),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { launchVideoCall(contactName = contact.name) },
                                        modifier = Modifier.testTag("contact_video_call_${contact.id}")
                                    ) {
                                        Icon(
                                            Icons.Default.Videocam,
                                            contentDescription = "Video Call ${contact.name}",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    if (!contact.isRegisteredEngineer) {
                                        IconButton(onClick = { pendingDeleteContact = contact }) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Remove Contact",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Filter Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("ALL" to "All", "COMMAND" to "Commands", "URGENT" to "Urgent", "INSPECTION" to "Inspection", "PDF" to "PDFs").forEach { (key, label) ->
                    FilterChip(
                        selected = filterMode == key,
                        onClick = { filterMode = key },
                        label = { Text(label) }
                    )
                }
            }

            // Chat Feed
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                if (filteredMessages.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyStateCard(
                            icon = Icons.Default.Forum,
                            title = "Team Command Feed Ready",
                            subtitle = if (isSenior) {
                                "Send COMMAND / URGENT instructions, share PDFs, or start Voice and Video Calls above."
                            } else {
                                "Instructions and PDFs sent by Senior Engineer will appear here. Tap ACK / DONE when completed."
                            }
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredMessages, key = { it.id }) { msg ->
                            val isMine = user != null && msg.senderName.equals(user.fullName, ignoreCase = true)
                            ChatMessageBubble(
                                message = msg,
                                isMine = isMine,
                                canDelete = isSenior,
                                onAck = { viewModel.acknowledgeChatMessage(msg.id) },
                                onOpenPdf = { openOrSharePdf(context, msg.pdfLocalPath, msg.pdfFileName, shareMode = false) },
                                onSharePdf = { openOrSharePdf(context, msg.pdfLocalPath, msg.pdfFileName, shareMode = true) },
                                onDelete = { pendingDeleteMessage = msg }
                            )
                        }
                    }
                }
            }

            // Bottom Composer (Senior Only) / Read & ACK Notice (Junior)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                if (isSenior) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("NORMAL", "COMMAND", "URGENT", "INSPECTION").forEach { tag ->
                                FilterChip(
                                    selected = selectedTag == tag,
                                    onClick = { selectedTag = tag },
                                    label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        if (pendingPdfUriString != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                        Text("PDF Attached & Ready to Send", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { pendingPdfUriString = null }, modifier = Modifier.size(24.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove PDF", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    viewModel.markExternalPickerLaunched()
                                    pdfPickerLauncher.launch(arrayOf("application/pdf"))
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("attach_pdf_button")
                            ) {
                                Icon(Icons.Default.AttachFile, contentDescription = "Attach PDF", tint = MaterialTheme.colorScheme.primary)
                            }

                            OutlinedTextField(
                                value = messageText,
                                onValueChange = { messageText = it },
                                placeholder = { Text("Type command, instruction or note...") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_message_input"),
                                shape = RoundedCornerShape(24.dp),
                                maxLines = 4
                            )

                            FilledIconButton(
                                onClick = {
                                    if (messageText.isNotBlank() || pendingPdfUriString != null) {
                                        val pdfUri = pendingPdfUriString?.let { Uri.parse(it) }
                                        viewModel.sendChatMessage(messageText, selectedTag, pdfUri)
                                        messageText = ""
                                        pendingPdfUriString = null
                                        selectedTag = "NORMAL"
                                    }
                                },
                                enabled = messageText.isNotBlank() || pendingPdfUriString != null,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .testTag("chat_send_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Message")
                            }
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .testTag("junior_chat_locked_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "Only Senior Engineer can send messages or start calls",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "You can read instructions, open/download PDFs, and tap ACK / DONE.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isSenior && showAddContactDialog) {
        AddTeamContactDialog(
            onDismiss = { showAddContactDialog = false },
            onSave = { name, role, hospital, phone ->
                viewModel.addTeamContact(name, role, hospital, phone)
                showAddContactDialog = false
            }
        )
    }

    if (isSenior && showQuickDialDialog) {
        QuickDialDialog(
            contacts = viewModel.teamContacts,
            userPhone = user?.mobileNumber.orEmpty(),
            onDismiss = { showQuickDialDialog = false },
            onVoiceDial = { phone ->
                launchVoiceCall(phone)
                showQuickDialDialog = false
            },
            onVideoCall = { contact ->
                launchVideoCall(contactName = contact.name)
                showQuickDialDialog = false
            }
        )
    }

    if (isSenior && showVideoCallDialog) {
        VideoCallDialog(
            contacts = viewModel.teamContacts,
            onDismiss = { showVideoCallDialog = false },
            onStartMeet = { contactName, customLink ->
                launchVideoCall(contactName = contactName, meetingUrl = customLink)
                showVideoCallDialog = false
            }
        )
    }

    if (isSenior) {
        pendingDeleteMessage?.let { msg ->
            ConfirmDeleteDialog(
                title = "Delete Chat Message",
                itemLabel = msg.text.take(40).ifBlank { msg.pdfFileName },
                onConfirm = {
                    viewModel.deleteChatMessage(msg.id)
                    pendingDeleteMessage = null
                },
                onDismiss = { pendingDeleteMessage = null }
            )
        }

        pendingDeleteContact?.let { contact ->
            ConfirmDeleteDialog(
                title = "Remove Team Contact",
                itemLabel = "${contact.name} (${contact.phoneNumber})",
                onConfirm = {
                    viewModel.deleteTeamContact(contact.id)
                    pendingDeleteContact = null
                },
                onDismiss = { pendingDeleteContact = null }
            )
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    canDelete: Boolean,
    onAck: () -> Unit,
    onOpenPdf: () -> Unit,
    onSharePdf: () -> Unit,
    onDelete: () -> Unit
) {
    val tagColor = when (message.tag) {
        "URGENT" -> Color(0xFFEF4444)
        "COMMAND" -> Color(0xFFF59E0B)
        "INSPECTION" -> Color(0xFF3B82F6)
        else -> MaterialTheme.colorScheme.primary
    }
    val bubbleShape = if (isMine) {
        RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)
    } else {
        RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
    }
    val bubbleColor = if (isMine) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = bubbleColor,
            shape = bubbleShape,
            tonalElevation = 3.dp,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${message.senderName} • ${message.senderRole.substringBefore(" ")}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (message.tag != "NORMAL") {
                        Surface(color = tagColor.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = message.tag,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = tagColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (message.text.isNotBlank()) {
                    Text(message.text, style = MaterialTheme.typography.bodyMedium)
                }

                if (message.pdfFileName.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(28.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(message.pdfFileName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("PDF • ${message.pdfSizeLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onOpenPdf,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    Text("Open PDF", style = MaterialTheme.typography.labelSmall)
                                }
                                Button(
                                    onClick = onSharePdf,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    Text("Share", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                if (message.ackedBy.isNotBlank()) {
                    Surface(color = Color(0xFF10B981).copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(14.dp))
                            Text(
                                text = "ACK / DONE by ${message.ackedBy} (${message.ackTime})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF10B981),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else if (message.tag in listOf("COMMAND", "URGENT", "INSPECTION")) {
                    FilledTonalButton(
                        onClick = onAck,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ACK / DONE", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${message.timestamp} • ${message.syncState}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Message", tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddTeamContactDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("Senior Engineer") }
    var hospital by remember { mutableStateOf("Thiruthani Hospital") }
    var phone by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Engineer / Vendor Contact") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it; errorMsg = null }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Senior Engineer", "Junior Engineer", "Vendor").forEach { r ->
                        FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.substringBefore(" ")) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Sholingur Hospital", "Thiruthani Hospital").forEach { h ->
                        FilterChip(selected = hospital == h, onClick = { hospital = h }, label = { Text(h.substringBefore(" ")) })
                    }
                }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; errorMsg = null },
                    label = { Text("Mobile Number *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when {
                    name.isBlank() -> errorMsg = "Enter Name."
                    phone.isBlank() -> errorMsg = "Enter Mobile Number."
                    else -> onSave(name, role, hospital, phone)
                }
            }) { Text("Save Contact") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun QuickDialDialog(
    contacts: List<TeamContact>,
    userPhone: String,
    onDismiss: () -> Unit,
    onVoiceDial: (String) -> Unit,
    onVideoCall: (TeamContact) -> Unit
) {
    var customNumber by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Call Team & Registered Users") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (contacts.isNotEmpty()) {
                    Text("Registered BioVault Engineers & Contacts", style = MaterialTheme.typography.labelMedium)
                    contacts.forEach { contact ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${contact.name} (${contact.role})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text("${contact.hospital} • ${contact.phoneNumber.ifBlank { "No number" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row {
                                    IconButton(onClick = { onVoiceDial(contact.phoneNumber) }) {
                                        Icon(Icons.Default.Call, contentDescription = "Voice Call ${contact.name}", tint = Color(0xFF10B981))
                                    }
                                    IconButton(onClick = { onVideoCall(contact) }) {
                                        Icon(Icons.Default.Videocam, contentDescription = "Video Call ${contact.name}", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = customNumber,
                    onValueChange = { customNumber = it },
                    label = { Text("Or Dial Mobile Number") },
                    placeholder = { Text(userPhone.ifBlank { "Enter phone number" }) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = customNumber.ifBlank { contacts.firstOrNull { it.phoneNumber.isNotBlank() }?.phoneNumber ?: userPhone }
                    if (target.isNotBlank()) onVoiceDial(target)
                },
                enabled = customNumber.isNotBlank() || contacts.any { it.phoneNumber.isNotBlank() } || userPhone.isNotBlank()
            ) {
                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open Dialer")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun VideoCallDialog(
    contacts: List<TeamContact>,
    onDismiss: () -> Unit,
    onStartMeet: (String?, String?) -> Unit
) {
    var meetingLink by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Start Team Video Call") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Launch Google Meet directly or open a meeting link to connect Sholingur & Thiruthani engineers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = meetingLink,
                    onValueChange = { meetingLink = it },
                    label = { Text("Meeting Link (Optional)") },
                    placeholder = { Text("https://meet.google.com/xxx-xxxx-xxx") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (contacts.isNotEmpty()) {
                    Text("Or Video Call Contact", style = MaterialTheme.typography.labelMedium)
                    contacts.take(5).forEach { contact ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onStartMeet(contact.name, meetingLink.ifBlank { null }) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(contact.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text("${contact.role} • ${contact.hospital}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Default.Videocam, contentDescription = "Video Call ${contact.name}", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onStartMeet(null, meetingLink.ifBlank { null }) }) {
                Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (meetingLink.isNotBlank()) "Join Link" else "Open Google Meet")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

