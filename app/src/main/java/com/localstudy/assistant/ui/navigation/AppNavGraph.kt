package com.localstudy.assistant.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.localstudy.assistant.ui.screen.documents.DocumentsScreen
import com.localstudy.assistant.ui.screen.home.HomeScreen
import com.localstudy.assistant.ui.screen.quiz.QuizScreen
import com.localstudy.assistant.ui.screen.recorder.RecorderScreen
import com.localstudy.assistant.ui.screen.settings.SettingsScreen
import com.localstudy.assistant.ui.screen.transcript.TranscriptScreen
import com.localstudy.assistant.ui.screen.voice.VoiceAssistantScreen

sealed class Destination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    data object Home : Destination("home", "Inicio", Icons.Rounded.Home)
    data object Recorder : Destination("recorder", "Grabar", Icons.Rounded.Mic)
    data object Documents : Destination("documents", "Documentos", Icons.Rounded.Description)
    data object Settings : Destination("settings", "Ajustes", Icons.Rounded.Settings)
    data object Transcript :
        Destination("transcript?recordingId={recordingId}", "Transcripción", Icons.Rounded.GraphicEq)
    data object Quiz :
        Destination("quiz?documentId={documentId}", "Examen", Icons.Rounded.Quiz)
    data object Voice : Destination("voice", "Asistente de voz", Icons.Rounded.Hearing)

    companion object {
        val bottomBarDestinations: List<Destination> = listOf(Home, Recorder, Documents, Settings)

        fun transcriptRoute(recordingId: String? = null): String =
            if (recordingId == null) "transcript" else "transcript?recordingId=$recordingId"

        fun quizRoute(documentId: String? = null): String =
            if (documentId == null) "quiz" else "quiz?documentId=$documentId"
    }
}

@Composable
fun AppRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            if (Destination.bottomBarDestinations.any { it.route == currentRoute }) {
                NavigationBar {
                    Destination.bottomBarDestinations.forEach { destination ->
                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = { navController.navigateToTopLevel(destination) },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = destination.label,
                                )
                            },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Destination.Home.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding.calculateBottomPadding())
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                ),
        ) {
            composable(Destination.Home.route) {
                HomeScreen(
                    onOpenFeature = { destination -> navController.openFeature(destination) },
                )
            }

            composable(Destination.Recorder.route) { RecorderScreen() }

            composable(Destination.Documents.route) { DocumentsScreen() }

            composable(Destination.Settings.route) { SettingsScreen() }

            composable(Destination.Voice.route) {
                VoiceAssistantScreen(onBack = { navController.popBackStack() })
            }

            composable(
                route = Destination.Transcript.route,
                arguments = listOf(
                    navArgument("recordingId") {
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                TranscriptScreen(
                    recordingId = entry.arguments?.getString("recordingId"),
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = Destination.Quiz.route,
                arguments = listOf(
                    navArgument("documentId") {
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                QuizScreen(
                    documentId = entry.arguments?.getString("documentId"),
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

private fun NavHostController.navigateToTopLevel(destination: Destination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.openFeature(destination: Destination) {
    when (destination) {
        Destination.Transcript -> navigate(Destination.transcriptRoute())
        Destination.Quiz -> navigate(Destination.quizRoute())
        else -> navigate(destination.route)
    }
}
