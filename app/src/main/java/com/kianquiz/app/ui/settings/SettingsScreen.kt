package com.kianquiz.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.kianquiz.app.domain.ALLOWED_PAGE_SIZES
import com.kianquiz.app.domain.FontScale
import com.kianquiz.app.domain.StudyHeaderMode
import com.kianquiz.app.domain.parseStudyHeaderMode
import com.kianquiz.app.domain.ThemeMode
import com.kianquiz.app.ui.AppViewModel
import com.kianquiz.app.ui.common.EmptyState
import com.kianquiz.app.ui.common.fa
import com.kianquiz.app.ui.theme.KianQuizType
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    appVm: AppViewModel,
    activeId: String?,
    onNeedProfile: () -> Unit
) {
    val context = LocalContext.current
    val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))
    LaunchedEffect(activeId) { vm.setProfile(activeId) }
    val state by vm.state.collectAsStateWithLifecycle()

    if (activeId == null) {
        EmptyState("پروفایلی انتخاب نشده", "برای تنظیمات ابتدا یک پروفایل انتخاب کنید.", modifier = Modifier.fillMaxSize())
        return
    }

    val createExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.writePendingExport(uri, context.contentResolver) else vm.clearPendingExport()
    }
    val createHtmlExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
        if (uri != null) vm.writePendingExport(uri, context.contentResolver) else vm.clearPendingExport()
    }
    val openNative = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.onNativeBackupPicked(uri, context.contentResolver)
    }
    val openLegacy = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.onLegacyBackupPicked(uri, context.contentResolver)
    }

    state.message?.let { message ->
        LaunchedEffect(message) {
            delay(5000)
            vm.consumeMessage()
        }
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                Text(message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = vm::consumeMessage) { Text("باشه") }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("دربارهٔ ذخیره‌سازی", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "همهٔ کارها به‌طور خودکار در پایگاه‌دادهٔ خصوصی برنامه ذخیره می‌شوند؛ نیازی به خروجی گرفتن برای ادامهٔ کار نیست. حذف برنامه یا پاک کردن دادهٔ آن می‌تواند داده‌های محلی را از بین ببرد. برای انتقال یا بازیابی، نسخهٔ پشتیبان بگیرید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("پروفایل فعال: ${state.bankTitle.ifBlank { "بانک سوال" }} • ${fa(state.questionCount)} سوال", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("تنظیمات مطالعه", style = MaterialTheme.typography.titleSmall)
                    val settings = state.settings
                    if (settings == null) {
                        Text("در حال بارگذاری…")
                    } else {
                        Text("تم", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(ThemeMode.SYSTEM to "سیستم", ThemeMode.LIGHT to "روشن", ThemeMode.DARK to "تاریک").forEach { (mode, label) ->
                                FilterChip(selected = settings.theme == mode.name, onClick = { vm.setTheme(mode.name) }, label = { Text(label) })
                            }
                        }
                        Text("اندازهٔ فونت سوال و گزینه‌ها", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FontScale.OPTIONS.forEach { percent ->
                                FilterChip(
                                    selected = FontScale.clamp(settings.fontScale) == percent,
                                    onClick = { vm.setFontScale(percent) },
                                    label = { Text(FontScale.label(percent)) }
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("نمونهٔ نمایش:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("سوال نمونه با اندازهٔ فعلی", style = KianQuizType.question)
                                Text("الف) گزینهٔ نمونهٔ پاسخ", style = KianQuizType.option)
                            }
                        }
                        Text("تعداد سوال در هر صفحه", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ALLOWED_PAGE_SIZES.forEach { size ->
                                FilterChip(
                                    selected = settings.pageSize == size,
                                    onClick = { vm.setPageSize(size) },
                                    label = { Text(if (size == 0) "همه" else fa(size)) }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("تعداد دورها: ${fa(settings.passCount)}", modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { vm.setPassCount(settings.passCount - 1) }, enabled = settings.passCount > 1) { Text("−") }
                            OutlinedButton(onClick = { vm.setPassCount(settings.passCount + 1) }, enabled = settings.passCount < 15) { Text("+") }
                        }
                        var topic by remember(settings.defaultTopic) { mutableStateOf(settings.defaultTopic) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = topic,
                                onValueChange = { topic = it },
                                label = { Text("مبحث پیش‌فرض ایمپورت") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { vm.setDefaultTopic(topic) }) { Text("ذخیره") }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("شماره‌گذاری خودکار سوالات در ایمپورت", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = settings.autoNumberIds, onCheckedChange = vm::setAutoNumber)
                        }
                    }
                }
            }
        }

        item {
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("صفحهٔ مطالعه", style = MaterialTheme.typography.titleSmall)
                    val studySettings = state.settings
                    if (studySettings == null) {
                        Text("در حال بارگذاری…")
                    } else {
                        val headerMode = parseStudyHeaderMode(studySettings.studyHeaderMode)
                        Text("سربرگ مطالعه (دورها، جست‌وجو، فیلترها، مرتب‌سازی و صفحه‌ها)", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StudyHeaderMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = headerMode == mode,
                                    onClick = { vm.setStudyHeaderMode(mode) },
                                    label = { Text(studyHeaderModeLabel(mode)) }
                                )
                            }
                        }
                        Text(
                            when (headerMode) {
                                StudyHeaderMode.OFF -> "سربرگ فقط در بالای فهرست سوالات دیده می‌شود."
                                StudyHeaderMode.SCROLL_UP -> "وقتی در فهرست به اندازهٔ کافی به بالا اسکرول کنید، سربرگ دوباره ظاهر می‌شود و با اسکرول به پایین مخفی می‌شود."
                                StudyHeaderMode.MANUAL -> "یک دکمهٔ کوچک همیشه بالای صفحه است؛ با آن سربرگ را دستی باز و بسته کنید."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SettingSwitchRow(
                            title = "یادآوری فیلترها و انتخاب‌ها پس از بستن برنامه",
                            description = "مبحث‌های انتخابی، منبع، وضعیت، متن جست‌وجو و شمارهٔ صفحه نگه داشته می‌شود.",
                            checked = studySettings.rememberFilters,
                            onCheckedChange = vm::setRememberFilters
                        )
                        SettingSwitchRow(
                            title = "بازگشت به همان جای مطالعه",
                            description = "پس از بستن کامل و باز کردن دوبارهٔ برنامه، صفحهٔ مطالعه همان سوال و همان موقعیت اسکرول را نشان می‌دهد.",
                            checked = studySettings.restoreLastPlace,
                            onCheckedChange = vm::setRestoreLastPlace
                        )
                    }
                }
            }
        }

        item {
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("پشتیبان‌گیری و انتقال", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "فایل‌های پشتیبان شامل یادداشت‌های شخصی هستند و به‌صورت خوانا ذخیره می‌شوند. خروجی «سوالات» فقط بانک را دارد و هیچ سابقه‌ای ندارد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = vm::prepareQuestionsExport, modifier = Modifier.fillMaxWidth()) { Text("خروجی سوالات (JSON)") }
                    Button(onClick = vm::prepareFullBackup, modifier = Modifier.fillMaxWidth(), enabled = !state.busy) { Text("پشتیبان کامل همهٔ پروفایل‌ها") }
                    OutlinedButton(onClick = { openNative.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Text("بازگردانی پشتیبان بومی (به‌صورت پروفایل‌های جدید)")
                    }
                    OutlinedButton(
                        onClick = { openLegacy.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !state.hasActiveDraft
                    ) {
                        Text("بازگردانی پیشرفت نسخهٔ قدیمی (Legacy JSON)")
                    }
                    OutlinedButton(onClick = { vm.prepareHtmlExport(false, context.assets) }, modifier = Modifier.fillMaxWidth(), enabled = !state.busy) {
                        Text("خروجی HTML مستقل (فقط سوالات)")
                    }
                    OutlinedButton(onClick = { vm.prepareHtmlExport(true, context.assets) }, modifier = Modifier.fillMaxWidth(), enabled = !state.busy) {
                        Text("خروجی HTML مستقل (با سوابق مرور)")
                    }
                    Text(
                        "نسخهٔ مرور شامل یادداشت‌های شخصی است. تغییرات مرورگر مستقل است و به برنامهٔ اندروید برنمی‌گردد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (state.hasActiveDraft) {
                        Text("برای این پروفایل آزمون در جریان است؛ بازگردانی پیشرفت قدیمی تا دور ریختن یا اتمام آزمون مسدود است.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    state.pendingExport?.let { pending ->
        AlertDialog(
            onDismissRequest = vm::clearPendingExport,
            title = { Text("ذخیرهٔ فایل") },
            text = { Text("فایل «${pending.fileName}» آماده است. مکان ذخیره را در انتخاب‌گر سیستم مشخص کنید.") },
            confirmButton = {
                TextButton(onClick = {
                    if (pending.kind == "html") createHtmlExport.launch(pending.fileName) else createExport.launch(pending.fileName)
                }) { Text("انتخاب مکان و ذخیره") }
            },
            dismissButton = { TextButton(onClick = vm::clearPendingExport) { Text("انصراف") } }
        )
    }

    state.nativePreview?.let { preview ->
        val nameCount = preview.envelope.profiles.size
        val questionCount = preview.envelope.profiles.sumOf { it.questions.size }
        AlertDialog(
            onDismissRequest = vm::clearNativePreview,
            title = { Text("بازگردانی پشتیبان بومی") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("فایل: ${preview.fileName}")
                    Text("${fa(nameCount)} پروفایل و ${fa(questionCount)} سوال بازیابی می‌شوند:", style = MaterialTheme.typography.bodySmall)
                    preview.envelope.profiles.take(8).forEach { p -> Text("• ${p.name} (${fa(p.questions.size)} سوال)", style = MaterialTheme.typography.bodySmall) }
                    Text("پروفایل‌ها به‌صورت کپی مستقل ساخته می‌شوند؛ پروفایل فعال فعلی تغییر نمی‌کند. نام‌های تکراری پسوند می‌گیرند.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = vm::confirmNativeRestore) { Text("بازیابی") } },
            dismissButton = { TextButton(onClick = vm::clearNativePreview) { Text("انصراف") } }
        )
    }

    state.legacyPreview?.let { legacy ->
        val p = legacy.preview
        AlertDialog(
            onDismissRequest = vm::clearLegacyPreview,
            title = { Text("بازگردانی پیشرفت قدیمی") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("فایل: ${legacy.fileName}", style = MaterialTheme.typography.bodySmall)
                    Text("پروفایل مقصد: ${legacy.targetProfileName}", style = MaterialTheme.typography.bodySmall)
                    if (p.storageKey != null) Text("کلید ذخیره‌سازی قدیمی: ${p.storageKey}", style = MaterialTheme.typography.bodySmall)
                    Text("سوالات تطبیق‌یافته: ${fa(p.mapping.matchedQuestions.size)} • ارجاع ناموجود: ${fa(p.mapping.missingRefs)} • گزینهٔ نامعتبر: ${fa(p.mapping.invalidOptionRefs)}", style = MaterialTheme.typography.bodySmall)
                    Text("یادداشت تطبیق‌یافته: ${fa(p.mapping.notes.size)} • گزینه‌های حذف‌شده: ${fa(p.mapping.eliminations.size)}", style = MaterialTheme.typography.bodySmall)
                    Text("دورها: ${fa(p.passCount)} • دور فعال: ${fa(p.activePass)}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "شمارهٔ نمایشی سوال، هویت سوال را اثبات نمی‌کند. سوابق فعلی این پروفایل با داده‌های تطبیق‌یافته جایگزین می‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    if (p.hasExamSession) {
                        Text("آزمون نیمه‌کارهٔ نسخهٔ قدیمی محدودهٔ قابل اتکایی ندارد و ادامه داده نمی‌شود.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!p.canRestore) {
                        Text("هیچ ارجاع معتبری پیدا نشد؛ بازگردانی ممکن نیست.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = { TextButton(onClick = vm::confirmLegacyRestore, enabled = p.canRestore) { Text("جایگزینی سوابق") } },
            dismissButton = { TextButton(onClick = vm::clearLegacyPreview) { Text("انصراف") } }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun studyHeaderModeLabel(mode: StudyHeaderMode): String = when (mode) {
    StudyHeaderMode.OFF -> "خاموش"
    StudyHeaderMode.SCROLL_UP -> "خودکار (اسکرول به بالا)"
    StudyHeaderMode.MANUAL -> "دستی (دکمهٔ بالا)"
}
