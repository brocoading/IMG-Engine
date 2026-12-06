package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable
    data object Onboarding : AppRoute

    @Serializable
    data object Home : AppRoute

    @Serializable
    data object Projects : AppRoute

    @Serializable
    data object Batch : AppRoute

    @Serializable
    data object Settings : AppRoute

    @Serializable
    data object About : AppRoute

    @Serializable
    data class Camera(val scanQrMode: Boolean = false) : AppRoute

    @Serializable
    data class Editor(
        val uriString: String,
        val projectId: Long = -1L,
        val initialTab: Int = 0
    ) : AppRoute

    @Serializable
    data object Export : AppRoute

    @Serializable
    data class ToolWorkspace(
        val toolId: String,
        val initialUri: String? = null
    ) : AppRoute
}
