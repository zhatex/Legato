/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.look

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * TalkBack uses the same semantics as Compose tests: the custom slider has to expose a label, its
 * current position and the SetProgress action (which is how a screen reader moves it), and a
 * decorative preview without a label must not add a slider node.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ThinSliderAccessibilityTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun setProgressChangesTheValueAndFinishesTheDrag() {
        val value = mutableStateOf(0.25f)
        var finished = 0
        rule.setContent {
            ThinSlider(
                value = { value.value },
                onValueChange = { value.value = it },
                onValueChangeFinished = { finished++ },
                contentDescription = "Volume",
            )
        }
        rule.onNodeWithContentDescription("Volume")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    ProgressBarRangeInfo(0.25f, 0f..1f, 0),
                ),
            )
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.6f) }
        rule.runOnIdle {
            assertEquals(0.6f, value.value, 0.0001f)
            assertEquals(1, finished)
        }
        rule.onNodeWithContentDescription("Volume")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    ProgressBarRangeInfo(0.6f, 0f..1f, 0),
                ),
            )
    }

    @Test
    fun disabledSliderIsAnnouncedAsDisabledAndDoesNotMove() {
        var changed = 0
        rule.setContent {
            ThinSlider(
                value = 0.5f,
                onValueChange = { changed++ },
                contentDescription = "Width",
                enabled = false,
            )
        }
        rule.onNodeWithContentDescription("Width")
            .assertIsNotEnabled()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetProgress))
        rule.runOnIdle { assertEquals(0, changed) }
    }

    @Test
    fun decorativeSliderWithoutALabelAddsNoSliderNode() {
        rule.setContent { ThinSlider(value = 0.5f, onValueChange = {}) }
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).assertDoesNotExist()
    }
}
