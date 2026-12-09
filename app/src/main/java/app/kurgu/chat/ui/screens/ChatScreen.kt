package app.kurgu.chat.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import app.kurgu.chat.data.AttachmentType
import app.kurgu.chat.data.MessageRole
import app.kurgu.chat.data.UiMessage
import app.kurgu.chat.repo.ChatRepository
import coil.compose.AsyncImage

private enum class MediaDialog { IMAGE, VIDEO }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    chatId: Long,
    chatRepository: ChatRepository,
    onBack: () -> Unit
) {
    val viewModel: ChatViewModel = viewModel(key = "chat_$chatId") { ChatViewModel(chatId, chatRepository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    var renameDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    var mediaDialog by remember { mutableStateOf<MediaDialog?>(null) }
    var promptInput by remember { mutableStateOf("") }
    var negativeInput by remember { mutableStateOf("") }
    var renameInput by remember { mutableStateOf("") }

    // Yeni mesaj geldiğinde veya akış sırasında metin uzadıkça en alta kaydır.
    val lastContentLength = state.messages.lastOrNull()?.content?.length ?: 0
    LaunchedEffect(state.messages.size, lastContentLength) {
        if (state.messages.isNotEmpty()) listState.scrollToItem(state.messages.lastIndex)
    }

    fun openMediaDialog(kind: MediaDialog) {
        promptInput = state.visualPromptText.ifBlank { state.inputText }
        negativeInput = viewModel.defaultNegativePrompt()
        mediaDialog = kind
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.title.ifBlank { "Sohbet" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
                    }
                },
                actions = {
                    IconButton(onClick = { openMediaDialog(MediaDialog.IMAGE) }) {
                        Icon(Icons.Default.Image, contentDescription = "Görsel üret")
                    }
                    IconButton(onClick = { openMediaDialog(MediaDialog.VIDEO) }) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = "Video üret")
                    }
                    IconButton(onClick = {
                        renameInput = state.title
                        renameDialog = true
                    }) {
                        Icon(Icons.Default.Edit, contentDescription = "Yeniden adlandır")
                    }
                    IconButton(onClick = { deleteDialog = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Sohbeti sil")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .padding(horizontal = 12.dp)
        ) {
            state.generationStatus?.let { status ->
                Text(status, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                if (state.isGenerating) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = viewModel::cancelGeneration) { Text("Üretimi iptal et") }
                } else {
                    TextButton(onClick = viewModel::clearStatus) { Text("Kapat") }
                }
            }

            state.error?.let { error ->
                Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    TextButton(onClick = viewModel::clearStatus) { Text("Kapat") }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.messages, key = { it.id }) { msg ->
                    MessageBubble(msg, isStreaming = state.isSending && msg == state.messages.lastOrNull())
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedTextField(
                    value = state.inputText,
                    onValueChange = viewModel::updateInput,
                    modifier = Modifier.weight(1f),
                    label = { Text("Mesaj") },
                    maxLines = 5
                )
                if (state.isSending) {
                    IconButton(onClick = viewModel::stopStreaming) {
                        Icon(Icons.Default.Stop, contentDescription = "Durdur")
                    }
                } else {
                    IconButton(
                        onClick = viewModel::regenerateLastReply,
                        enabled = state.messages.any { it.role == MessageRole.USER }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Son yanıtı yeniden üret")
                    }
                    IconButton(onClick = viewModel::sendMessage, enabled = state.inputText.isNotBlank()) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gönder")
                    }
                }
            }
        }
    }

    if (renameDialog) {
        AlertDialog(
            onDismissRequest = { renameDialog = false },
            title = { Text("Sohbeti yeniden adlandır") },
            text = {
                OutlinedTextField(value = renameInput, onValueChange = { renameInput = it }, label = { Text("Yeni ad") })
            },
            confirmButton = {
                TextButton(onClick = {
                    if (renameInput.isNotBlank()) viewModel.renameChat(renameInput.trim())
                    renameDialog = false
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { renameDialog = false }) { Text("Vazgeç") } }
        )
    }

    if (deleteDialog) {
        AlertDialog(
            onDismissRequest = { deleteDialog = false },
            title = { Text("Sohbet silinsin mi?") },
            text = { Text("Bu sohbet ve ürettiği görsel/videolar kalıcı olarak silinecek.") },
            confirmButton = {
                TextButton(onClick = {
                    deleteDialog = false
                    viewModel.deleteChat(onDeleted = onBack)
                }) { Text("Sil", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteDialog = false }) { Text("Vazgeç") } }
        )
    }

    mediaDialog?.let { kind ->
        AlertDialog(
            onDismissRequest = { mediaDialog = null },
            title = { Text(if (kind == MediaDialog.IMAGE) "Görsel üret" else "Video üret") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = promptInput, onValueChange = { promptInput = it }, label = { Text("Pozitif istem") })
                    OutlinedTextField(value = negativeInput, onValueChange = { negativeInput = it }, label = { Text("Negatif istem") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (kind == MediaDialog.IMAGE) viewModel.generateImage(promptInput, negativeInput)
                    else viewModel.generateVideo(promptInput, negativeInput)
                    mediaDialog = null
                }) { Text("Başlat") }
            },
            dismissButton = { TextButton(onClick = { mediaDialog = null }) { Text("Vazgeç") } }
        )
    }
}

@Composable
private fun MessageBubble(msg: UiMessage, isStreaming: Boolean) {
    val isUser = msg.role == MessageRole.USER
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isUser) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (isUser) "Sen" else "Karakter", fontWeight = FontWeight.Bold)
            when {
                msg.content.isNotBlank() -> Text(msg.content)
                isStreaming -> Text("yazıyor…", style = MaterialTheme.typography.bodySmall)
            }
            msg.attachments.forEach { att ->
                when (att.type) {
                    AttachmentType.IMAGE -> AsyncImage(
                        model = Uri.fromFile(java.io.File(att.localPath)),
                        contentDescription = "Üretilen görsel",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                    )

                    AttachmentType.VIDEO -> VideoAttachmentPlayer(localPath = att.localPath)
                }
            }
        }
    }
}

@Composable
private fun VideoAttachmentPlayer(localPath: String) {
    val context = LocalContext.current
    val player = remember(localPath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(java.io.File(localPath))))
            prepare()
            playWhenReady = false
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    AndroidView(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp),
        factory = {
            PlayerView(it).apply {
                this.player = player
                useController = true
            }
        }
    )
}
