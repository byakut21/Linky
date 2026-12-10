package app.kurgu.chat.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.kurgu.chat.AppContainer
import app.kurgu.chat.ui.screens.AgeGateScreen
import app.kurgu.chat.ui.screens.CardListScreen
import app.kurgu.chat.ui.screens.CharacterCreatorScreen
import app.kurgu.chat.ui.screens.ChatScreen
import app.kurgu.chat.ui.screens.SettingsScreen
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

@Composable
fun KurguApp(container: AppContainer) {
    val navController = rememberNavController()
    val startRoute = if (container.settingsRepository.isAgeVerified()) "cards" else "age_gate"

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        NavHost(navController = navController, startDestination = startRoute) {
            composable("age_gate") {
                AgeGateScreen(
                    onAccept = {
                        container.settingsRepository.setAgeVerified(true)
                        navController.navigate("cards") {
                            popUpTo("age_gate") { inclusive = true }
                        }
                    }
                )
            }

            composable("cards") {
                CardListScreen(
                    cardRepository = container.cardRepository,
                    chatRepository = container.chatRepository,
                    characterFactory = container.characterFactory,
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenCreator = { navController.navigate("create") },
                    onOpenChat = { chatId -> navController.navigate("chat/$chatId") }
                )
            }

            composable(
                route = "chat/{chatId}",
                arguments = listOf(navArgument("chatId") { type = NavType.LongType })
            ) { entry ->
                val chatId = entry.arguments?.getLong("chatId") ?: 0L
                ChatScreen(
                    chatId = chatId,
                    chatRepository = container.chatRepository,
                    onBack = { navController.popBackStack() }
                )
            }

            composable("create") {
                CharacterCreatorScreen(
                    factory = container.characterFactory,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate("settings") },
                    onCreated = { navController.popBackStack() }
                )
            }

            composable("settings") {
                SettingsScreen(
                    settingsRepository = container.settingsRepository,
                    workflowRepository = container.workflowRepository,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
