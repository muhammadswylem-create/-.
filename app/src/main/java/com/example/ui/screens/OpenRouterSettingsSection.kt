package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.OpenRouterConfig
import com.example.data.OpenRouterStore

/**
 * Settings section: «الاتصال بـ OpenRouter»
 *
 * - Opens https://openrouter.ai/keys and https://openrouter.ai/models
 * - Exact model name (no casing/character changes)
 * - Optional provider name (pinned via provider.only + allow_fallbacks: false when set)
 * - Masked personal API key encrypted locally with Android Keystore AES-256-GCM;
 *   TalkBack NEVER reads back the key characters!
 * - Temperature 0.0..2.0 step 0.1 (default 0.7) via numeric input + slider + +/- buttons
 * - Save & Test Connection with clear Arabic messages
 */
@Composable
fun OpenRouterSettingsSection(
    config: OpenRouterConfig,
    isTesting: Boolean,
    testResultMessage: String?,
    testResultSuccess: Boolean?,
    onSave: (model: String, provider: String, temperature: Float, newApiKeyOrNull: String?) -> Unit,
    onDeleteKey: () -> Unit,
    onTestConnection: (model: String, provider: String, temperature: Float, newApiKeyOrNull: String?) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    var modelInput by remember { mutableStateOf(config.model) }
    var providerInput by remember { mutableStateOf(config.provider) }
    var temperature by remember { mutableFloatStateOf(config.temperature) }
    var temperatureText by remember { mutableStateOf(formatTemp(config.temperature)) }
    var apiKeyDraft by remember { mutableStateOf("") }
    var hasDirtyKey by remember { mutableStateOf(false) }
    var showApiKey by remember { mutableStateOf(false) }
    var saveFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(config.model, config.provider, config.temperature) {
        if (modelInput.isEmpty() && config.model.isNotEmpty()) modelInput = config.model
        if (providerInput.isEmpty() && config.provider.isNotEmpty()) providerInput = config.provider
        temperature = config.temperature
        temperatureText = formatTemp(config.temperature)
    }

    val announce: (String) -> Unit = { message ->
        view.post {
            @Suppress("DEPRECATION")
            view.announceForAccessibility(message)
        }
    }

    val openUrl: (String) -> Unit = { url ->
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            announce("تعذر فتح الرابط في المتصفح")
        }
    }

    val applyTemp: (Float, Boolean) -> Unit = { raw, shouldAnnounce ->
        val clamped = OpenRouterStore.clampTemperature(raw)
        temperature = clamped
        temperatureText = formatTemp(clamped)
        if (shouldAnnounce) {
            announce("حرارة النموذج $temperatureText")
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "الاتصال بـ OpenRouter",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "يُحفظ مفتاحك الشخصي محليًا على الجهاز بصورة مشفرة ولا يُرسل إلا إلى OpenRouter عند ضغط زر أسلوب الكتابة.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Link 1: Keys
            OutlinedButton(
                onClick = { openUrl(OpenRouterStore.KEYS_URL) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("openrouter_keys_link_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "افتح OpenRouter للحصول على المفتاح"
                    }
            ) {
                Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("افتح OpenRouter للحصول على المفتاح")
            }

            // Link 2: Models
            OutlinedButton(
                onClick = { openUrl(OpenRouterStore.MODELS_URL) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("openrouter_models_link_button")
                    .semantics {
                        role = Role.Button
                        contentDescription = "افتح صفحة النماذج في OpenRouter"
                    }
            ) {
                Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("افتح صفحة النماذج في OpenRouter")
            }

            // Model Name (exact casing, no auto changes)
            OutlinedTextField(
                value = modelInput,
                onValueChange = {
                    modelInput = it
                    saveFeedback = null
                },
                label = { Text("اسم النموذج") },
                placeholder = { Text("مثال: openai/gpt-4o-mini") },
                supportingText = { Text("اكتب اسم النموذج كما هو تمامًا في OpenRouter دون تغيير حروفه.") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("openrouter_model_input")
                    .semantics { contentDescription = "اسم النموذج في OpenRouter" }
            )

            // Optional Provider Name
            OutlinedTextField(
                value = providerInput,
                onValueChange = {
                    providerInput = it
                    saveFeedback = null
                },
                label = { Text("اسم المزود (اختياري)") },
                placeholder = { Text("اتركه فارغًا للاختيار التلقائي") },
                supportingText = { Text("عند كتابة مزود سيُثبَّت الطلب عليه فقط دون انتقال لغيره.") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("openrouter_provider_input")
                    .semantics { contentDescription = "اسم المزود اختياري" }
            )

            // Masked Personal API Key (never read back by TalkBack!)
            val keyStatusHint = when {
                hasDirtyKey && apiKeyDraft.isNotBlank() -> "تم إدخال مفتاح جديد وجاهز للحفظ."
                config.hasApiKey -> "يوجد مفتاح شخصي محفوظ ومشفّر على الجهاز."
                else -> "لا يوجد مفتاح محفوظ حاليًا."
            }

            OutlinedTextField(
                value = apiKeyDraft,
                onValueChange = {
                    apiKeyDraft = it
                    hasDirtyKey = true
                    saveFeedback = null
                },
                label = { Text("المفتاح الشخصي") },
                placeholder = { Text(if (config.hasApiKey) "•••••••• (محفوظ ومشفّر)" else "الصق مفتاحك الشخصي هنا") },
                supportingText = { Text(keyStatusHint) },
                singleLine = true,
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("openrouter_api_key_input")
                    .semantics {
                        password()
                        contentDescription = "المفتاح الشخصي"
                        stateDescription = if (apiKeyDraft.isNotBlank() || config.hasApiKey) {
                            "تم إدخال المفتاح"
                        } else {
                            "فارغ"
                        }
                    }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        showApiKey = !showApiKey
                        announce(if (showApiKey) "تم إظهار المفتاح" else "تم إخفاء المفتاح")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("openrouter_toggle_key_visibility")
                        .semantics {
                            role = Role.Button
                            contentDescription = if (showApiKey) "إخفاء المفتاح" else "إظهار المفتاح"
                        }
                ) {
                    Icon(
                        imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (showApiKey) "إخفاء" else "إظهار")
                }

                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                        if (pasted.isNotEmpty()) {
                            apiKeyDraft = pasted
                            hasDirtyKey = true
                            saveFeedback = null
                            // Privacy: NEVER read back the pasted key!
                            announce("تم إدخال المفتاح")
                        } else {
                            announce("الحافظة فارغة")
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("openrouter_paste_key_button")
                        .semantics {
                            role = Role.Button
                            contentDescription = "لصق المفتاح"
                        }
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("لصق")
                }

                IconButton(
                    onClick = {
                        apiKeyDraft = ""
                        hasDirtyKey = false
                        onDeleteKey()
                        saveFeedback = "تم حذف المفتاح الشخصي."
                        announce("تم حذف المفتاح الشخصي")
                    },
                    modifier = Modifier
                        .testTag("openrouter_delete_key_button")
                        .semantics {
                            role = Role.Button
                            contentDescription = "حذف المفتاح"
                        }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            // Temperature Control (0.0..2.0, unified across Proofread, Writing Styles, and Author)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("حرارة النموذج (0 إلى 2)", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = "إعداد موحّد يُطبَّق على التصحيح وأساليب الكتابة والمؤلف ويُرسل في كل طلب.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { applyTemp(temperature - 0.1f, true) },
                        modifier = Modifier
                            .testTag("openrouter_temp_dec")
                            .semantics {
                                role = Role.Button
                                contentDescription = "إنقاص حرارة النموذج"
                            }
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = null)
                    }
                    OutlinedTextField(
                        value = temperatureText,
                        onValueChange = { raw ->
                            val normalized = raw.replace(',', '.')
                            temperatureText = normalized
                            normalized.toFloatOrNull()?.let { parsed ->
                                temperature = OpenRouterStore.clampTemperature(parsed)
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .width(88.dp)
                            .testTag("openrouter_temp_input")
                            .semantics {
                                contentDescription = "حرارة النموذج الحالية $temperatureText"
                            }
                    )
                    IconButton(
                        onClick = { applyTemp(temperature + 0.1f, true) },
                        modifier = Modifier
                            .testTag("openrouter_temp_inc")
                            .semantics {
                                role = Role.Button
                                contentDescription = "زيادة حرارة النموذج"
                            }
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                    }
                    Text(
                        text = "الحالية: $temperatureText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = temperature,
                    onValueChange = { v -> applyTemp(v, false) },
                    onValueChangeFinished = { announce("حرارة النموذج $temperatureText") },
                    valueRange = 0f..2f,
                    steps = 19,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("openrouter_temp_slider")
                        .semantics {
                            contentDescription = "منزلق حرارة النموذج"
                            stateDescription = temperatureText
                        }
                )
            }

            // Save & Test Connection Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val parsedTemp = temperatureText.replace(',', '.').toFloatOrNull() ?: temperature
                        val cleanTemp = OpenRouterStore.clampTemperature(parsedTemp)
                        temperature = cleanTemp
                        temperatureText = formatTemp(cleanTemp)
                        val keyToSave = if (hasDirtyKey) apiKeyDraft else null
                        onSave(modelInput, providerInput, cleanTemp, keyToSave)
                        if (hasDirtyKey) {
                            apiKeyDraft = ""
                            hasDirtyKey = false
                        }
                        saveFeedback = "تم حفظ إعدادات OpenRouter (الحرارة: $temperatureText)."
                        announce("تم حفظ إعدادات OpenRouter بحرارة $temperatureText")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("openrouter_save_button")
                        .semantics {
                            role = Role.Button
                            contentDescription = "حفظ إعدادات OpenRouter"
                        }
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("حفظ")
                }

                OutlinedButton(
                    onClick = {
                        val parsedTemp = temperatureText.replace(',', '.').toFloatOrNull() ?: temperature
                        val cleanTemp = OpenRouterStore.clampTemperature(parsedTemp)
                        temperature = cleanTemp
                        temperatureText = formatTemp(cleanTemp)
                        val keyToTest = if (hasDirtyKey && apiKeyDraft.isNotBlank()) apiKeyDraft else null
                        onTestConnection(modelInput, providerInput, cleanTemp, keyToTest)
                    },
                    enabled = !isTesting,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("openrouter_test_button")
                        .semantics {
                            role = Role.Button
                            contentDescription = "اختبار الاتصال بـ OpenRouter"
                        }
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Filled.WifiTethering, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (isTesting) "جارٍ الاختبار..." else "اختبار الاتصال")
                }
            }

            saveFeedback?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            testResultMessage?.let { msg ->
                LaunchedEffect(msg) {
                    announce(msg)
                }
                val isOk = testResultSuccess == true
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isOk) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isOk) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

private fun formatTemp(value: Float): String = OpenRouterStore.formatTemperature(value)
