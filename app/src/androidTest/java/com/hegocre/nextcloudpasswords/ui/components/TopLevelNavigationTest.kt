package com.hegocre.nextcloudpasswords.ui.components

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.hegocre.nextcloudpasswords.ui.NCPScreen
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class TopLevelNavigationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var navController: NavHostController

    private val openFolderRoute = "${NCPScreen.Folders.name}/work"

    @Before
    fun setNavHost() {
        composeTestRule.setContent {
            navController = rememberNavController()
            NavHost(navController = navController, startDestination = NCPScreen.Passwords.name) {
                composable(NCPScreen.Passwords.name) {}
                composable(NCPScreen.Favorites.name) {}
                composable(NCPScreen.Folders.name) {}
                composable(openFolderRoutePattern) {}
            }
        }
    }

    private fun openFolderFromFoldersScreen() = composeTestRule.runOnIdle {
        navController.navigateToTopLevelScreen(NCPScreen.Folders)
        navController.navigate(openFolderRoute)
    }

    private val openFolderRoutePattern = "${NCPScreen.Folders.name}/{folder_uuid}"

    private fun currentRoute() = composeTestRule.runOnIdle { navController.currentDestination?.route }

    @Test
    fun selectingFoldersInsideFolderReturnsToFoldersRoot() {
        openFolderFromFoldersScreen()

        composeTestRule.runOnIdle { navController.navigateToTopLevelScreen(NCPScreen.Folders) }

        assertEquals(NCPScreen.Folders.name, currentRoute())
    }

    @Test
    fun selectingAnotherScreenInsideFolderOpensThatScreen() {
        openFolderFromFoldersScreen()

        composeTestRule.runOnIdle { navController.navigateToTopLevelScreen(NCPScreen.Favorites) }

        assertEquals(NCPScreen.Favorites.name, currentRoute())
    }

    @Test
    fun returningToFoldersFromAnotherScreenKeepsOpenFolder() {
        openFolderFromFoldersScreen()

        composeTestRule.runOnIdle {
            navController.navigateToTopLevelScreen(NCPScreen.Favorites)
            navController.navigateToTopLevelScreen(NCPScreen.Folders)
        }

        assertEquals(openFolderRoutePattern, currentRoute())
    }
}
