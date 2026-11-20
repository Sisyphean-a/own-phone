package com.readlearn.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationStateTest {
    @Test
    fun practiceReturnsToThePageThatOpenedIt() {
        val navigator = AppNavigator()

        navigator.selectTab(AppDestination.LIBRARY)
        navigator.open(AppDestination.PRACTICE)

        assertEquals(AppDestination.LIBRARY, navigator.goBack().destination)
        assertTrue(navigator.state.canGoBack)
        assertEquals(AppDestination.HOME, navigator.goBack().destination)
        assertFalse(navigator.state.canGoBack)
    }

    @Test
    fun bottomTabSelectionReplacesRootHistory() {
        val navigator = AppNavigator()

        navigator.selectTab(AppDestination.LIBRARY)
        navigator.selectTab(AppDestination.PROFILE)

        assertEquals(AppDestination.HOME, navigator.goBack().destination)
        assertFalse(navigator.state.canGoBack)
    }

    @Test
    fun practiceTabSelectionDoesNotCreateNestedReturn() {
        val navigator = AppNavigator()

        navigator.selectTab(AppDestination.LIBRARY)
        navigator.selectTab(AppDestination.PRACTICE)

        assertEquals(AppDestination.HOME, navigator.goBack().destination)
        assertFalse(navigator.state.canGoBack)
    }

    @Test
    fun selectingTheCurrentTabDoesNotResetItsState() {
        val navigator = AppNavigator()

        navigator.open(AppDestination.PRACTICE)
        val before = navigator.state

        assertEquals(before, navigator.selectTab(AppDestination.PRACTICE))
    }
}
