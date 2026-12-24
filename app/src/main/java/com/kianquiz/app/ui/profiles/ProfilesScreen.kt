package com.kianquiz.app.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kianquiz.app.data.local.ProfileEntity
import com.kianquiz.app.ui.AppViewModel
import com.kianquiz.app.ui.common.fa

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilesScreen(
    vm: AppViewModel,
    profiles: List<ProfileEntity>,
    activeId: String?,
    onBack: () -> Unit
) {
    var createOpen by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProfileEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<ProfileEntity?>(null) }
    var nameInput by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("پروفایل‌ها") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("بازگشت") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { nameInput = ""; createOpen = true }) {
                Icon(Icons.Filled.Add, contentDescription = "پروفایل جدید")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 16.dp)
        ) {
            item {
                Text(
                    "هر پروفایل یک فضای مستقل با بانک سوال، سوابق مرور، یادداشت‌ها و تنظیمات خودش است. پروفایل‌ها رمز عبور ندارند و فقط برای سازمان‌دهی هستند.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(profiles, key = { it.id }) { profile ->
                val active = profile.id == activeId
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                profile.bankTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (active) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("فعال", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        if (!active) {
                            TextButton(onClick = { vm.switchTo(profile.id) }) { Text("انتخاب") }
                        }
                        IconButton(onClick = { renameTarget = profile; nameInput = profile.name }) {
                            Icon(Icons.Filled.Edit, contentDescription = "تغییر نام ${profile.name}")
                        }
                        IconButton(onClick = { deleteTarget = profile }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف ${profile.name}")
                        }
                    }
                }
            }
            if (profiles.isEmpty()) {
                item { Text("هنوز پروفایلی ساخته نشده است.") }
            }
        }
    }

    if (createOpen) {
        NameDialog(
            title = "پروفایل جدید",
            initial = "",
            confirmLabel = "ساخت",
            onDismiss = { createOpen = false },
            onConfirm = { name ->
                vm.create(name)
                createOpen = false
            }
        )
    }

    renameTarget?.let { target ->
        NameDialog(
            title = "تغییر نام پروفایل",
            initial = target.name,
            confirmLabel = "ذخیره",
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                vm.rename(target.id, name)
                renameTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        val isLast = profiles.size == 1
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("حذف پروفایل «${target.name}»") },
            text = {
                Text(
                    if (isLast) {
                        "این آخرین پروفایل است. با حذف آن، یک پروفایل خالی و تازه ساخته می‌شود و همهٔ سوالات، سوابق و یادداشت‌های این پروفایل از بین می‌رود."
                    } else {
                        "همهٔ سوالات، سوابق مرور، یادداشت‌ها و تنظیمات این پروفایل حذف می‌شود. این کار بدون نسخهٔ پشتیبان بیرونی قابل بازگشت نیست."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(target.id)
                    deleteTarget = null
                }) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("انصراف") } }
        )
    }
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            TextField(
                value = value,
                onValueChange = { value = it },
                label = { Text("نام پروفایل") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
            )
        },
        confirmButton = {
            TextButton(onClick = { if (value.isNotBlank()) onConfirm(value.trim()) }, enabled = value.isNotBlank()) {
                Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}
