package app.kurgu.chat

import android.content.Context
import app.kurgu.chat.creator.CharacterFactory
import app.kurgu.chat.db.KurguDatabase
import app.kurgu.chat.network.GenerationClient
import app.kurgu.chat.network.OpenAiCompatClient
import app.kurgu.chat.repo.CardRepository
import app.kurgu.chat.repo.ChatRepository
import app.kurgu.chat.repo.SettingsRepository
import app.kurgu.chat.workflow.WorkflowRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = KurguDatabase.get(appContext)

    val settingsRepository = SettingsRepository(appContext)
    val workflowRepository = WorkflowRepository(appContext)
    val openAiClient = OpenAiCompatClient()
    val hordeClient = app.kurgu.chat.network.HordeClient()
    val generationClient = GenerationClient(workflowRepository, hordeClient)
    val cardRepository = CardRepository(database.characterDao())
    val chatRepository = ChatRepository(
        chatDao = database.chatDao(),
        messageDao = database.messageDao(),
        characterDao = database.characterDao(),
        settingsRepository = settingsRepository,
        openAiClient = openAiClient,
        hordeClient = hordeClient,
        generationClient = generationClient,
        appContext = appContext
    )
    val characterFactory = CharacterFactory(
        appContext = appContext,
        characterDao = database.characterDao(),
        settingsRepository = settingsRepository,
        openAiClient = openAiClient,
        hordeClient = hordeClient,
        generationClient = generationClient
    )
}
