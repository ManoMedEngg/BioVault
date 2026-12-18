package com.example.biovault.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.biovault.ui.components.EmptyStateCard
import com.example.biovault.ui.components.ReadOnlySeniorBadge
import com.example.biovault.viewmodel.BioVaultViewModel

@Composable
fun DashboardScreen(
    viewModel: BioVaultViewModel,
    onNavigate: (String) -> Unit
) {
    val isSenior = viewModel.isSeniorEngineer
    val equipmentCount = viewModel.equipmentList.size
    val totalInHandStock = viewModel.stockMaintenanceList.sumOf { it.balanceInStock }
    val downUnits = viewModel.statusLogs.count { it.equipmentCondition == "Down" }
    val transitTokens = viewModel.shippingTokens.count { it.status == "IN-TRANSIT" }
    val workLogs = viewModel.workLogs
    val pendingCommands = viewModel.chatMessages.count {
        (it.tag == "COMMAND" || it.tag == "URGENT") && it.ackedBy.isBlank()
    }
    val activeHospital = viewModel.currentUser?.hospitalLocation ?: "Sholingur Hospital"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "BioVault Operations Center",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                        if (isSenior) {
                            ReadOnlySeniorBadge()
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Active Site: $activeHospital • Synced with Sholingur & Thiruthani",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onNavigate("equipment") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isSenior) "View Equipment" else "Equipment", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onNavigate("status") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isSenior) "View Status" else "Log Status", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Team Command Chat & Direct Call Quick Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate("chat") }
                    .testTag("dashboard_team_chat_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Forum,
                                    contentDescription = "Team Command Chat",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Column {
                            Text(
                                "Team Command Chat & Calls",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                when {
                                    isSenior -> "${viewModel.teamContacts.size} Contact(s) • Commands, PDFs, Voice & Video Calls"
                                    pendingCommands > 0 -> "$pendingCommands pending command(s) • View PDFs & ACK"
                                    else -> "View commands, open PDFs & tap ACK / DONE"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (pendingCommands > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        item {
            Text("Live Operational Metrics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KpiCard(
                    title = "Total Equipment",
                    value = equipmentCount.toString(),
                    icon = Icons.Default.Devices,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("equipment") }
                )
                KpiCard(
                    title = "Stock In-Hand",
                    value = totalInHandStock.toString(),
                    icon = Icons.Default.Inventory,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("stock") }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KpiCard(
                    title = "Down Units",
                    value = downUnits.toString(),
                    icon = Icons.Default.Warning,
                    tint = if (downUnits > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("status") }
                )
                KpiCard(
                    title = "In-Transit",
                    value = transitTokens.toString(),
                    icon = Icons.Default.LocalShipping,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate("shipping") }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Daily Work Logs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = { onNavigate("log") }) {
                    Text("View All (${workLogs.size})")
                }
            }
        }

        if (workLogs.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.FactCheck,
                    title = "Clean Operational Slate",
                    subtitle = "Start by adding Equipment, logging Materials Resived, recording Equipment Status, or opening Command Chat."
                )
            }
        } else {
            items(workLogs.take(5), key = { it.id }) { log ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${log.department.ifBlank { "General" }} • ${log.actionType}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(log.dateTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(log.details, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("By: ${log.user} (${log.role})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(log.hospital, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(icon, contentDescription = null, tint = tint)
            }
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = tint)
        }
    }
}
