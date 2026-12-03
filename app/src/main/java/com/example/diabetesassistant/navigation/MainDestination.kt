package com.example.diabetesassistant.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.composables.icons.lucide.R as LucideR
import com.example.diabetesassistant.R

sealed class MainDestination(
    val route: String,
    @param:StringRes val titleRes: Int,
    @param:DrawableRes val icon: Int,
) {
    data object Home : MainDestination("home", R.string.module_home, LucideR.drawable.lucide_ic_house)

    data object Camera : MainDestination("camera", R.string.module_camera, LucideR.drawable.lucide_ic_camera)

    data object Archive : MainDestination("archive", R.string.module_archive, LucideR.drawable.lucide_ic_archive)

    data object Life : MainDestination("life", R.string.module_life, LucideR.drawable.lucide_ic_user)

    companion object {
        val items: List<MainDestination> = listOf(Home, Archive, Life, Camera)

        fun fromRoute(route: String?): MainDestination =
            items.find { it.route == route } ?: Home
    }
}
