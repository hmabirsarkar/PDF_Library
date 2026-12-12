package com.example.presentation.navigation

import kotlinx.serialization.Serializable

/**
 * Type-safe Navigation Compose destinations for PDF Library.
 */
sealed interface NavRoute {
    @Serializable
    data object Onboarding : NavRoute

    @Serializable
    data object Home : NavRoute

    @Serializable
    data object Library : NavRoute

    @Serializable
    data object Cloud : NavRoute

    @Serializable
    data object Tools : NavRoute

    @Serializable
    data object Settings : NavRoute

    @Serializable
    data class Reader(val fileId: String, val initialPage: Int = -1) : NavRoute

    @Serializable
    data object NotesAndBookmarks : NavRoute

    @Serializable
    data object Trash : NavRoute

    @Serializable
    data object SecureFolder : NavRoute

    @Serializable
    data object Lock : NavRoute

    @Serializable
    data object AccountDetails : NavRoute

    @Serializable
    data object ActivityLog : NavRoute
}
