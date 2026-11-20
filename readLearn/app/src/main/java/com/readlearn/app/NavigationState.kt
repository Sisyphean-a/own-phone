package com.readlearn.app

enum class AppDestination { HOME, LIBRARY, PRACTICE, PROFILE }

data class NavigationState(
    val destination: AppDestination = AppDestination.HOME,
    val backStack: List<AppDestination> = emptyList(),
) {
    val canGoBack: Boolean
        get() = destination != AppDestination.HOME
}

/**
 * Flow: bottom tabs replace the root route; content actions push a return route; back pops once.
 * Guarantee: the home tab is the terminal route, while practice can return to its actual entry page.
 */
class AppNavigator(initialState: NavigationState = NavigationState()) {
    var state: NavigationState = initialState
        private set

    fun selectTab(destination: AppDestination): NavigationState {
        if (destination != state.destination) {
            state = NavigationState(destination = destination)
        }
        return state
    }

    fun open(destination: AppDestination): NavigationState {
        if (destination != state.destination) {
            state = state.copy(
                destination = destination,
                backStack = state.backStack + state.destination,
            )
        }
        return state
    }

    fun goBack(): NavigationState {
        state = when {
            state.backStack.isNotEmpty() -> state.copy(
                destination = state.backStack.last(),
                backStack = state.backStack.dropLast(1),
            )

            state.destination != AppDestination.HOME -> NavigationState()
            else -> state
        }
        return state
    }
}
