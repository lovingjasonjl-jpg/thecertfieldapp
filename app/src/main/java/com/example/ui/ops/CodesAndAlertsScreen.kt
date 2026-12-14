package com.example.ui.ops

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AlertPreset
import com.example.data.model.DEFAULT_ALERT_BANNER_TITLE
import com.example.data.model.DEFAULT_ALERT_BROADCAST_BODY
import com.example.data.model.DEFAULT_ALERT_PRESETS
import com.example.data.model.DEFAULT_ALERT_STAND_DOWN_BODY
import com.example.data.model.DEFAULT_QUICK_RADIO_CODES
import com.example.data.model.MessageType
import com.example.data.model.RadioCodePreset
import com.example.data.model.TacticalCodesConfig
import com.example.data.model.UnitStatus
import com.example.ui.map.statusColor
import com.example.ui.theme.MonoReadoutSmall
import com.example.ui.theme.StatusAlert

enum class CodesAndAlertsTab(val label: String) {
    STATUS_CODES("10-Codes"),
    RADIO_CODES("Radio"),
    ALERTS("Alerts"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CodesAndAlertsScreen(
    initialConfig: TacticalCodesConfig,
    initialTab: CodesAndAlertsTab = CodesAndAlertsTab.STATUS_CODES,
    scopeSubtitle: String,
    isBusy: Boolean,
    onSave: (TacticalCodesConfig) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }

    val statusCodeMap = remember(initialConfig) {
        mutableStateMapOf<String, String>().apply {
            UnitStatus.entries.forEach { st ->
                put(st.name, initialConfig.codeFor(st))
            }
        }
    }
    val statusLabelMap = remember(initialConfig) {
        mutableStateMapOf<String, String>().apply {
            UnitStatus.entries.forEach { st ->
                put(st.name, initialConfig.labelFor(st))
            }
        }
    }
    val quickCodes = remember(initialConfig) {
        mutableStateListOf<RadioCodePreset>().apply {
            addAll(initialConfig.quickRadioCodes.ifEmpty { DEFAULT_QUICK_RADIO_CODES })
        }
    }
    var alertBannerTitle by remember(initialConfig) {
        mutableStateOf(initialConfig.alertBannerTitle)
    }
    var alertBroadcastBody by remember(initialConfig) {
        mutableStateOf(initialConfig.alertBroadcastBody)
    }
    var alertStandDownBody by remember(initialConfig) {
        mutableStateOf(initialConfig.alertStandDownBody)
    }
    val alertPresets = remember(initialConfig) {
        mutableStateListOf<AlertPreset>().apply {
            addAll(initialConfig.alertPresets.ifEmpty { DEFAULT_ALERT_PRESETS })
        }
    }

    // New quick radio draft
    var newRadioCode by remember { mutableStateOf("") }
    var newRadioLabel by remember { mutableStateOf("") }
    var newRadioType by remember { mutableStateOf(MessageType.TEXT) }

    // New alert preset draft
    var newAlertCode by remember { mutableStateOf("") }
    var newAlertTitle by remember { mutableStateOf("") }
    var newAlertMessage by remember { mutableStateOf("") }

    val canSave = !isBusy &&
        UnitStatus.entries.all {
            (statusCodeMap[it.name]?.trim()?.isNotEmpty() == true) &&
                (statusLabelMap[it.name]?.trim()?.isNotEmpty() == true)
        } &&
        quickCodes.isNotEmpty() &&
        quickCodes.all { it.code.trim().isNotEmpty() && it.label.trim().isNotEmpty() } &&
        alertBannerTitle.trim().length >= 2 &&
        alertBroadcastBody.trim().length >= 2 &&
        alertStandDownBody.trim().length >= 2 &&
        alertPresets.isNotEmpty() &&
        alertPresets.all {
            it.code.trim().isNotEmpty() &&
                it.title.trim().length >= 2 &&
                it.message.trim().length >= 2
        }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("codes_alerts_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                title = {
                    Column {
                        Text("10-Codes & Alerts", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = scopeSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            UnitStatus.entries.forEach { st ->
                                statusCodeMap[st.name] = st.radioCode
                                statusLabelMap[st.name] = st.displayName
                            }
                            quickCodes.clear()
                            quickCodes.addAll(DEFAULT_QUICK_RADIO_CODES)
                            alertBannerTitle = DEFAULT_ALERT_BANNER_TITLE
                            alertBroadcastBody = DEFAULT_ALERT_BROADCAST_BODY
                            alertStandDownBody = DEFAULT_ALERT_STAND_DOWN_BODY
                            alertPresets.clear()
                            alertPresets.addAll(DEFAULT_ALERT_PRESETS)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reset_codes_alerts_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Reset to defaults",
                        )
                    }
                    Button(
                        onClick = {
                            val built = TacticalCodesConfig(
                                statusCodes = UnitStatus.entries.associate { st ->
                                    st.name to (statusCodeMap[st.name]?.trim()?.take(20) ?: st.radioCode)
                                },
                                statusLabels = UnitStatus.entries.associate { st ->
                                    st.name to (statusLabelMap[st.name]?.trim()?.take(28) ?: st.displayName)
                                },
                                quickRadioCodes = quickCodes.map {
                                    it.copy(
                                        code = it.code.trim().take(20),
                                        label = it.label.trim().take(48),
                                    )
                                },
                                alertBannerTitle = alertBannerTitle.trim().take(120),
                                alertBroadcastBody = alertBroadcastBody.trim().take(300),
                                alertStandDownBody = alertStandDownBody.trim().take(300),
                                alertPresets = alertPresets.map {
                                    it.copy(
                                        code = it.code.trim().take(20),
                                        title = it.title.trim().take(48),
                                        message = it.message.trim().take(300),
                                    )
                                },
                            )
                            onSave(built)
                            onBack()
                        },
                        enabled = canSave,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("save_codes_alerts_button"),
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save")
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .fillMaxSize(),
            ) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    CodesAndAlertsTab.entries.forEachIndexed { idx, tab ->
                        SegmentedButton(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = CodesAndAlertsTab.entries.size,
                            ),
                            modifier = Modifier.testTag("tab_${tab.name.lowercase()}"),
                        ) {
                            Text(tab.label)
                        }
                    }
                }

                when (selectedTab) {
                    CodesAndAlertsTab.STATUS_CODES -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Customize the 10-codes and status labels shown on your 1-tap tactical bar, team roster, and comms status broadcasts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            UnitStatus.entries.forEach { status ->
                                val stColor = statusColor(status)
                                val currentCode = statusCodeMap[status.name].orEmpty()
                                val currentLabel = statusLabelMap[status.name].orEmpty()

                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, stColor.copy(alpha = 0.45f)),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(stColor)
                                                )
                                                Text(
                                                    text = status.name.replace('_', ' '),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Surface(
                                                color = stColor.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Text(
                                                    text = "${currentCode.ifBlank { status.radioCode }} · ${currentLabel.ifBlank { status.displayName }}",
                                                    style = MonoReadoutSmall,
                                                    color = stColor,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            OutlinedTextField(
                                                value = currentCode,
                                                onValueChange = { if (it.length <= 20) statusCodeMap[status.name] = it },
                                                label = { Text("10-Code") },
                                                singleLine = true,
                                                isError = currentCode.trim().isEmpty(),
                                                modifier = Modifier
                                                    .weight(0.9f)
                                                    .testTag("status_code_input_${status.name}"),
                                            )
                                            OutlinedTextField(
                                                value = currentLabel,
                                                onValueChange = { if (it.length <= 28) statusLabelMap[status.name] = it },
                                                label = { Text("Display Label") },
                                                singleLine = true,
                                                isError = currentLabel.trim().isEmpty(),
                                                modifier = Modifier
                                                    .weight(1.4f)
                                                    .testTag("status_label_input_${status.name}"),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    CodesAndAlertsTab.RADIO_CODES -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Adjust or add 1-tap quick radio 10-codes for fast dispatch inside the Comms tab.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(Icons.Filled.Radio, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Text("Add Quick 10-Code", style = MaterialTheme.typography.titleSmall)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedTextField(
                                                value = newRadioCode,
                                                onValueChange = { if (it.length <= 20) newRadioCode = it },
                                                label = { Text("Code (e.g. 10-20)") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .weight(0.85f)
                                                    .testTag("new_radio_code_input"),
                                            )
                                            OutlinedTextField(
                                                value = newRadioLabel,
                                                onValueChange = { if (it.length <= 48) newRadioLabel = it },
                                                label = { Text("Meaning (e.g. Report Location)") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .weight(1.45f)
                                                    .testTag("new_radio_label_input"),
                                            )
                                        }
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            MessageType.entries.forEach { msgType ->
                                                FilterChip(
                                                    selected = newRadioType == msgType,
                                                    onClick = { newRadioType = msgType },
                                                    label = { Text(msgType.displayName) },
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val c = newRadioCode.trim().take(20)
                                                val l = newRadioLabel.trim().take(48)
                                                if (c.isNotEmpty() && l.isNotEmpty() && quickCodes.size < 24) {
                                                    quickCodes.add(RadioCodePreset(c, l, newRadioType.name))
                                                    newRadioCode = ""
                                                    newRadioLabel = ""
                                                }
                                            },
                                            enabled = newRadioCode.trim().isNotEmpty() &&
                                                newRadioLabel.trim().isNotEmpty() &&
                                                quickCodes.size < 24,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("add_radio_code_button"),
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Quick 10-Code")
                                        }
                                    }
                                }

                            quickCodes.forEachIndexed { index, item ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = item.chipLabel(),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            IconButton(
                                                onClick = {
                                                    if (quickCodes.size > 1) {
                                                        quickCodes.removeAt(index)
                                                    }
                                                },
                                                enabled = quickCodes.size > 1,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("delete_radio_code_$index"),
                                            ) {
                                                Icon(
                                                    Icons.Filled.DeleteOutline,
                                                    contentDescription = "Delete radio code ${index + 1}",
                                                    tint = if (quickCodes.size > 1) {
                                                        MaterialTheme.colorScheme.error
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                                    },
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedTextField(
                                                value = item.code,
                                                onValueChange = { updated ->
                                                    if (updated.length <= 20) {
                                                        quickCodes[index] = item.copy(code = updated)
                                                    }
                                                },
                                                label = { Text("Code") },
                                                singleLine = true,
                                                isError = item.code.trim().isEmpty(),
                                                modifier = Modifier
                                                    .weight(0.85f)
                                                    .testTag("radio_code_input_$index"),
                                            )
                                            OutlinedTextField(
                                                value = item.label,
                                                onValueChange = { updated ->
                                                    if (updated.length <= 48) {
                                                        quickCodes[index] = item.copy(label = updated)
                                                    }
                                                },
                                                label = { Text("Message / Label") },
                                                singleLine = true,
                                                isError = item.label.trim().isEmpty(),
                                                modifier = Modifier
                                                    .weight(1.45f)
                                                    .testTag("radio_label_input_$index"),
                                            )
                                        }

                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            MessageType.entries.forEach { msgType ->
                                                FilterChip(
                                                    selected = item.parsedType == msgType,
                                                    onClick = {
                                                        quickCodes[index] = item.copy(type = msgType.name)
                                                    },
                                                    label = { Text(msgType.displayName) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    CodesAndAlertsTab.ALERTS -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Customize emergency banner wording, dispatch messages, and 1-tap alert presets.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, StatusAlert.copy(alpha = 0.55f)),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(Icons.Filled.Campaign, contentDescription = null, tint = StatusAlert)
                                            Text("Default Emergency Alert", style = MaterialTheme.typography.titleSmall)
                                        }
                                        OutlinedTextField(
                                            value = alertBannerTitle,
                                            onValueChange = { if (it.length <= 120) alertBannerTitle = it },
                                            label = { Text("Active Alert Banner Headline") },
                                            isError = alertBannerTitle.trim().length < 2,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("alert_banner_input"),
                                        )
                                        OutlinedTextField(
                                            value = alertBroadcastBody,
                                            onValueChange = { if (it.length <= 300) alertBroadcastBody = it },
                                            label = { Text("Alert Activation Broadcast") },
                                            isError = alertBroadcastBody.trim().length < 2,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("alert_broadcast_input"),
                                        )
                                        OutlinedTextField(
                                            value = alertStandDownBody,
                                            onValueChange = { if (it.length <= 300) alertStandDownBody = it },
                                            label = { Text("Alert Stand-Down Broadcast") },
                                            isError = alertStandDownBody.trim().length < 2,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("alert_standdown_input"),
                                        )
                                    }
                                }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Text("Add Custom Alert Preset", style = MaterialTheme.typography.titleSmall)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedTextField(
                                                value = newAlertCode,
                                                onValueChange = { if (it.length <= 20) newAlertCode = it },
                                                label = { Text("Code (e.g. 10-50)") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .weight(0.85f)
                                                    .testTag("new_alert_code_input"),
                                            )
                                            OutlinedTextField(
                                                value = newAlertTitle,
                                                onValueChange = { if (it.length <= 48) newAlertTitle = it },
                                                label = { Text("Alert Title") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .weight(1.45f)
                                                    .testTag("new_alert_title_input"),
                                            )
                                        }
                                        OutlinedTextField(
                                            value = newAlertMessage,
                                            onValueChange = { if (it.length <= 300) newAlertMessage = it },
                                            label = { Text("Comms Dispatch Message") },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("new_alert_message_input"),
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                val c = newAlertCode.trim().take(20)
                                                val t = newAlertTitle.trim().take(48)
                                                val m = newAlertMessage.trim().take(300)
                                                if (c.isNotEmpty() && t.length >= 2 && m.length >= 2 && alertPresets.size < 16) {
                                                    alertPresets.add(AlertPreset(c, t, m))
                                                    newAlertCode = ""
                                                    newAlertTitle = ""
                                                    newAlertMessage = ""
                                                }
                                            },
                                            enabled = newAlertCode.trim().isNotEmpty() &&
                                                newAlertTitle.trim().length >= 2 &&
                                                newAlertMessage.trim().length >= 2 &&
                                                alertPresets.size < 16,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("add_alert_preset_button"),
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Alert Preset")
                                        }
                                    }
                                }

                            alertPresets.forEachIndexed { index, preset ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = preset.bannerText(),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = StatusAlert,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            IconButton(
                                                onClick = {
                                                    if (alertPresets.size > 1) {
                                                        alertPresets.removeAt(index)
                                                    }
                                                },
                                                enabled = alertPresets.size > 1,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("delete_alert_preset_$index"),
                                            ) {
                                                Icon(
                                                    Icons.Filled.DeleteOutline,
                                                    contentDescription = "Delete alert preset ${index + 1}",
                                                    tint = if (alertPresets.size > 1) {
                                                        MaterialTheme.colorScheme.error
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                                    },
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedTextField(
                                                value = preset.code,
                                                onValueChange = { updated ->
                                                    if (updated.length <= 20) {
                                                        alertPresets[index] = preset.copy(code = updated)
                                                    }
                                                },
                                                label = { Text("Code") },
                                                singleLine = true,
                                                isError = preset.code.trim().isEmpty(),
                                                modifier = Modifier
                                                    .weight(0.85f)
                                                    .testTag("alert_preset_code_$index"),
                                            )
                                            OutlinedTextField(
                                                value = preset.title,
                                                onValueChange = { updated ->
                                                    if (updated.length <= 48) {
                                                        alertPresets[index] = preset.copy(title = updated)
                                                    }
                                                },
                                                label = { Text("Alert Title") },
                                                singleLine = true,
                                                isError = preset.title.trim().length < 2,
                                                modifier = Modifier
                                                    .weight(1.45f)
                                                    .testTag("alert_preset_title_$index"),
                                            )
                                        }
                                        OutlinedTextField(
                                            value = preset.message,
                                            onValueChange = { updated ->
                                                if (updated.length <= 300) {
                                                    alertPresets[index] = preset.copy(message = updated)
                                                }
                                            },
                                            label = { Text("Dispatch Message") },
                                            isError = preset.message.trim().length < 2,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("alert_preset_message_$index"),
                                        )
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
