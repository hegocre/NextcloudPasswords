package com.hegocre.nextcloudpasswords.ui.components

import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.hegocre.nextcloudpasswords.ui.NCPScreen

/**
 * Opens a screen from the navigation bar or rail. Selecting the screen that is already shown
 * returns to its root, so that a folder opened inside the folders screen can be left in one tap.
 */
fun NavController.navigateToTopLevelScreen(screen: NCPScreen) {
    val isCurrentScreen = NCPScreen.fromRoute(currentDestination?.route) == screen
    if (isCurrentScreen && popBackStack(screen.name, inclusive = false)) return

    navigate(screen.name) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
