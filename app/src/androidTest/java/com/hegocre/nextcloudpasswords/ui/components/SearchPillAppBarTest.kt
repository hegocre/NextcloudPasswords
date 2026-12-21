package com.hegocre.nextcloudpasswords.ui.components

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SearchPillAppBarTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var searchQueryState: TextFieldState
    private lateinit var searchBarState: SearchBarState

    private fun setSearchPillAppBar(
        initialText: String = "",
        initialValue: SearchBarValue = SearchBarValue.Collapsed,
        placeholder: String = context.getString(R.string.action_search)
    ) {
        composeTestRule.setContent {
            searchQueryState = rememberTextFieldState(initialText = initialText)
            searchBarState = rememberSearchBarState(initialValue = initialValue)
            NextcloudPasswordsTheme {
                SearchPillAppBar(
                    searchQueryState = searchQueryState,
                    searchBarState = searchBarState,
                    placeholder = placeholder
                )
            }
        }
    }

    @Test
    fun clearButtonClearsTypedQuery() {
        setSearchPillAppBar(initialText = "gps", initialValue = SearchBarValue.Expanded)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.action_clear_search_query))
            .performClick()

        assertEquals("", searchQueryState.text.toString())
    }

    @Test
    fun clearButtonIsHiddenWhenQueryIsEmpty() {
        setSearchPillAppBar(initialText = "", initialValue = SearchBarValue.Expanded)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.action_clear_search_query))
            .assertDoesNotExist()
    }

    @Test
    fun searchFieldShowsGivenPlaceholder() {
        setSearchPillAppBar(initialText = "", initialValue = SearchBarValue.Collapsed, placeholder = "Search (230)")

        composeTestRule.onNodeWithText("Search (230)").assertIsDisplayed()
    }

    @Test
    fun backButtonClosesSearchAndClearsQuery() {
        setSearchPillAppBar(initialText = "gps", initialValue = SearchBarValue.Expanded)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.navigation_back))
            .performClick()

        composeTestRule.waitForIdle()
        assertEquals("", searchQueryState.text.toString())
        assertEquals(SearchBarValue.Collapsed, searchBarState.currentValue)
    }
}
