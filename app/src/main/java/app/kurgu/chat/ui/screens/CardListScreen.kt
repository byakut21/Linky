package app.kurgu.chat.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kurgu.chat.creator.CharacterFactory
import app.kurgu.chat.data.CharacterEntity
import app.kurgu.chat.repo.CardRepository
import app.kurgu.chat.repo.ChatRepository
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_CARD_BYTES = 20 * 1024 * 1024

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardListScreen(
    cardRepository: CardRepository,
    chatRepository: ChatRepository,
    characterFactory: CharacterFactory,
    onOpenSettings: () -> Unit,
    onOpenCreator: () -> Unit,
    onOpenChat: (Long) -> Unit
) {
    val viewModel: CardListViewModel = viewModel { CardListViewModel(cardRepository, chatRepository, characterFactory) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var deleteTarget by remember { mutableStateOf<CharacterEntity?>(null) }

    val importer = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                scope.launch {
                    val bytes = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        }.getOrNull()
                    }
                    when {
                        bytes == null -> snackHost.showSnackbar("Dosya okunamadı")
                        bytes.size > MAX_CARD_BYTES -> snackHost.showSnackbar("Dosya çok büyük")
                        else -> viewModel.importCard(bytes)
                    }
                }
            }
        }
    )

    LaunchedEffect(state.message) {
        state.message?.let {
            val needsSettings = state.messageNeedsSettings
            viewModel.consumeMessage()
            val result = snackHost.showSnackbar(
                message = it,
                actionLabel = if (needsSettings) "Ayarlar" else null,
                withDismissAction = !needsSettings,
                duration = if (needsSettings) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) onOpenSettings()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Kurgu Karakterleri") },
                actions = {
                    IconButton(onClick = { importer.launch(arrayOf("application/json", "image/png", "*/*")) }) {
                        Icon(Icons.Default.FileOpen, contentDescription = "Kart dosyası içe aktar")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Ayarlar")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onOpenCreator,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Karakter oluştur") }
            )
        },
        snackbarHost = { SnackbarHost(snackHost) }
    ) { padding ->
        if (state.cards.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text("Henüz karakter yok.")
                Text("Sağ alttaki \"Karakter oluştur\" ile hazır ya da kendi seçtiğin bir karakter oluştur.")
                Text("Ya da üstteki dosya simgesiyle SillyTavern kartı (JSON/PNG) içe aktar.")
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.cards, key = { it.id }) { card ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.openChat(card.id, newChat = false, onOpened = onOpenChat) }
                    ) {
                        Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(card, busy = state.portraitBusyId == card.id)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(card.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (card.description.isNotBlank()) {
                                Text(
                                    card.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                                TextButton(onClick = { viewModel.openChat(card.id, newChat = false, onOpened = onOpenChat) }) {
                                    Text("Devam et")
                                }
                                TextButton(onClick = { viewModel.openChat(card.id, newChat = true, onOpened = onOpenChat) }) {
                                    Text("Yeni sohbet")
                                }
                                TextButton(onClick = { deleteTarget = card }) {
                                    Text("Sil", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            TextButton(
                                onClick = { viewModel.generatePortrait(card.id) },
                                enabled = state.portraitBusyId == null
                            ) {
                                Text(if (card.avatarPath.isBlank()) "Portre üret" else "Portreyi yenile")
                            }
                        }
                        }
                    }
                }
            }
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Karakter silinsin mi?") },
            text = { Text("${target.name} ve tüm sohbetleri kalıcı olarak silinecek.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteCharacter(target.id)
                    deleteTarget = null
                }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Vazgeç") } }
        )
    }
}

@Composable
private fun Avatar(card: CharacterEntity, busy: Boolean) {
    Box(
        modifier = Modifier
            .size(84.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        when {
            busy -> CircularProgressIndicator()
            card.avatarPath.isNotBlank() -> AsyncImage(
                model = java.io.File(card.avatarPath),
                contentDescription = "${card.name} portresi",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(84.dp)
            )
            else -> Icon(Icons.Default.Person, contentDescription = null)
        }
    }
}
