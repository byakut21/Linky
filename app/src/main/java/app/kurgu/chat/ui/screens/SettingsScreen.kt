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
import app.kurgu.chat.data.ImageBackendType
import app.kurgu.chat.data.ProviderConfig
import app.kurgu.chat.data.WorkflowMode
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
            Text("LLM Uç Noktası", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = llmBaseUrl,
                onValueChange = { llmBaseUrl = it },
                label = { Text("Base URL (örn: http://192.168.1.10:1234)") },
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

            Text("Görsel/Video Arka Ucu", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadioButton(selected = backendType == ImageBackendType.A1111, onClick = { backendType = ImageBackendType.A1111 })
                Text("AUTOMATIC1111 / Forge")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadioButton(selected = backendType == ImageBackendType.COMFYUI, onClick = { backendType = ImageBackendType.COMFYUI })
                Text("ComfyUI")
            }

            OutlinedTextField(
                value = imageBaseUrl,
                onValueChange = { imageBaseUrl = it },
                label = { Text("Görsel/Video base URL (örn: http://192.168.1.20:8188)") },
                modifier = Modifier.fillMaxWidth()
            )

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

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    scope.launch {
                        settingsRepository.saveProviderConfig(
                            ProviderConfig(
                                llmBaseUrl = llmBaseUrl.trim(),
                                llmApiKey = llmApiKey.trim(),
                                llmModel = llmModel.trim(),
                                imageBackendType = backendType,
                                imageBaseUrl = imageBaseUrl.trim(),
                                comfyImageWorkflowJson = comfyImageWorkflowJson,
                                comfyVideoWorkflowJson = comfyVideoWorkflowJson,
                                comfyImageWorkflowMode = imageMode,
                                comfyVideoWorkflowMode = videoMode,
                                comfyImageTemplateId = selectedImageTemplateId,
                                comfyVideoTemplateId = selectedVideoTemplateId,
                                comfyImageTemplateOverridesJson = workflowRepository.encodeOverrideJson(imageOverrides),
                                comfyVideoTemplateOverridesJson = workflowRepository.encodeOverrideJson(videoOverrides),
                                defaultNegativePrompt = defaultNegativePrompt.trim().ifBlank { SettingsRepository.DEFAULT_NEGATIVE_PROMPT }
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

