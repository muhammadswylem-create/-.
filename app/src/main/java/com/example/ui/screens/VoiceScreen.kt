package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.R
import com.example.data.SpeechDialect

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceScreen(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val refinerInput by viewModel.refinerInput.collectAsStateWithLifecycle()
    val refinerOutcome by viewModel.refinerOutcome.collectAsStateWithLifecycle()

    val palestinianSamples = listOf(
        "مرحبا كيف حالك اليوم عندك جوال سامسونج ولا ايفون",
        "بدي تلاته كيلو تفاح وخمسه وعشرين دقيقة على جوجل",
        "شو المشكله يا زلمه السياره مسكره بس القهوه زاكيه كثير",
        "يعطيك العافية بدي أفتح واتساب وأبحث في جوجل، مش هيك"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("الإملاء واللهجة الفلسطينية", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "محرك فصيح مهيأ لفهم العامية الفلسطينية والفصحى وتصحيح (ة / ه) وعلامات الترقيم.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Dialect Selector
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("لهجة التعرف على الصوت", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SpeechDialect.entries.forEach { dialect ->
                            val selected = settings.speechDialect == dialect
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setSpeechDialect(dialect) },
                                label = { Text(dialect.labelAr) },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else {
                                    null
                                }
                            )
                        }
                    }
                    Text(
                        text = "يدعم جلسات الإملاء الطويلة مع فواصل صمت ممتدة لفهم العامية الفلسطينية والفصحى وتصحيح التاء المربوطة وعلامات الترقيم تلقائيًا.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // TalkBack & Magic Tap Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RecordVoiceOver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("تكامل قارئ الشاشة (TalkBack)", style = MaterialTheme.typography.titleMedium)
                    }

                    ToggleSettingRow(
                        title = "قراءة النص تلقائيًا عبر TalkBack",
                        subtitle = "يعلن قارئ الشاشة النص المكتوب كاملًا بعلامات الترقيم فور انتهاء الإملاء.",
                        checked = settings.autoReadbackTalkBack,
                        onCheckedChange = viewModel::setAutoReadbackTalkBack
                    )
                    ToggleSettingRow(
                        title = "قراءة إضافية بصوت عربي (TTS)",
                        subtitle = "ينطق النص بصوت التطبيق حتى لو لم يكن TalkBack مفعّلًا.",
                        checked = settings.autoReadbackTts,
                        onCheckedChange = viewModel::setAutoReadbackTts
                    )
                }
            }
        }

        // Permanent Profanity Policy Banner (explicitly NO toggle!)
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
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "حجب الكلمات المسيئة: معطّل دائمًا",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = stringResource(R.string.profanity_always_off),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // Independent Spoken Punctuation Commands toggle + complete instructions guide
        item {
            SpokenPunctuationCard(
                enabled = settings.spokenPunctuationCommands,
                onToggle = viewModel::setSpokenPunctuationCommands
            )
        }

        // Independent Spoken Emoji Commands toggle + categorized emoji guide
        item {
            SpokenEmojiCard(
                enabled = settings.spokenEmojiCommands,
                onToggle = viewModel::setSpokenEmojiCommands
            )
        }

        // Live Taa Marbuta & Punctuation Refiner Lab
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("مختبر التاء المربوطة والترقيم (فلسطيني وفصحى)", style = MaterialTheme.typography.titleMedium)

                    ToggleSettingRow(
                        title = "تصحيح التاء المربوطة (ة) تلقائيًا",
                        subtitle = "يحوّل فقط الكلمات الموجودة في قائمتك داخل الإعدادات (مع ال التعريف وبدونها)، ولا يغيّر أي كلمة غير موجودة في القائمة.",
                        checked = settings.autoTaaMarbutaFix,
                        onCheckedChange = viewModel::setAutoTaaMarbutaFix
                    )
                    ToggleSettingRow(
                        title = "ترقيم ذكي أثناء الإملاء (فاصلة عند التوقف وسياق فلسطيني)",
                        subtitle = "يضع فاصلة عند السكوت القصير، وعلامة استفهام للأسئلة والاستفسارات، ونقطة فقط عند اكتمال الفكرة. وزر «تصحيح ذكي» يزيل النقاط الزائدة وسط الجملة دائمًا.",
                        checked = settings.autoPunctuation,
                        onCheckedChange = viewModel::setAutoPunctuation
                    )
                    ToggleSettingRow(
                        title = "كتابة أسماء الشركات والتطبيقات بالإنجليزية",
                        subtitle = "يحوّل أسماء معروفة مثل جوجل إلى Google وسامسونج إلى Samsung وواتساب إلى WhatsApp تلقائيًا.",
                        checked = settings.autoEnglishBrands,
                        onCheckedChange = viewModel::setAutoEnglishBrands
                    )
                    ToggleSettingRow(
                        title = "تحويل الأرقام المنطوقة إلى أرقام إنجليزية",
                        subtitle = "يحوّل الكلمات الرقمية مثل «ثلاثه» إلى «3» و«خمسة وعشرين» إلى «25» تلقائيًا بأرقام إنجليزية (0-9).",
                        checked = settings.convertSpokenNumbers,
                        onCheckedChange = viewModel::setConvertSpokenNumbers
                    )

                    Text("جرّب أمثلة عامية فلسطينية:", style = MaterialTheme.typography.labelLarge)
                    palestinianSamples.forEach { sample ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updateRefinerInput(sample)
                                    viewModel.runRefinerSample()
                                }
                        ) {
                            Text(
                                text = sample,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = refinerInput,
                        onValueChange = viewModel::updateRefinerInput,
                        label = { Text("نص بدون ترقيم أو بتاء مربوطة خاطئة") },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("refiner_input_field")
                    )

                    Button(
                        onClick = viewModel::runRefinerSample,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("run_refiner_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("تصحيح النص الآن")
                    }

                    refinerOutcome?.let { outcome ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "النتيجة المصححة:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = outcome.refined,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (outcome.changes.isNotEmpty()) {
                                    Text(
                                        text = outcome.changes.joinToString("  •  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = "تم تعديل ${outcome.taaMarbutaFixes} كلمة من قائمتك، وضبط ${outcome.punctuationAdded} علامة ترقيم.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
