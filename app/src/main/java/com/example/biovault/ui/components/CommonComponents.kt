package com.example.biovault.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.biovault.data.HOSPITAL_DEPARTMENTS
import com.example.biovault.ui.theme.AppThemeMode
import java.io.File

@Composable
fun SyncStatusPill(status: String) {
    val (bgColor, textColor) = when {
        status.contains("Synced", ignoreCase = true) || status == "Ready" ->
            Color(0xFFD1FAE5) to Color(0xFF065F46)
        status.contains("Syncing", ignoreCase = true) ->
            Color(0xFFFEF3C7) to Color(0xFF92400E)
        else ->
            Color(0xFFFEE2E2) to Color(0xFF991B1B)
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.padding(horizontal = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(textColor)
            )
            Text(text = status, style = MaterialTheme.typography.labelSmall, color = textColor, maxLines = 1)
        }
    }
}

@Composable
fun ItemSyncBadge(
    syncState: String,
    errorText: String = "",
    onRetry: (() -> Unit)? = null
) {
    val isSynced = syncState.contains("Synced", ignoreCase = true)
    val isSyncing = syncState.contains("Syncing", ignoreCase = true)
    val badgeColor = when {
        isSynced -> Color(0xFF10B981)
        isSyncing -> Color(0xFFF59E0B)
        else -> MaterialTheme.colorScheme.error
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = badgeColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = when {
                            isSynced -> Icons.Default.CloudDone
                            isSyncing -> Icons.Default.Sync
                            else -> Icons.Default.CloudOff
                        },
                        contentDescription = syncState,
                        tint = badgeColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = syncState,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!isSynced && !isSyncing && onRetry != null) {
                TextButton(
                    onClick = onRetry,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Retry Sync", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (errorText.isNotBlank() && !isSynced) {
            Text(
                text = "Sync note: $errorText",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun ConfirmDeleteDialog(
    title: String = "Confirm Delete",
    itemLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.DeleteForever,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "Are you sure you want to delete \"$itemLabel\"? This action cannot be undone.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_button")
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_delete_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepartmentSelectorDropdown(
    selectedDepartment: String,
    onDepartmentSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Department *"
) {
    val isStandard = selectedDepartment in HOSPITAL_DEPARTMENTS
    var isCustomMode by remember(selectedDepartment) {
        mutableStateOf(selectedDepartment.isNotBlank() && !isStandard)
    }
    var customDeptText by remember(selectedDepartment) {
        mutableStateOf(if (!isStandard) selectedDepartment else "")
    }
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = when {
                    isCustomMode -> "Custom Department"
                    selectedDepartment.isNotBlank() -> selectedDepartment
                    else -> ""
                },
                onValueChange = {},
                readOnly = true,
                label = { Text(label) },
                placeholder = { Text("Select hospital department") },
                leadingIcon = { Icon(Icons.Default.Apartment, contentDescription = null) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor()
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                HOSPITAL_DEPARTMENTS.forEach { dept ->
                    DropdownMenuItem(
                        text = { Text(dept) },
                        onClick = {
                            isCustomMode = false
                            customDeptText = ""
                            onDepartmentSelected(dept)
                            expanded = false
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Custom Department...") },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    onClick = {
                        isCustomMode = true
                        onDepartmentSelected(customDeptText)
                        expanded = false
                    }
                )
            }
        }

        if (isCustomMode) {
            OutlinedTextField(
                value = customDeptText,
                onValueChange = {
                    customDeptText = it
                    onDepartmentSelected(it)
                },
                label = { Text("Custom Department Name *") },
                placeholder = { Text("Enter department name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
    }
}

@Composable
fun DepartmentFilterAndSortBar(
    availableDepartments: List<String>,
    selectedDepartment: String,
    onSelectDepartment: (String) -> Unit,
    sortByDepartmentAZ: Boolean,
    onToggleSort: () -> Unit
) {
    val allDepts = remember(availableDepartments) {
        (HOSPITAL_DEPARTMENTS + availableDepartments.filter { it.isNotBlank() }).distinct()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = sortByDepartmentAZ,
            onClick = onToggleSort,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.SortByAlpha,
                    contentDescription = "Sort by Department A-Z",
                    modifier = Modifier.size(16.dp)
                )
            },
            label = { Text(if (sortByDepartmentAZ) "Sorted: Dept A-Z" else "Sort Dept A-Z") }
        )

        FilterChip(
            selected = selectedDepartment == "All Departments",
            onClick = { onSelectDepartment("All Departments") },
            label = { Text("All Departments") }
        )

        allDepts.forEach { dept ->
            FilterChip(
                selected = selectedDepartment.equals(dept, ignoreCase = true),
                onClick = { onSelectDepartment(dept) },
                label = { Text(dept) }
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun ThemePickerDialog(
    currentTheme: AppThemeMode,
    onThemeSelected: (AppThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select BioVault Theme") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    ThemeOptionRow(mode.displayName, mode, currentTheme, onThemeSelected, onDismiss)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun ThemeOptionRow(
    title: String,
    mode: AppThemeMode,
    currentTheme: AppThemeMode,
    onThemeSelected: (AppThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    val isSelected = mode == currentTheme
    Surface(
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                onThemeSelected(mode)
                onDismiss()
            }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            if (isSelected) {
                Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun PhotoLightbox(imageRef: String, onDismiss: () -> Unit) {
    val modelData: Any = remember(imageRef) {
        if (imageRef.startsWith("/")) File(imageRef) else imageRef
    }
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(16.dp)
            ) {
                AsyncImage(
                    model = modelData,
                    contentDescription = "Zoomed Photo",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Fit
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onDismiss) {
                    Text("Close Lightbox")
                }
            }
        }
    }
}

fun exportToCsvIntent(context: Context, title: String, csvContent: String) {
    try {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = title.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".csv"
        val file = File(exportsDir, safeName)
        file.writeText(csvContent)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "$title Export - BioVault")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Export $title CSV"))
    } catch (_: Exception) {
        val fallback = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_SUBJECT, "$title Export - BioVault")
            putExtra(Intent.EXTRA_TEXT, csvContent)
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(fallback, "Export $title CSV"))
    }
}

fun dialPhoneNumber(context: Context, phoneNumber: String) {
    val clean = phoneNumber.trim()
    if (clean.isBlank()) {
        Toast.makeText(context, "No phone number saved for this contact.", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Unable to open phone dialer: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}

fun startVideoCall(
    context: Context,
    contactName: String? = null,
    meetingUrl: String? = null,
    onFeedback: (String) -> Unit = {}
) {
    val customUrl = meetingUrl?.trim().orEmpty()
    if (customUrl.isNotBlank()) {
        val normalizedUrl = if (customUrl.startsWith("http://") || customUrl.startsWith("https://")) {
            customUrl
        } else {
            "https://$customUrl"
        }
        try {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(normalizedUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(viewIntent, "Join Video Call"))
            onFeedback(if (!contactName.isNullOrBlank()) "Opening video meeting for $contactName" else "Opening video meeting")
            return
        } catch (_: Exception) {
            onFeedback("No video-call or browser app found to open this meeting link.")
            return
        }
    }

    try {
        val meetIntent = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.meetings")
        if (meetIntent != null) {
            meetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(meetIntent)
            onFeedback(
                if (!contactName.isNullOrBlank()) "Launching Google Meet for $contactName"
                else "Launching Google Meet"
            )
            return
        }
    } catch (e: Exception) {
        // Fall through to browser/chooser fallback below
    }

    try {
        val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://meet.google.com/new")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(fallbackIntent, "Start Video Call"))
        onFeedback(
            if (!contactName.isNullOrBlank()) "Opening video call link for $contactName"
            else "Google Meet app not installed — opening video call chooser"
        )
    } catch (_: ActivityNotFoundException) {
        onFeedback("No video-call app (such as Google Meet) is installed on this device.")
    } catch (e: Exception) {
        onFeedback("Unable to start video call: ${e.localizedMessage ?: "No compatible app found"}")
    }
}

@Composable
fun ReadOnlySeniorBadge(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.testTag("senior_readonly_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Visibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Read-Only (Senior View)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

fun openOrSharePdf(context: Context, filePath: String, displayName: String, shareMode: Boolean) {
    val file = File(filePath)
    if (!file.exists()) {
        Toast.makeText(context, "PDF file not found on device.", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        if (shareMode) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, displayName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share $displayName"))
        } else {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(viewIntent)
            } catch (_: ActivityNotFoundException) {
                // Fallback to share chooser if no PDF reader app is installed
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Open / Share $displayName"))
            }
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Failed to open PDF: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}
