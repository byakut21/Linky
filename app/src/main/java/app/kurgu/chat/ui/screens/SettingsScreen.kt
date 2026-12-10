package app.kurgu.chat.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kurgu.chat.data.CloudProviders
import app.kurgu.chat.data.ImageBackendType
import app.kurgu.chat.data.ProviderConfig
import app.kurgu.chat.data.WorkflowMode
import app.kurgu.chat.network.ConnectionTester
import app.kurgu.chat.network.HordeClient
import app.kurgu.chat.network.isHordeUrl
import app.kurgu.chat.network.normalizeServerUrlOrNull
import app.kurgu.chat.repo.SettingsRepository
import app.kurgu.chat.workflow.WorkflowKind
import app.kurgu.chat.workflow.WorkflowRepository
import app.kurgu.chat.workflow.WorkflowTemplate
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settingsRepository: SettingsRepository,
    workflowRepository: WorkflowRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = remember { settingsRepository.loadProviderConfig() }

    val imageTemplates = remember { workflowRepository.listTemplates(WorkflowKind.IMAGE) }
    val videoTemplates = remember { workflowRepository.listTemplates(WorkflowKind.VIDEO) }

    var llmBaseUrl by remember { mutableStateOf(current.llmBaseUrl) }
    var llmApiKey by remember { mutableStateOf(current.llmApiKey) }
    var llmModel by remember { mutableStateOf(current.llmModel) }
    var imageBaseUrl by remember { mutableStateOf(current.imageBaseUrl) }
    var llmTestResult by remember { mutableStateOf<String?>(null) }
    var llmModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var imageTestResult by remember { mutableStateOf<String?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var imageApiKey by remember { mutableStateOf(current.imageApiKey) }
    var imageModel by remember { mutableStateOf(current.imageModel) }
    var imageModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var quickKey by remember { mutableStateOf("") }
    var hordeKey by remember { mutableStateOf("") }
    var hordeResult by remember { mutableStateOf<String?>(null) }
    val hordeClient = remember { HordeClient() }
    var quickResult by remember { mutableStateOf<String?>(null) }
    var backendType by remember { mutableStateOf(current.imageBackendType) }
    var defaultNegativePrompt by remember { mutableStateOf(current.defaultNegativePrompt) }

    var imageMode by remember { mutableStateOf(current.comfyImageWorkflowMode) }
    var videoMode by remember { mutableStateOf(current.comfyVideoWorkflowMode) }

    var selectedImageTemplateId by remember { mutableStateOf(current.comfyImageTemplateId) }
    var selectedVideoTemplateId by remember { mutableStateOf(current.comfyVideoTemplateId) }

    var comfyImageWorkflowJson by remember { mutableStateOf(current.comfyImageWorkflowJson) }
    var comfyVideoWorkflowJson by remember { mutableStateOf(current.comfyVideoWorkflowJson) }

    var imageOverrides by remember {
        mutableStateOf(
            workflowRepository.parseOverrideJson(current.comfyImageTemplateOverridesJson)
        )
    }
    var videoOverrides by remember {
        mutableStateOf(
            workflowRepository.parseOverrideJson(current.comfyVideoTemplateOverridesJson)
        )
    }

    val selectedImageTemplate = imageTemplates.firstOrNull { it.id == selectedImageTemplateId }
        ?: imageTemplates.firstOrNull()
    val selectedVideoTemplate = videoTemplates.firstOrNull { it.id == selectedVideoTemplateId }
        ?: videoTemplates.firstOrNull()

    val jsonPickerForImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (!text.isNullOrBlank()) {
                comfyImageWorkflowJson = text
                imageMode = WorkflowMode.CUSTOM_JSON
            }
        }
    }

    val jsonPickerForVideo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (!text.isNullOrBlank()) {
                comfyVideoWorkflowJson = text
                videoMode = WorkflowMode.CUSTOM_JSON
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Sağlayıcı Ayarları") })
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ücretsiz kurulum: AI Horde (ödeme yok)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Gönüllülerin çalıştırdığı ücretsiz ağ. Anahtarsız da çalışır ama yanıtlar sıraya girer (birkaç saniye ile birkaç dakika). " +
                            "aihorde.net/register adresinden ücretsiz anahtar alırsan sıran öne geçer.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = hordeKey,
                        onValueChange = { hordeKey = it.trim() },
                        label = { Text("AI Horde anahtarı (isteğe bağlı)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        llmBaseUrl = CloudProviders.HORDE_BASE_URL
                        llmApiKey = hordeKey
                        llmModel = ""
                        backendType = ImageBackendType.HORDE
                        imageBaseUrl = CloudProviders.HORDE_BASE_URL
                        imageApiKey = hordeKey
                        imageModel = ""
                        hordeResult = "Test ediliyor…"
                        scope.launch {
                            val r = hordeClient.testConnection(CloudProviders.HORDE_BASE_URL, hordeKey)
                            hordeResult = r + if (r.startsWith("✓")) " Alanlar dolduruldu; en altta Kaydet'e bas." else ""
                        }
                    }) { Text("Ücretsiz kur ve test et") }
                    hordeResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Hızlı kurulum: Venice.ai (ücretli, hızlı)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Sohbet ve görseller bulutta üretilir. venice.ai'de hesap aç, Settings > API bölümünden bir API anahtarı oluştur ve buraya yapıştır.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = quickKey,
                        onValueChange = { quickKey = it.trim() },
                        label = { Text("Venice API anahtarı") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(enabled = quickKey.isNotBlank(), onClick = {
                        llmBaseUrl = CloudProviders.VENICE_BASE_URL
                        llmApiKey = quickKey
                        llmModel = CloudProviders.VENICE_DEFAULT_CHAT_MODEL
                        backendType = ImageBackendType.VENICE
                        imageBaseUrl = CloudProviders.VENICE_BASE_URL
                        imageApiKey = quickKey
                        if (imageModel.isBlank()) imageModel = CloudProviders.VENICE_DEFAULT_IMAGE_MODEL
                        quickResult = "Test ediliyor…"
                        scope.launch {
                            val r = ConnectionTester.testVenice(CloudProviders.VENICE_BASE_URL, quickKey)
                            imageModels = r.models
                            quickResult = r.message + if (r.message.startsWith("✓")) " Alanlar dolduruldu; en altta Kaydet'e bas." else ""
                        }
                    }) { Text("Venice ile kur ve test et") }
                    quickResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }

            Text("LLM Uç Noktası", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = llmBaseUrl,
                onValueChange = { llmBaseUrl = it },
                label = { Text("LLM adresi") },
                supportingText = { Text("Bulut: ${CloudProviders.VENICE_BASE_URL} veya ${CloudProviders.OPENROUTER_BASE_URL}") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = llmModel,
                onValueChange = { llmModel = it },
                label = { Text("Model adı") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = llmApiKey,
                onValueChange = { llmApiKey = it },
                label = { Text("API anahtarı (şifreli saklanır)") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(onClick = {
                llmTestResult = "Test ediliyor…"
                scope.launch {
                    if (isHordeUrl(llmBaseUrl)) {
                        llmTestResult = hordeClient.testConnection(llmBaseUrl, llmApiKey)
                        llmModels = emptyList()
                    } else {
                        val r = ConnectionTester.testLlm(llmBaseUrl, llmApiKey.trim())
                        llmTestResult = r.message
                        llmModels = r.models
                    }
                }
            }) { Text("LLM bağlantısını test et") }
            llmTestResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (llmModels.isNotEmpty()) {
                Text("Model seçmek için dokun:", style = MaterialTheme.typography.labelLarge)
                llmModels.take(12).forEach { m ->
                    TextButton(onClick = { llmModel = m }) { Text(if (m == llmModel) "✓ $m" else m) }
                }
            }

            Text("Görsel/Video Arka Ucu", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadioButton(selected = backendType == ImageBackendType.HORDE, onClick = { backendType = ImageBackendType.HORDE })
                Text("AI Horde (ücretsiz, sıralı)")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadioButton(selected = backendType == ImageBackendType.VENICE, onClick = { backendType = ImageBackendType.VENICE })
                Text("Venice.ai (bulut, bilgisayar gerekmez)")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadioButton(selected = backendType == ImageBackendType.A1111, onClick = { backendType = ImageBackendType.A1111 })
                Text("AUTOMATIC1111 / Forge")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadioButton(selected = backendType == ImageBackendType.COMFYUI, onClick = { backendType = ImageBackendType.COMFYUI })
                Text("ComfyUI")
            }

            if (backendType == ImageBackendType.HORDE) {
                OutlinedTextField(
                    value = imageApiKey,
                    onValueChange = { imageApiKey = it.trim() },
                    label = { Text("AI Horde anahtarı (boşsa anonim)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = imageModel,
                    onValueChange = { imageModel = it.trim() },
                    label = { Text("Görsel modeli (boş = herhangi biri, önerilir)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = {
                    imageTestResult = "Test ediliyor…"
                    scope.launch { imageTestResult = hordeClient.testConnection(imageBaseUrl, imageApiKey) }
                }) { Text("AI Horde'u test et") }
            } else if (backendType == ImageBackendType.VENICE) {
                OutlinedTextField(
                    value = imageApiKey,
                    onValueChange = { imageApiKey = it.trim() },
                    label = { Text("Venice API anahtarı (boşsa LLM anahtarı kullanılır)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = imageModel,
                    onValueChange = { imageModel = it.trim() },
                    label = { Text("Görsel modeli (varsayılan: ${CloudProviders.VENICE_DEFAULT_IMAGE_MODEL})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = {
                    imageTestResult = "Test ediliyor…"
                    scope.launch {
                        val r = ConnectionTester.testVenice(imageBaseUrl, imageApiKey.ifBlank { llmApiKey }.trim())
                        imageTestResult = r.message
                        imageModels = r.models
                    }
                }) { Text("Venice'i test et ve modelleri listele") }
                if (imageModels.isNotEmpty()) {
                    Text("Görsel modeli seçmek için dokun:", style = MaterialTheme.typography.labelLarge)
                    imageModels.take(20).forEach { m ->
                        TextButton(onClick = { imageModel = m }) { Text(if (m == imageModel) "✓ $m" else m) }
                    }
                }
            } else {
                OutlinedTextField(
                    value = imageBaseUrl,
                    onValueChange = { imageBaseUrl = it },
                    label = {
                        Text(
                            if (backendType == ImageBackendType.A1111) "A1111/Forge adresi (örn: http://192.168.1.20:7860)"
                            else "ComfyUI adresi (örn: http://192.168.1.20:8188)"
                        )
                    },
                    supportingText = {
                        Text(
                            if (backendType == ImageBackendType.A1111) "A1111/Forge'u --listen --api parametreleriyle başlat."
                            else "ComfyUI'yi --listen 0.0.0.0 parametresiyle başlat."
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = {
                    imageTestResult = "Test ediliyor…"
                    scope.launch { imageTestResult = ConnectionTester.testImage(backendType, imageBaseUrl) }
                }) { Text("Görsel sunucuyu test et") }
            }
            imageTestResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

            OutlinedTextField(
                value = defaultNegativePrompt,
                onValueChange = { defaultNegativePrompt = it },
                label = { Text("Varsayılan negatif istem") },
                modifier = Modifier.fillMaxWidth()
            )

            Text("ComfyUI Görsel Workflow", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            WorkflowModeChooser(mode = imageMode, onChange = { imageMode = it })
            if (imageMode == WorkflowMode.TEMPLATE) {
                TemplateSelector(
                    title = "Görsel şablon seçimi",
                    templates = imageTemplates,
                    selectedId = selectedImageTemplateId,
                    onSelect = { id -> selectedImageTemplateId = id }
                )
                selectedImageTemplate?.let { tmpl ->
                    Text(tmpl.meta.description)
                    TokenEditor(
                        template = tmpl,
                        values = imageOverrides,
                        onChange = { token, value -> imageOverrides = imageOverrides + (token to value) }
                    )
                }
            } else {
                Button(onClick = { jsonPickerForImage.launch(arrayOf("application/json", "*/*")) }) {
                    Text("Görsel workflow dosyası seç")
                }
                Text(if (comfyImageWorkflowJson.isBlank()) "Seçilmedi" else "Özel workflow yüklendi (${comfyImageWorkflowJson.length} karakter)")
            }

            Text("ComfyUI Video Workflow", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            WorkflowModeChooser(mode = videoMode, onChange = { videoMode = it })
            if (videoMode == WorkflowMode.TEMPLATE) {
                TemplateSelector(
                    title = "Video şablon seçimi",
                    templates = videoTemplates,
                    selectedId = selectedVideoTemplateId,
                    onSelect = { id -> selectedVideoTemplateId = id }
                )
                selectedVideoTemplate?.let { tmpl ->
                    Text(tmpl.meta.description)
                    TokenEditor(
                        template = tmpl,
                        values = videoOverrides,
                        onChange = { token, value -> videoOverrides = videoOverrides + (token to value) }
                    )
                }
            } else {
                Button(onClick = { jsonPickerForVideo.launch(arrayOf("application/json", "*/*")) }) {
                    Text("Video workflow dosyası seç")
                }
                Text(if (comfyVideoWorkflowJson.isBlank()) "Seçilmedi" else "Özel workflow yüklendi (${comfyVideoWorkflowJson.length} karakter)")
            }

            Text(
                text = "Uyarı: Yalnızca kurgusal yetişkin karakterler kullanılmalıdır. Gerçek kişilerin cinsel deepfake içerikleri ve çocuk görünümlü içerik yasaktır.",
                style = MaterialTheme.typography.bodyMedium
            )

            saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    // Adresleri düzelt (http:// eksikse ekle); geçersizse kaydetme.
                    val llmUrl = if (llmBaseUrl.isBlank()) "" else normalizeServerUrlOrNull(llmBaseUrl)
                    val imgUrl = when {
                        backendType == ImageBackendType.VENICE && imageBaseUrl.isBlank() -> CloudProviders.VENICE_BASE_URL
                        backendType == ImageBackendType.HORDE && imageBaseUrl.isBlank() -> CloudProviders.HORDE_BASE_URL
                        imageBaseUrl.isBlank() -> ""
                        else -> normalizeServerUrlOrNull(imageBaseUrl)
                    }
                    saveError = when {
                        llmUrl == null -> "LLM adresi geçersiz. Örnek: http://192.168.1.10:1234"
                        imgUrl == null -> "Görsel sunucu adresi geçersiz. Örnek: http://192.168.1.20:7860"
                        else -> null
                    }
                    if (llmUrl == null || imgUrl == null) return@Button
                    llmBaseUrl = llmUrl
                    imageBaseUrl = imgUrl
                    scope.launch {
                        settingsRepository.saveProviderConfig(
                            ProviderConfig(
                                llmBaseUrl = llmUrl,
                                llmApiKey = llmApiKey.trim(),
                                llmModel = llmModel.trim(),
                                imageBackendType = backendType,
                                imageBaseUrl = imgUrl,
                                comfyImageWorkflowJson = comfyImageWorkflowJson,
                                comfyVideoWorkflowJson = comfyVideoWorkflowJson,
                                comfyImageWorkflowMode = imageMode,
                                comfyVideoWorkflowMode = videoMode,
                                comfyImageTemplateId = selectedImageTemplateId,
                                comfyVideoTemplateId = selectedVideoTemplateId,
                                comfyImageTemplateOverridesJson = workflowRepository.encodeOverrideJson(imageOverrides),
                                comfyVideoTemplateOverridesJson = workflowRepository.encodeOverrideJson(videoOverrides),
                                defaultNegativePrompt = defaultNegativePrompt.trim().ifBlank { SettingsRepository.DEFAULT_NEGATIVE_PROMPT },
                                imageApiKey = imageApiKey.trim(),
                                imageModel = imageModel.trim()
                            )
                        )
                        onBack()
                    }
                }) {
                    Text("Kaydet")
                }
                Button(onClick = onBack) {
                    Text("Geri")
                }
            }
        }
    }
}

@Composable
private fun WorkflowModeChooser(mode: WorkflowMode, onChange: (WorkflowMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RadioButton(selected = mode == WorkflowMode.TEMPLATE, onClick = { onChange(WorkflowMode.TEMPLATE) })
        Text("Hazır şablon")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RadioButton(selected = mode == WorkflowMode.CUSTOM_JSON, onClick = { onChange(WorkflowMode.CUSTOM_JSON) })
        Text("Özel JSON dosyası")
    }
}

@Composable
private fun TemplateSelector(
    title: String,
    templates: List<WorkflowTemplate>,
    selectedId: String,
    onSelect: (String) -> Unit
) {
    Text(title, fontWeight = FontWeight.SemiBold)
    templates.forEach { template ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RadioButton(selected = selectedId == template.id, onClick = { onSelect(template.id) })
            Column {
                Text(template.meta.name)
                Text(template.id, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TokenEditor(
    template: WorkflowTemplate,
    values: Map<String, String>,
    onChange: (String, String) -> Unit
) {
    Text("Token varsayılanları", fontWeight = FontWeight.SemiBold)
    template.meta.tokens.forEach { token ->
        OutlinedTextField(
            value = values[token.token] ?: token.default,
            onValueChange = { onChange(token.token, it) },
            label = { Text("${token.token} (${token.type})") },
            supportingText = { Text(token.description) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

