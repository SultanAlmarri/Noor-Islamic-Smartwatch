package com.noor.app.testing

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/**
 * The one way a test here gets its Compose rule (`SteadyRuleTest` holds every test to it): a page's work never goes on in
 * a background thread ([SteadyDispatcher] says why that matters). [effects]: another test dispatcher, where a test steps
 * through the work itself (StandardTestDispatcher).
 */
@OptIn(ExperimentalTestApi::class)
inline fun <reified A : ComponentActivity> steadyComposeRule(effects: TestDispatcher = steadyEffects()): AndroidComposeTestRule<ActivityScenarioRule<A>, A> = createAndroidComposeRule<A>(effects)

/** The same for a test that starts the app's own activity itself. */
@OptIn(ExperimentalTestApi::class)
fun steadyEmptyComposeRule(effects: TestDispatcher = steadyEffects()): ComposeTestRule = createEmptyComposeRule(effects)

@OptIn(ExperimentalCoroutinesApi::class)
fun steadyEffects(): TestDispatcher = SteadyDispatcher(UnconfinedTestDispatcher().scheduler)
