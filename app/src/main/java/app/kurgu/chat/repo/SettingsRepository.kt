package app.kurgu.chat.repo

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import app.kurgu.chat.data.ImageBackendType
import app.kurgu.chat.data.ProviderConfig
import app.kurgu.chat.data.WorkflowMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val plainPrefs: SharedPreferences =
        appContext.getSharedPreferences("kurgu_plain_prefs", Context.MODE_PRIVATE)

    private val encryptedPrefs: SharedPreferences by lazy {
        // Keystore anahtarı bozulursa (ör. yedekten geri yükleme) şifreli dosyayı sıfırlayıp yeniden oluştur;
        // aksi halde uygulama her açılışta çöker. Bu durumda yalnızca API anahtarı yeniden girilmelidir.
        runCatching { createEncryptedPrefs() }.getOrElse {
            appContext.deleteSharedPreferences(SECURE_PREFS_NAME)
            createEncryptedPrefs()
        }
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            appContext,
            SECURE_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private inline fun <reified T : Enum<T>> enumPref(key: String, default: T): T {
        val raw = plainPrefs.getString(key, default.name) ?: default.name
        return enumValues<T>().firstOrNull { it.name == raw } ?: default
    }

    private val providerFlow = MutableStateFlow(loadProviderConfig())

    fun observeProviderConfig(): StateFlow<ProviderConfig> = providerFlow.asStateFlow()

    fun isAgeVerified(): Boolean = plainPrefs.getBoolean(KEY_AGE_VERIFIED, false)

    fun setAgeVerified(value: Boolean) {
        plainPrefs.edit().putBoolean(KEY_AGE_VERIFIED, value).apply()
    }

    fun loadProviderConfig(): ProviderConfig {
        return ProviderConfig(
            llmBaseUrl = plainPrefs.getString(KEY_LLM_BASE_URL, "") ?: "",
            llmApiKey = encryptedPrefs.getString(KEY_LLM_API_KEY, "") ?: "",
            llmModel = plainPrefs.getString(KEY_LLM_MODEL, "") ?: "",
            imageBackendType = enumPref(KEY_IMAGE_BACKEND_TYPE, ImageBackendType.A1111),
            imageBaseUrl = plainPrefs.getString(KEY_IMAGE_BASE_URL, "") ?: "",
            comfyImageWorkflowJson = plainPrefs.getString(KEY_COMFY_IMAGE_WORKFLOW_JSON, "") ?: "",
            comfyVideoWorkflowJson = plainPrefs.getString(KEY_COMFY_VIDEO_WORKFLOW_JSON, "") ?: "",
            comfyImageWorkflowMode = enumPref(KEY_COMFY_IMAGE_WORKFLOW_MODE, WorkflowMode.TEMPLATE),
            comfyVideoWorkflowMode = enumPref(KEY_COMFY_VIDEO_WORKFLOW_MODE, WorkflowMode.TEMPLATE),
            comfyImageTemplateId = plainPrefs.getString(KEY_COMFY_IMAGE_TEMPLATE_ID, "sdxl_txt2img") ?: "sdxl_txt2img",
            comfyVideoTemplateId = plainPrefs.getString(KEY_COMFY_VIDEO_TEMPLATE_ID, "wan_t2v") ?: "wan_t2v",
            comfyImageTemplateOverridesJson = plainPrefs.getString(KEY_COMFY_IMAGE_TEMPLATE_OVERRIDES_JSON, "{}") ?: "{}",
            comfyVideoTemplateOverridesJson = plainPrefs.getString(KEY_COMFY_VIDEO_TEMPLATE_OVERRIDES_JSON, "{}") ?: "{}",
            defaultNegativePrompt = plainPrefs.getString(
                KEY_DEFAULT_NEGATIVE_PROMPT,
                DEFAULT_NEGATIVE_PROMPT
            ) ?: DEFAULT_NEGATIVE_PROMPT,
            imageApiKey = encryptedPrefs.getString(KEY_IMAGE_API_KEY, "") ?: "",
            imageModel = plainPrefs.getString(KEY_IMAGE_MODEL, "") ?: ""
        )
    }

    fun saveProviderConfig(config: ProviderConfig) {
        plainPrefs.edit()
            .putString(KEY_LLM_BASE_URL, config.llmBaseUrl)
            .putString(KEY_LLM_MODEL, config.llmModel)
            .putString(KEY_IMAGE_BACKEND_TYPE, config.imageBackendType.name)
            .putString(KEY_IMAGE_BASE_URL, config.imageBaseUrl)
            .putString(KEY_COMFY_IMAGE_WORKFLOW_JSON, config.comfyImageWorkflowJson)
            .putString(KEY_COMFY_VIDEO_WORKFLOW_JSON, config.comfyVideoWorkflowJson)
            .putString(KEY_COMFY_IMAGE_WORKFLOW_MODE, config.comfyImageWorkflowMode.name)
            .putString(KEY_COMFY_VIDEO_WORKFLOW_MODE, config.comfyVideoWorkflowMode.name)
            .putString(KEY_COMFY_IMAGE_TEMPLATE_ID, config.comfyImageTemplateId)
            .putString(KEY_COMFY_VIDEO_TEMPLATE_ID, config.comfyVideoTemplateId)
            .putString(KEY_COMFY_IMAGE_TEMPLATE_OVERRIDES_JSON, config.comfyImageTemplateOverridesJson)
            .putString(KEY_COMFY_VIDEO_TEMPLATE_OVERRIDES_JSON, config.comfyVideoTemplateOverridesJson)
            .putString(KEY_DEFAULT_NEGATIVE_PROMPT, config.defaultNegativePrompt)
            .putString(KEY_IMAGE_MODEL, config.imageModel)
            .apply()

        encryptedPrefs.edit()
            .putString(KEY_LLM_API_KEY, config.llmApiKey)
            .putString(KEY_IMAGE_API_KEY, config.imageApiKey)
            .apply()

        providerFlow.value = config
    }

    companion object {
        private const val SECURE_PREFS_NAME = "kurgu_secure_prefs"
        private const val KEY_AGE_VERIFIED = "age_verified"
        private const val KEY_IMAGE_API_KEY = "image_api_key"
        private const val KEY_IMAGE_MODEL = "image_model"
        private const val KEY_LLM_BASE_URL = "llm_base_url"
        private const val KEY_LLM_API_KEY = "llm_api_key"
        private const val KEY_LLM_MODEL = "llm_model"
        private const val KEY_IMAGE_BACKEND_TYPE = "image_backend_type"
        private const val KEY_IMAGE_BASE_URL = "image_base_url"
        private const val KEY_COMFY_IMAGE_WORKFLOW_JSON = "comfy_image_workflow_json"
        private const val KEY_COMFY_VIDEO_WORKFLOW_JSON = "comfy_video_workflow_json"
        private const val KEY_COMFY_IMAGE_WORKFLOW_MODE = "comfy_image_workflow_mode"
        private const val KEY_COMFY_VIDEO_WORKFLOW_MODE = "comfy_video_workflow_mode"
        private const val KEY_COMFY_IMAGE_TEMPLATE_ID = "comfy_image_template_id"
        private const val KEY_COMFY_VIDEO_TEMPLATE_ID = "comfy_video_template_id"
        private const val KEY_COMFY_IMAGE_TEMPLATE_OVERRIDES_JSON = "comfy_image_template_overrides_json"
        private const val KEY_COMFY_VIDEO_TEMPLATE_OVERRIDES_JSON = "comfy_video_template_overrides_json"
        private const val KEY_DEFAULT_NEGATIVE_PROMPT = "default_negative_prompt"

        const val DEFAULT_NEGATIVE_PROMPT = "low quality, worst quality, watermark, text, deformed"
    }
}
