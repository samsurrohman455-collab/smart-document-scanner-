package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.engine.PdfEngine
import com.example.ui.components.MainNavTab
import com.example.ui.navigation.CameraScannerRoute
import com.example.ui.navigation.CropEditRoute
import com.example.ui.navigation.DashboardRoute
import com.example.ui.navigation.FilterSettingsRoute
import com.example.ui.navigation.MyDocumentsRoute
import com.example.ui.navigation.OcrRoute
import com.example.ui.navigation.PdfPreviewRoute
import com.example.ui.navigation.PdfToolsRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.SplashRoute
import com.example.ui.navigation.WelcomeRoute
import com.example.ui.screens.CameraScannerScreen
import com.example.ui.screens.CropEditScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FilterSettingsScreen
import com.example.ui.screens.MyDocumentsScreen
import com.example.ui.screens.OcrScreen
import com.example.ui.screens.PdfPreviewScreen
import com.example.ui.screens.PdfToolsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.CsPdfScannerTheme
import com.example.ui.viewmodel.DocumentsViewModel
import com.example.ui.viewmodel.ScannerSessionViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PdfEngine.ensureInitialized(applicationContext)

        setContent {
            val docsViewModel: DocumentsViewModel = viewModel()
            val scannerViewModel: ScannerSessionViewModel = viewModel()
            val settings by docsViewModel.userSettings.collectAsStateWithLifecycle()

            CsPdfScannerTheme(themeMode = settings.themeMode) {
                CsPdfScannerApp(
                    docsViewModel = docsViewModel,
                    scannerViewModel = scannerViewModel,
                    onboardingCompleted = settings.onboardingCompleted
                )
            }
        }
    }
}

@Composable
private fun CsPdfScannerApp(
    docsViewModel: DocumentsViewModel,
    scannerViewModel: ScannerSessionViewModel,
    onboardingCompleted: Boolean
) {
    val navController = rememberNavController()

    val navigateTab: (MainNavTab) -> Unit = { tab ->
        when (tab) {
            MainNavTab.HOME -> navController.navigate(DashboardRoute) {
                popUpTo(DashboardRoute) { inclusive = true }
                launchSingleTop = true
            }
            MainNavTab.DOCUMENTS -> navController.navigate(MyDocumentsRoute()) {
                popUpTo(DashboardRoute)
                launchSingleTop = true
            }
            MainNavTab.TOOLS -> navController.navigate(PdfToolsRoute()) {
                popUpTo(DashboardRoute)
                launchSingleTop = true
            }
            MainNavTab.OCR -> navController.navigate(OcrRoute()) {
                popUpTo(DashboardRoute)
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = SplashRoute,
        enterTransition = { fadeIn(animationSpec = tween(220)) },
        exitTransition = { fadeOut(animationSpec = tween(180)) }
    ) {
        composable<SplashRoute> {
            SplashScreen(
                onboardingCompleted = onboardingCompleted,
                onNavigateNext = { goToWelcome ->
                    val dest: Any = if (goToWelcome) WelcomeRoute else DashboardRoute
                    navController.navigate(dest) {
                        popUpTo(SplashRoute) { inclusive = true }
                    }
                }
            )
        }

        composable<WelcomeRoute> {
            WelcomeScreen(
                onGetStarted = {
                    docsViewModel.completeOnboarding()
                    navController.navigate(DashboardRoute) {
                        popUpTo(WelcomeRoute) { inclusive = true }
                    }
                }
            )
        }

        composable<DashboardRoute> {
            DashboardScreen(
                docsViewModel = docsViewModel,
                scannerViewModel = scannerViewModel,
                onOpenCamera = { navController.navigate(CameraScannerRoute(appendToSession = false)) },
                onOpenCropEdit = { navController.navigate(CropEditRoute) },
                onOpenDocuments = { initialTab ->
                    navController.navigate(MyDocumentsRoute(initialTab = initialTab))
                },
                onOpenPdfTools = { navController.navigate(PdfToolsRoute()) },
                onOpenOcr = { docId -> navController.navigate(OcrRoute(preselectedDocId = docId)) },
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onOpenPdfPreview = { docId -> navController.navigate(PdfPreviewRoute(docId)) }
            )
        }

        composable<CameraScannerRoute> { entry ->
            val route = entry.toRoute<CameraScannerRoute>()
            CameraScannerScreen(
                scannerViewModel = scannerViewModel,
                appendToSession = route.appendToSession,
                onBack = { navController.popBackStack() },
                onProceedToCrop = {
                    if (route.appendToSession) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(CropEditRoute)
                    }
                }
            )
        }

        composable<CropEditRoute> {
            CropEditScreen(
                scannerViewModel = scannerViewModel,
                onBack = { navController.popBackStack() },
                onAddMorePages = { navController.navigate(CameraScannerRoute(appendToSession = true)) },
                onProceedToFilters = { navController.navigate(FilterSettingsRoute) }
            )
        }

        composable<FilterSettingsRoute> {
            FilterSettingsScreen(
                scannerViewModel = scannerViewModel,
                docsViewModel = docsViewModel,
                onBack = { navController.popBackStack() },
                onPdfSaved = { docId ->
                    navController.navigate(PdfPreviewRoute(docId)) {
                        popUpTo(DashboardRoute)
                    }
                }
            )
        }

        composable<PdfPreviewRoute> { entry ->
            val route = entry.toRoute<PdfPreviewRoute>()
            PdfPreviewScreen(
                documentId = route.documentId,
                docsViewModel = docsViewModel,
                onBack = { navController.popBackStack() },
                onOpenOcrForDoc = { docId -> navController.navigate(OcrRoute(preselectedDocId = docId)) },
                onOpenToolsForDoc = { docId ->
                    navController.navigate(PdfToolsRoute(preselectedDocId = docId))
                }
            )
        }

        composable<MyDocumentsRoute> { entry ->
            val route = entry.toRoute<MyDocumentsRoute>()
            MyDocumentsScreen(
                initialTab = route.initialTab,
                initialFolderId = route.folderId,
                docsViewModel = docsViewModel,
                onBack = { navController.popBackStack() },
                onNavigateTab = navigateTab,
                onOpenCamera = {
                    scannerViewModel.startNewSession()
                    navController.navigate(CameraScannerRoute(appendToSession = false))
                },
                onOpenPreview = { docId -> navController.navigate(PdfPreviewRoute(docId)) },
                onOpenOcr = { docId -> navController.navigate(OcrRoute(preselectedDocId = docId)) }
            )
        }

        composable<PdfToolsRoute> { entry ->
            val route = entry.toRoute<PdfToolsRoute>()
            PdfToolsScreen(
                preselectedDocId = route.preselectedDocId,
                docsViewModel = docsViewModel,
                scannerViewModel = scannerViewModel,
                onBack = { navController.popBackStack() },
                onNavigateTab = navigateTab,
                onOpenCropEdit = { navController.navigate(CropEditRoute) },
                onOpenPreview = { docId -> navController.navigate(PdfPreviewRoute(docId)) }
            )
        }

        composable<OcrRoute> { entry ->
            val route = entry.toRoute<OcrRoute>()
            OcrScreen(
                preselectedDocId = route.preselectedDocId,
                docsViewModel = docsViewModel,
                onBack = { navController.popBackStack() },
                onNavigateTab = navigateTab
            )
        }

        composable<SettingsRoute> {
            SettingsScreen(
                docsViewModel = docsViewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
