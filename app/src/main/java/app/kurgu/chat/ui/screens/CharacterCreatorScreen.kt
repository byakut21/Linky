package app.kurgu.chat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kurgu.chat.creator.ArtStyle
import app.kurgu.chat.creator.BodyType
import app.kurgu.chat.creator.Bust
import app.kurgu.chat.creator.CharacterFactory
import app.kurgu.chat.creator.CharacterPresets
import app.kurgu.chat.creator.CharacterSpec
import app.kurgu.chat.creator.Choice
import app.kurgu.chat.creator.EyeColor
import app.kurgu.chat.creator.Gender
import app.kurgu.chat.creator.HairColor
import app.kurgu.chat.creator.HairStyle
import app.kurgu.chat.creator.Hips
import app.kurgu.chat.creator.Outfit
import app.kurgu.chat.creator.Personality
import app.kurgu.chat.creator.Relationship
import app.kurgu.chat.creator.SkinTone
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterCreatorScreen(
    factory: CharacterFactory,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onCreated: (Long) -> Unit
) {
    val viewModel: CharacterCreatorViewModel = viewModel { CharacterCreatorViewModel(factory) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val spec = state.spec

    LaunchedEffect(state.createdId, state.error) {
        // Portre hatası varsa kullanıcı mesajı görsün diye ekranda kalınır; "Bitti" ile çıkılır.
        val id = state.createdId
        if (id != null && state.error == null) onCreated(id)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Karakter oluştur") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") }
                },
                actions = {
                    IconButton(onClick = viewModel::randomize, enabled = !state.busy) {
                        Icon(Icons.Default.Casino, contentDescription = "Rastgele karakter")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionTitle("Hazır karakterler")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CharacterPresets.all) { preset ->
                    AssistChip(onClick = { viewModel.applyPreset(preset.spec) }, label = { Text(preset.title) })
                }
            }
            OutlinedButton(onClick = viewModel::randomize, enabled = !state.busy) {
                Icon(Icons.Default.Casino, contentDescription = null)
                Text("  Rastgele oluştur")
            }

            SectionTitle("Kimlik")
            OutlinedTextField(
                value = spec.name,
                onValueChange = { v -> viewModel.update { it.copy(name = v.take(40)) } },
                label = { Text("Ad (boş bırakılırsa rastgele)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            ChoiceGroup("Cinsiyet", Gender.values(), spec.gender) { v -> viewModel.update { it.copy(gender = v) } }
            Text("Yaş: ${spec.safeAge}", style = MaterialTheme.typography.bodyLarge)
            Slider(
                value = spec.safeAge.toFloat(),
                onValueChange = { v -> viewModel.update { it.copy(age = v.roundToInt()) } },
                valueRange = CharacterSpec.MIN_AGE.toFloat()..CharacterSpec.MAX_AGE.toFloat(),
                steps = CharacterSpec.MAX_AGE - CharacterSpec.MIN_AGE - 1
            )

            SectionTitle("Görünüm")
            ChoiceGroup("Stil", ArtStyle.values(), spec.style) { v -> viewModel.update { it.copy(style = v) } }
            ChoiceGroup("Saç rengi", HairColor.values(), spec.hairColor) { v -> viewModel.update { it.copy(hairColor = v) } }
            ChoiceGroup("Saç modeli", HairStyle.values(), spec.hairStyle) { v -> viewModel.update { it.copy(hairStyle = v) } }
            ChoiceGroup("Göz rengi", EyeColor.values(), spec.eyeColor) { v -> viewModel.update { it.copy(eyeColor = v) } }
            ChoiceGroup("Ten rengi", SkinTone.values(), spec.skinTone) { v -> viewModel.update { it.copy(skinTone = v) } }
            ChoiceGroup("Vücut tipi", BodyType.values(), spec.bodyType) { v -> viewModel.update { it.copy(bodyType = v) } }
            if (spec.gender == Gender.WOMAN) {
                ChoiceGroup("Göğüs", Bust.values(), spec.bust) { v -> viewModel.update { it.copy(bust = v) } }
                ChoiceGroup("Kalça", Hips.values(), spec.hips) { v -> viewModel.update { it.copy(hips = v) } }
            }
            ChoiceGroup("Kıyafet (portre)", Outfit.values(), spec.outfit) { v -> viewModel.update { it.copy(outfit = v) } }
            OutlinedTextField(
                value = spec.extraDetails,
                onValueChange = { v -> viewModel.update { it.copy(extraDetails = v.take(300)) } },
                label = { Text("Ek detay (ör. çiller, dövme, gözlük)") },
                modifier = Modifier.fillMaxWidth()
            )

            SectionTitle("Karakter")
            ChoiceGroup("Kişilik", Personality.values(), spec.personality) { v -> viewModel.update { it.copy(personality = v) } }
            LabeledChips("İlişki", Relationship.values().toList(), spec.relationship, { it.label }) { v ->
                viewModel.update { it.copy(relationship = v) }
            }

            ToggleRow("Açıklama ve ilk mesajı yapay zeka yazsın", state.useLlm, viewModel::setUseLlm)
            ToggleRow("Portre görseli üret", state.generatePortrait, viewModel::setGeneratePortrait)

            state.status?.let {
                Text(it)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                TextButton(onClick = viewModel::cancel) { Text("İptal") }
            }
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                if (it.contains("adres")) TextButton(onClick = onOpenSettings) { Text("Ayarlar'a git") }
            }

            val created = state.createdId
            if (created != null && state.error != null) {
                Button(onClick = { onCreated(created) }, modifier = Modifier.fillMaxWidth()) { Text("Bitti") }
            } else {
                Button(onClick = viewModel::create, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Karakteri oluştur")
                }
            }
            Text(
                "Tüm karakterler kurgusal yetişkinlerdir (18+).",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun <T : Choice> ChoiceGroup(title: String, values: Array<T>, selected: T, onSelect: (T) -> Unit) {
    LabeledChips(title, values.toList(), selected, { it.label }, onSelect)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> LabeledChips(
    title: String,
    values: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            values.forEach { v ->
                FilterChip(selected = v == selected, onClick = { onSelect(v) }, label = { Text(label(v)) })
            }
        }
    }
}
