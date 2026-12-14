package com.example.ui.comms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CommsMessage
import com.example.data.model.MessageType
import com.example.data.model.Operation
import com.example.domain.GeoMath
import com.example.ui.theme.MonoReadoutSmall
import com.example.ui.theme.StatusAlert
import com.example.ui.theme.StatusHolding
import com.example.ui.theme.StatusPatrolling
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun CommsScreen(
    operation: Operation,
    currentUserId: String,
    messages: List<CommsMessage>,
    selectedChannel: String,
    onSelectChannel: (String) -> Unit,
    onSendMessage: (body: String, targetChannel: String, type: MessageType, attachGps: Boolean) -> Unit,
    onCustomizeCodes: () -> Unit,
    onViewPinOnMap: (Double, Double) -> Unit,
) {
    var draftText by remember { mutableStateOf("") }
    var attachGps by remember { mutableStateOf(true) }

    val channels = remember(operation.squadNames) {
        (listOf("ALL HANDS") + operation.squadNames).distinct()
    }

    LaunchedEffect(operation.id, channels, selectedChannel) {
        if (selectedChannel !in channels) {
            onSelectChannel("ALL HANDS")
        }
    }

    val filteredMessages by remember(messages, selectedChannel) {
        derivedStateOf {
            if (selectedChannel == "ALL HANDS") messages.toList()
            else messages.filter {
                it.targetChannel == selectedChannel || it.targetChannel == "ALL HANDS"
            }
        }
    }

    val tacticalConfig = remember(operation) {
        operation.toTacticalCodesConfig()
    }
    val quickPresets = tacticalConfig.quickRadioCodes
    val canSendComms = remember(operation, currentUserId) {
        operation.rightsFor(currentUserId).canSendComms
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Channel selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            channels.forEach { channel ->
                FilterChip(
                    selected = selectedChannel == channel,
                    onClick = { onSelectChannel(channel) },
                    label = { Text(channel) },
                )
            }
        }

        // Quick 1-Tap Radio 10-Codes
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (canSendComms) {
                quickPresets.forEach { preset ->
                    AssistChip(
                        onClick = {
                            onSendMessage(preset.transmitBody(), selectedChannel, preset.parsedType, true)
                        },
                        label = { Text(preset.chipLabel()) },
                    )
                }
            }
            AssistChip(
                onClick = onCustomizeCodes,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text("Adjust Codes") },
                modifier = Modifier.testTag("comms_customize_codes_button"),
            )
        }

        // Message Feed
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("comms_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            reverseLayout = true,
        ) {
            if (filteredMessages.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Radio,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp),
                            )
                            Text("Channel Quiet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Tap a quick radio preset above or type a dispatch message to keep your team in sync.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = filteredMessages,
                    key = { index, msg ->
                        msg.id.ifBlank { "pending_${msg.senderUid}_${msg.createdAt?.seconds ?: 0L}_$index" }
                    },
                ) { _, msg ->
                    CommsMessageCard(
                        message = msg,
                        isMine = msg.senderUid == currentUserId,
                        onViewPin = {
                            if (msg.latitude != null && msg.longitude != null) {
                                onViewPinOnMap(msg.latitude, msg.longitude)
                            }
                        },
                    )
                }
            }
        }

        // Message Composer or Listen-Only Restriction Banner
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        ) {
            if (!canSendComms) {
                Text(
                    text = "Listen-only mode — radio messaging restricted by Commander.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("comms_restricted_banner"),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = attachGps,
                            onClick = { attachGps = !attachGps },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.MyLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(if (attachGps) "GPS Pin On" else "GPS Pin Off") },
                        )
                        Text(
                            text = "Channel: $selectedChannel",
                            style = MonoReadoutSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = { if (it.length <= 500) draftText = it },
                            placeholder = { Text("Transmit message to $selectedChannel...") },
                            maxLines = 3,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("comms_message_input"),
                        )
                        IconButton(
                            onClick = {
                                val clean = draftText.trim()
                                if (clean.isNotEmpty()) {
                                    onSendMessage(clean, selectedChannel, MessageType.TEXT, attachGps)
                                    draftText = ""
                                }
                            },
                            enabled = draftText.trim().isNotEmpty(),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .size(50.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("comms_send_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send transmission")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommsMessageCard(
    message: CommsMessage,
    isMine: Boolean,
    onViewPin: () -> Unit,
) {
    val accent = when (message.parsedType) {
        MessageType.ALERT -> StatusAlert
        MessageType.STATUS_UPDATE -> StatusHolding
        MessageType.CHECK_IN -> StatusPatrolling
        MessageType.TEXT -> MaterialTheme.colorScheme.primary
    }
    val formattedTime = remember(message.createdAt) {
        val ts = message.createdAt ?: Timestamp.now()
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(ts.toDate())
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isMine) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (message.parsedType == MessageType.ALERT) {
                StatusAlert.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = message.senderCallsign,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                    Text(
                        text = "• ${message.senderSquad} → ${message.targetChannel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = formattedTime,
                    style = MonoReadoutSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = message.body,
                style = MaterialTheme.typography.bodyMedium,
            )

            if (message.latitude != null && message.longitude != null) {
                AssistChip(
                    onClick = onViewPin,
                    leadingIcon = {
                        Icon(
                            Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = {
                        Text(
                            text = "GPS Pin: ${GeoMath.formatCoordinates(message.latitude, message.longitude)}",
                            style = MonoReadoutSmall,
                        )
                    },
                )
            }
        }
    }
}
