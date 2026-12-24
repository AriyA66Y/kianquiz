package com.kianquiz.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmokeUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    @Test fun smokeScreenIsVisible() {
        composeRule.onNodeWithTag("smoke_title").assertIsDisplayed()
        composeRule.onNodeWithTag("smoke_body").assertIsDisplayed()
        composeRule.onNodeWithTag("smoke_button").assertIsDisplayed().performClick()
    }
}
