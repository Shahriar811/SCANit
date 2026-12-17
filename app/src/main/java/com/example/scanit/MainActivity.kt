package com.example.scanit

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.scanit.ui.AiSummaryScreen
import com.example.scanit.ui.ContinuousScanScreen
import com.example.scanit.ui.CreditsScreen
import com.example.scanit.ui.DocumentExportScreen
import com.example.scanit.ui.DocumentScanScreen
import com.example.scanit.ui.ExportScreen
import com.example.scanit.ui.HomeScreen
import com.example.scanit.ui.ImageCropScreen
import com.example.scanit.ui.MultiImageTextPreviewScreen
import com.example.scanit.ui.SettingsScreen
import com.example.scanit.ui.TextPreviewScreen
import com.example.scanit.ui.common.LiquidGlassBackdrop
import com.example.scanit.ui.theme.SCANitTheme
import com.example.scanit.ui.viewmodel.AiSummaryViewModel
import com.example.scanit.ui.viewmodel.ExportViewModel
import com.example.scanit.ui.viewmodel.SettingsViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        super.onCreate(savedInstanceState)
        setContent {
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModelFactory(dataStore)
            )
            val isDarkTheme by settingsViewModel.isDarkTheme.collectAsState(initial = true)
            val glassIntensity by settingsViewModel.glassIntensity.collectAsState(
                initial = SettingsViewModel.DEFAULT_GLASS_INTENSITY
            )
            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !isDarkTheme
                    controller.isAppearanceLightNavigationBars = !isDarkTheme
                }
            }
            SCANitTheme(
                darkTheme = isDarkTheme,
                glassIntensity = glassIntensity
            ) {
                SCANitApp(settingsViewModel = settingsViewModel)
            }
        }
    }
}

@Composable
fun SCANitApp(settingsViewModel: SettingsViewModel) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val aiSummaryViewModel: AiSummaryViewModel = viewModel()
    val exportViewModel: ExportViewModel = viewModel()

    val groqApiKey = settingsViewModel.groqApiKey
    val groqModel = SettingsViewModel.GROQ_MODEL
    val ocrIgnoreNumbers by settingsViewModel.ocrIgnoreNumbers.collectAsState(initial = false)
    val defaultPdfSize by settingsViewModel.pdfPageSize.collectAsState(initial = "A4")

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                slideInHorizontally(
                    initialOffsetX = { it / 5 },
                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                ) + fadeIn(animationSpec = tween(220))
            },
            exitTransition = {
                slideOutHorizontally(
                    targetOffsetX = { -it / 6 },
                    animationSpec = tween(220, easing = FastOutSlowInEasing)
                ) + fadeOut(animationSpec = tween(180))
            },
            popEnterTransition = {
                slideInHorizontally(
                    initialOffsetX = { -it / 6 },
                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                ) + fadeIn(animationSpec = tween(220))
            },
            popExitTransition = {
                slideOutHorizontally(
                    targetOffsetX = { it / 5 },
                    animationSpec = tween(220, easing = FastOutSlowInEasing)
                ) + fadeOut(animationSpec = tween(180))
            }
        ) {
            composable("home") {
                HomeScreen(
                    onSettingsClicked = { navController.navigate("settings") },
                    onContinuousScanClicked = { navController.navigate("continuous_scan") },
                    onDocumentScanClicked = { navController.navigate("document_scan") },
                    onAiSummaryClicked = {
                        aiSummaryViewModel.resetSession()
                        navController.navigate("ai_summary")
                    },
                    onSummarizeFileClicked = { file ->
                        aiSummaryViewModel.startWithImageUri(
                            context = context,
                            uri = Uri.fromFile(file),
                            sourceLabel = file.name,
                            apiKey = groqApiKey,
                            model = groqModel,
                            ignoreNumbers = ocrIgnoreNumbers
                        )
                        navController.navigate("ai_summary")
                    }
                )
            }
            composable("settings") {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenCredits = { navController.navigate("credits") }
                )
            }
            composable("credits") {
                CreditsScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable("ai_summary") {
                AiSummaryScreen(
                    viewModel = aiSummaryViewModel,
                    settingsViewModel = settingsViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onExportSummary = { summaryText ->
                        exportViewModel.setTextExport(
                            text = summaryText,
                            defaultTitle = "Article Summary",
                            defaultPageSize = defaultPdfSize
                        )
                        navController.navigate("export_studio")
                    }
                )
            }
            composable("continuous_scan") {
                ContinuousScanScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToExport = { uris ->
                        exportViewModel.setDocumentExport(uris, defaultPdfSize)
                        navController.navigate("text_preview_session")
                    }
                )
            }
            composable("text_preview_session") {
                val session by exportViewModel.state.collectAsState()
                MultiImageTextPreviewScreen(
                    imageUris = session.documentImageUris,
                    settingsViewModel = settingsViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToNext = { text ->
                        exportViewModel.setTextExport(
                            text = text,
                            defaultTitle = "",
                            defaultPageSize = defaultPdfSize
                        )
                        navController.navigate("export_studio")
                    },
                    onSummarizeText = { text ->
                        aiSummaryViewModel.startWithText(
                            text = text,
                            apiKey = groqApiKey,
                            model = groqModel,
                            sourceLabel = "${session.documentImageUris.size} scanned page${if (session.documentImageUris.size > 1) "s" else ""}"
                        )
                        navController.navigate("ai_summary")
                    }
                )
            }
            composable("text_preview/{imageUri}") { backStackEntry ->
                val imageUri = backStackEntry.arguments?.getString("imageUri")?.let { Uri.parse(it) }
                if (imageUri != null) {
                    TextPreviewScreen(
                        imageUri = imageUri,
                        settingsViewModel = settingsViewModel,
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToNext = { text ->
                            exportViewModel.setTextExport(
                                text = text,
                                defaultTitle = "",
                                defaultPageSize = defaultPdfSize
                            )
                            navController.navigate("export_studio")
                        },
                        onSummarizeText = { text ->
                            aiSummaryViewModel.startWithText(
                                text = text,
                                apiKey = groqApiKey,
                                model = groqModel,
                                sourceLabel = "Scanned Text"
                            )
                            navController.navigate("ai_summary")
                        }
                    )
                }
            }
            composable("export_studio") {
                ExportScreen(
                    exportViewModel = exportViewModel,
                    settingsViewModel = settingsViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateHome = {
                        navController.navigate("home") {
                            popUpTo("home") { inclusive = true }
                        }
                    }
                )
            }
            composable("document_scan") {
                DocumentScanScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToExport = { uris ->
                        exportViewModel.setDocumentExport(uris, defaultPdfSize)
                        navController.navigate("document_export_studio")
                    }
                )
            }
            composable("crop/{imageUri}") { backStackEntry ->
                val imageUri = backStackEntry.arguments?.getString("imageUri")?.let { Uri.parse(it) }
                if (imageUri != null) {
                    ImageCropScreen(
                        imageUri = imageUri,
                        onNavigateBack = { navController.popBackStack() },
                        onCropCompleted = { croppedUri ->
                            navController.previousBackStackEntry?.savedStateHandle?.set("croppedUri", croppedUri.toString())
                            navController.popBackStack()
                        }
                    )
                }
            }
            composable("document_export_studio") {
                val session by exportViewModel.state.collectAsState()
                DocumentExportScreen(
                    imageUris = session.documentImageUris,
                    settingsViewModel = settingsViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateHome = {
                        navController.navigate("home") {
                            popUpTo("home") { inclusive = true }
                        }
                    },
                    onExtractTextAndSummarize = { uris ->
                        aiSummaryViewModel.startWithImages(
                            context = context,
                            uris = uris,
                            sourceLabel = "${uris.size} scanned page${if (uris.size > 1) "s" else ""}",
                            apiKey = groqApiKey,
                            model = groqModel,
                            ignoreNumbers = ocrIgnoreNumbers
                        )
                        navController.navigate("ai_summary")
                    }
                )
            }
        }
    }
}
