package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.R
import com.example.data.KeyboardHeight
import com.example.data.TaaMarbutaStore
import com.example.data.ThemeMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allTaaWords by viewModel.taaMarbutaWords.collectAsStateWithLifecycle()
    val openRouterConfig by viewModel.openRouterConfig.collectAsStateWithLifecycle()
    val isTestingOpenRouter by viewModel.isTestingOpenRouter.collectAsStateWithLifecycle()
    val openRouterTestMessage by viewModel.openRouterTestMessage.collectAsStateWithLifecycle()
    val openRouterTestSuccess by viewModel.openRouterTestSuccess.collectAsStateWithLifecycle()

    // Single unified box for BOTH adding new words AND instant live search!
    var wordInput by remember { mutableStateOf("") }
    var taaFeedback by remember { mutableStateOf<String?>(null) }
    var taaFeedbackIsError by remember { mutableStateOf(false) }

    // Pending imported words awaiting Merge vs Replace choice
    var pendingImportWords by remember { mutableStateOf<List<String>?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.exportTaaMarbutaToUri(uri)
            .onSuccess { count ->
                taaFeedback = "تم تصدير $count كلمة إلى الملف بنجاح."
                taaFeedbackIsError = false
            }
            .onFailure { err ->
                taaFeedback = err.message ?: "تعذر تصدير قائمة الكلمات."
                taaFeedbackIsError = true
            }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.parseTaaMarbutaBackupFromUri(uri)
            .onSuccess { words ->
                pendingImportWords = words
            }
            .onFailure { err ->
                taaFeedback = err.message ?: "تعذر استيراد الملف."
                taaFeedbackIsError = true
            }
    }

    val normalizedInput = remember(wordInput) {
        TaaMarbutaStore.normalizeCandidate(wordInput)
    }

    val exactExistingMatch = remember(allTaaWords, normalizedInput) {
        if (normalizedInput.isBlank()) {
            null
        } else {
            val bare = normalizedInput.removePrefix("ال")
            allTaaWords.firstOrNull { it == normalizedInput || (bare.length >= 2 && it == bare) }
        }
    }

    val filteredTaaWords = remember(allTaaWords, wordInput, normalizedInput, exactExistingMatch) {
        val rawQ = wordInput.trim()
        if (rawQ.isEmpty()) {
            allTaaWords
        } else {
            val bareQ = normalizedInput.removePrefix("ال")
            allTaaWords
                .filter { word ->
                    word.contains(rawQ) ||
                        word.contains(normalizedInput) ||
                        (bareQ.length >= 2 && word.contains(bareQ))
                }
                .sortedWith(
                    compareByDescending<String> { it == exactExistingMatch }
                        .thenByDescending { it == normalizedInput }
                        .thenBy { it }
                )
        }
    }

    pendingImportWords?.let { imported ->
        AlertDialog(
            onDismissRequest = { pendingImportWords = null },
            title = { Text("استيراد قائمة الكلمات") },
            text = {
                Text("تم العثور على ${imported.size} كلمة صالحة في الملف. هل تريد استبدال القائمة الحالية بالكامل أم دمج الكلمات الجديدة مع القائمة الحالية؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.applyTaaMarbutaImport(imported, replaceExisting = true)
                            .onSuccess { summary ->
                                taaFeedback = "تمت استعادة القائمة: ${summary.totalAfter} كلمة."
                                taaFeedbackIsError = false
                            }
                            .onFailure { err ->
                                taaFeedback = err.message ?: "تعذر استعادة القائمة."
                                taaFeedbackIsError = true
                            }
                        pendingImportWords = null
                    }
                ) {
                    Text("استبدال القائمة")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { pendingImportWords = null }) {
                        Text("إلغاء")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.applyTaaMarbutaImport(imported, replaceExisting = false)
                                .onSuccess { summary ->
                                    taaFeedback = "تم الدمج: أُضيفت ${summary.addedCount} كلمة جديدة (الإجمالي ${summary.totalAfter})."
                                    taaFeedbackIsError = false
                                }
                                .onFailure { err ->
                                    taaFeedback = err.message ?: "تعذر دمج الكلمات."
                                    taaFeedbackIsError = true
                                }
                            pendingImportWords = null
                        }
                    ) {
                        Text("دمج")
                    }
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("إعدادات فصيح", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "خصّص المظهر وحجم لوحة المفاتيح وقائمة التاء المربوطة.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Theme & Appearance
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("المظهر والحجم", style = MaterialTheme.typography.titleMedium)

                    Text("سمة الألوان", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.labelAr) }
                            )
                        }
                    }

                    Text("ارتفاع لوحة المفاتيح", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyboardHeight.entries.forEach { h ->
                            FilterChip(
                                selected = settings.keyboardHeight == h,
                                onClick = { viewModel.setKeyboardHeight(h) },
                                label = { Text(h.labelAr) }
                            )
                        }
                    }
                }
            }
        }

        // Keyboard ergonomics
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("تخطيط الكيبورد والتفاعل", style = MaterialTheme.typography.titleMedium)

                    ToggleSettingRow(
                        title = "إظهار صف الأرقام الدائم",
                        subtitle = "يعرض الأرقام 1-0 أعلى الحروف مباشرة.",
                        checked = settings.showNumberRow,
                        onCheckedChange = viewModel::setShowNumberRow
                    )
                    ToggleSettingRow(
                        title = "شريط علامات الترقيم السريع",
                        subtitle = "اختصارات مباشرة لـ (، ؟ ! . ؛ : « » ـ) فوق الحروف.",
                        checked = settings.showPunctuationBar,
                        onCheckedChange = viewModel::setShowPunctuationBar
                    )
                    ToggleSettingRow(
                        title = "الاهتزاز اللمسي عند الضغط",
                        subtitle = "استجابة خفيفة عند النقر أو التمرير على المفاتيح.",
                        checked = settings.hapticFeedback,
                        onCheckedChange = viewModel::setHapticFeedback
                    )
                    ToggleSettingRow(
                        title = "الحذف السريع (مسح النص كاملًا بالضغط المطوّل)",
                        subtitle = "عند التفعيل: الضغط المطوّل على زر الحذف يمسح النص كله بضربة واحدة. عند الإيقاف: يحذف تدريجيًا للخلف فقط (حرفًا وحرفًا ثم كلمة مع المسافات) دون حذف ما أمام المؤشر.",
                        checked = settings.quickDeleteAll,
                        onCheckedChange = viewModel::setQuickDeleteAll
                    )
                }
            }
        }

        // OpenRouter Connection Settings
        item {
            OpenRouterSettingsSection(
                config = openRouterConfig,
                isTesting = isTestingOpenRouter,
                testResultMessage = openRouterTestMessage,
                testResultSuccess = openRouterTestSuccess,
                onSave = viewModel::saveOpenRouterSettings,
                onDeleteKey = viewModel::deleteOpenRouterApiKey,
                onTestConnection = viewModel::testOpenRouterConnection
            )
        }

        // Locked Policy Info (No Toggle!)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "سياسة حجب الكلمات المسيئة (معطّلة دائمًا)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            stringResource(R.string.profanity_always_off),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // Unified Taa Marbuta Word List: Add + Instant Live Filter + Export/Import Backup
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Spellcheck,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "قائمة التاء المربوطة",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${allTaaWords.size} كلمة",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        "اكتب أي كلمة في المربع بالأسفل: إن كانت موجودة ستظهر فورًا تحت المربع لتتمكن من حذفها بسهولة، وإن لم تكن موجودة اضغط «إضافة». لا تُحوّل أي كلمة غير موجودة في القائمة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch("faseeh_taa_marbuta_words.json") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_taa_words_button")
                                .semantics { contentDescription = "تصدير قائمة الكلمات إلى ملف" }
                        ) {
                            Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تصدير ملف")
                        }
                        OutlinedButton(
                            onClick = {
                                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_taa_words_button")
                                .semantics { contentDescription = "استيراد قائمة الكلمات من ملف" }
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("استيراد ملف")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = wordInput,
                            onValueChange = {
                                wordInput = it
                                taaFeedback = null
                            },
                            label = { Text("اكتب كلمة للبحث أو الإضافة (ة)") },
                            singleLine = true,
                            trailingIcon = if (wordInput.isNotBlank()) {
                                {
                                    IconButton(
                                        onClick = {
                                            wordInput = ""
                                            taaFeedback = null
                                        },
                                        modifier = Modifier.semantics { contentDescription = "مسح النص" }
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = null)
                                    }
                                }
                            } else null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("taa_marbuta_add_input")
                                .semantics { contentDescription = "حقل البحث وإضافة كلمة جديدة بالتاء المربوطة" }
                        )
                        Button(
                            onClick = {
                                val res = viewModel.addTaaMarbutaWord(wordInput)
                                res.onSuccess { added ->
                                    wordInput = ""
                                    taaFeedback = "تمت إضافة كلمة «$added»."
                                    taaFeedbackIsError = false
                                }.onFailure { err ->
                                    taaFeedback = err.message ?: "تعذر إضافة الكلمة."
                                    taaFeedbackIsError = true
                                }
                            },
                            enabled = wordInput.isNotBlank() && exactExistingMatch == null,
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("taa_marbuta_add_button")
                                .semantics { contentDescription = "إضافة كلمة إلى قائمة التاء المربوطة" }
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إضافة")
                        }
                    }

                    if (wordInput.isNotBlank()) {
                        if (exactExistingMatch != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "الكلمة «$exactExistingMatch» موجودة بالفعل — تظهر مباشرة تحت هذا المربع لتتمكن من حذفها.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        } else if (filteredTaaWords.isEmpty()) {
                            Text(
                                text = "الكلمة غير موجودة في القائمة — اضغط «إضافة» لإضافتها.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    taaFeedback?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (taaFeedbackIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }

                    Text(
                        text = if (wordInput.isBlank()) {
                            "عرض جميع الكلمات (${filteredTaaWords.size})"
                        } else {
                            "الكلمات المطابقة (${filteredTaaWords.size})"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (filteredTaaWords.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "لا توجد كلمات مطابقة لما كتبته.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(filteredTaaWords, key = { "taa_$it" }) { word ->
                val isExact = word == exactExistingMatch
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isExact) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = word,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (isExact) FontWeight.Bold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = {
                                    viewModel.deleteTaaMarbutaWord(word)
                                    taaFeedback = "تم حذف كلمة «$word»."
                                    taaFeedbackIsError = false
                                    if (word == exactExistingMatch) {
                                        wordInput = ""
                                    }
                                },
                                modifier = Modifier
                                    .testTag("delete_taa_$word")
                                    .semantics { contentDescription = "حذف كلمة $word" }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "حذف كلمة $word",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                }
            }
        }
    }
}
