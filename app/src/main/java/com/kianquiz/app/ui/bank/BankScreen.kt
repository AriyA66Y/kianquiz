package com.kianquiz.app.ui.bank

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kianquiz.app.AppContainer
import com.kianquiz.app.ui.AppViewModel
import com.kianquiz.app.ui.common.CountChip
import com.kianquiz.app.ui.common.EmptyState
import com.kianquiz.app.ui.common.fa

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BankScreen(
    container: AppContainer,
    appVm: AppViewModel,
    activeId: String?,
    onNeedProfile: () -> Unit
) {
    val context = LocalContext.current
    val vm: BankViewModel = viewModel(factory = BankViewModel.factory(container, context.contentResolver))
    LaunchedEffect(activeId) { vm.setProfile(activeId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        val m = state.message
        if (m != null) {
            snackbar.showSnackbar(m)
            vm.consumeMessage()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.onFilesPicked(uris)
    }

    var menuOpen by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    var deleteTopicOpen by remember { mutableStateOf(false) }
    var clearOpen by remember { mutableStateOf(false) }

    if (activeId == null) {
        EmptyState(
            title = "پروفایلی انتخاب نشده",
            body = "برای مدیریت بانک سوال ابتدا یک پروفایل بسازید یا انتخاب کنید.",
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "bank-header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("مدیریت بانک", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "مدیریت بانک")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("تغییر نام بانک") }, onClick = { menuOpen = false; renameOpen = true })
                                DropdownMenuItem(text = { Text("حذف یک مبحث") }, onClick = { menuOpen = false; deleteTopicOpen = true }, enabled = state.topicCounts.isNotEmpty())
                                DropdownMenuItem(text = { Text("پاک کردن کل بانک") }, onClick = { menuOpen = false; clearOpen = true }, enabled = state.questions.isNotEmpty())
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CountChip("سوال", state.total)
                            state.topicCounts.forEach { (topic, count) ->
                                CountChip(topic, count)
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Button(onClick = {
                                vm.onImportRequested()
                                picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
                            }) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null)
                                Text("  ایمپورت JSON")
                            }
                            OutlinedButton(onClick = { vm.undo() }, enabled = state.undo != null) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                                Text("  بازگردانی")
                            }
                        }
                        val undo = state.undo
                        if (undo != null) {
                            Text(
                                text = "آخرین تغییر قابل بازگردانی: ${undoLabel(undo.kind)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "یک یا چند فایل JSON را از انتخاب‌گر سیستم بردارید؛ نیازی به چسباندن متن یا دسترسی به کل حافظه نیست. ایمپورت به بانک فعلی «افزوده» می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider()
                    }
                }
                if (state.questions.isEmpty()) {
                    item { EmptyState(title = "بانک خالی است", body = "هنوز سوالی در این پروفایل نیست. یک فایل JSON سوالات را ایمپورت کنید.") }
                } else {
                    items(state.questions, key = { it.id }) { q ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(fa(q.displayedNumber), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Text(q.topic, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    if (q.source.isNotBlank()) Text("• ${q.source}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                Text(q.question, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }

    if (renameOpen) {
        var title by remember { mutableStateOf(state.bankTitle) }
        AlertDialog(
            onDismissRequest = { renameOpen = false },
            title = { Text("تغییر نام بانک") },
            text = { TextField(value = title, onValueChange = { title = it }, singleLine = true, label = { Text("نام بانک") }) },
            confirmButton = { TextButton(onClick = { vm.renameBank(title); renameOpen = false }) { Text("ذخیره") } },
            dismissButton = { TextButton(onClick = { renameOpen = false }) { Text("انصراف") } }
        )
    }

    if (deleteTopicOpen) {
        var selected by remember { mutableStateOf<String?>(state.topicCounts.keys.firstOrNull()) }
        AlertDialog(
            onDismissRequest = { deleteTopicOpen = false },
            title = { Text("حذف مبحث") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Text("همهٔ سوالات مبحث انتخاب‌شده حذف می‌شوند. این کار از دکمهٔ بازگردانی قابل برگشت است تا زمانی که تغییر دیگری در بانک انجام دهید.")
                    state.topicCounts.forEach { (topic, count) ->
                        TextButton(onClick = { selected = topic }) {
                            Text((if (selected == topic) "◉ " else "○ ") + "$topic (${fa(count)})")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    selected?.let { vm.deleteTopic(it) }
                    deleteTopicOpen = false
                }, enabled = selected != null) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { deleteTopicOpen = false }) { Text("انصراف") } }
        )
    }

    if (clearOpen) {
        AlertDialog(
            onDismissRequest = { clearOpen = false },
            title = { Text("پاک کردن کل بانک سوال") },
            text = { Text("همهٔ ${fa(state.total)} سوال این پروفایل به همراه سوابق مرور و یادداشت‌هایشان حذف می‌شوند. تا انجام تغییر بعدی، بازگردانی ممکن است.") },
            confirmButton = { TextButton(onClick = { vm.clearBank(); clearOpen = false }) { Text("پاک کن") } },
            dismissButton = { TextButton(onClick = { clearOpen = false }) { Text("انصراف") } }
        )
    }

    state.preview?.let { preview ->
        AlertDialog(
            onDismissRequest = { vm.cancelPreview() },
            title = { Text("پیش‌نمایش ایمپورت") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (preview.fileNames.size == 1) "فایل: ${preview.fileNames.first()}"
                        else "فایل‌ها (${fa(preview.fileNames.size)}): " + preview.fileNames.joinToString("، "),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text("مقصد: پروفایل «${preview.targetProfileName}»", style = MaterialTheme.typography.bodyMedium)
                    Text("سوالات معتبر: ${fa(preview.plan.total)}", style = MaterialTheme.typography.bodyMedium)
                    if (preview.plan.reassignedCount > 0) {
                        Text("شمارهٔ ${fa(preview.plan.reassignedCount)} سوال دوباره تخصیص می‌یابد.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (preview.topicCounts.isNotEmpty()) {
                        Text(
                            "مباحث: " + preview.topicCounts.entries.joinToString("، ") { "${it.key} (${fa(it.value)})" },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        "این سوالات به بانک فعلی افزوده می‌شوند (جایگزین نمی‌شوند).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (preview.stale) {
                        Text(
                            "پروفایل فعال تغییر کرده است؛ این پیش‌نمایش معتبر نیست. فایل را دوباره انتخاب کنید.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmImport() }, enabled = !preview.stale) { Text("افزودن به بانک") }
            },
            dismissButton = { TextButton(onClick = { vm.cancelPreview() }) { Text("انصراف") } }
        )
    }
}

private fun undoLabel(kind: String): String = when (kind) {
    "APPEND" -> "ایمپورت سوالات"
    "DELETE_TOPIC" -> "حذف مبحث"
    "CLEAR_BANK" -> "پاک کردن بانک"
    else -> "تغییر بانک"
}
