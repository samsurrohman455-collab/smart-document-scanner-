package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
object SplashRoute

@Serializable
object WelcomeRoute

@Serializable
object DashboardRoute

@Serializable
data class CameraScannerRoute(val appendToSession: Boolean = false)

@Serializable
object CropEditRoute

@Serializable
object FilterSettingsRoute

@Serializable
data class PdfPreviewRoute(val documentId: Long)

@Serializable
data class MyDocumentsRoute(
    val initialTab: String = "ALL",
    val folderId: Long? = null
)

@Serializable
data class PdfToolsRoute(
    val initialTool: String? = null,
    val preselectedDocId: Long? = null
)

@Serializable
data class OcrRoute(val preselectedDocId: Long? = null)

@Serializable
object SettingsRoute
