package com.example.ui.ops

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DEFAULT_ROLE_NAMES
import com.example.data.model.RoleFormatter

@Composable
fun RolePresetsEditorDialog(
    initialRoles: List<String>,
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    val editableRoles = remember(initialRoles) {
        mutableStateListOf<String>().apply {
            addAll(initialRoles.ifEmpty { DEFAULT_ROLE_NAMES })
        }
    }
    var newRoleInput by remember { mutableStateOf("") }

    val validRoles = editableRoles
        .map { RoleFormatter.displayName(it).trim().take(32) }
        .filter { it.length in 2..32 }
        .distinct()
        .take(16)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Badge,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(title)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                editableRoles.forEachIndexed { index, roleText ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = roleText,
                            onValueChange = { updated ->
                                if (updated.length <= 32) {
                                    editableRoles[index] = updated
                                }
                            },
                            label = { Text("Role ${index + 1}") },
                            singleLine = true,
                            isError = roleText.trim().length < 2,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("role_preset_field_$index"),
                        )
                        IconButton(
                            onClick = {
                                if (editableRoles.size > 1) {
                                    editableRoles.removeAt(index)
                                }
                            },
                            enabled = editableRoles.size > 1,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_role_preset_$index"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Remove role ${index + 1}",
                                tint = if (editableRoles.size > 1) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                },
                            )
                        }
                    }
                }

                if (editableRoles.size < 16) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = newRoleInput,
                            onValueChange = { if (it.length <= 32) newRoleInput = it },
                            label = { Text("Add new role (e.g. Shield)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("new_role_name_input"),
                        )
                        OutlinedButton(
                            onClick = {
                                val clean = newRoleInput.trim().take(32)
                                if (clean.length in 2..32 && editableRoles.none { it.equals(clean, ignoreCase = true) }) {
                                    editableRoles.add(clean)
                                    newRoleInput = ""
                                }
                            },
                            enabled = newRoleInput.trim().length in 2..32 &&
                                editableRoles.none { it.equals(newRoleInput.trim(), ignoreCase = true) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("add_role_preset_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }

                TextButton(
                    onClick = {
                        editableRoles.clear()
                        editableRoles.addAll(DEFAULT_ROLE_NAMES)
                    },
                    modifier = Modifier.testTag("reset_default_roles_button"),
                ) {
                    Text("Reset to Default Roles")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (validRoles.isNotEmpty()) {
                        onSave(validRoles)
                    }
                },
                enabled = validRoles.isNotEmpty() && editableRoles.all { it.trim().length in 2..32 },
                modifier = Modifier.testTag("save_role_presets_button"),
            ) {
                Text("Save Roles")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
