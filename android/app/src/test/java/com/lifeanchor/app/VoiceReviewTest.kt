package com.lifeanchor.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceReviewTest {
    @Test
    fun requestsReviewForLowOrMissingConfidence() {
        assertTrue(needsTranscriptReview(.2f))
        assertFalse(needsTranscriptReview(.7f))
        assertFalse(needsTranscriptReview(1f))
        assertTrue(needsTranscriptReview(-1f))
        assertTrue(needsTranscriptReview(null))
        assertTrue(needsTranscriptReview(Float.NaN))
        assertTrue(needsTranscriptReview(1.1f))
    }

    @Test
    fun clearRoutineCommandsDoNotNeedConfirmationWhenAndroidOmitsConfidence() {
        assertFalse(routineCommandNeedsReview(listOf("Next", "Next step"), null, paused = false))
        assertFalse(routineCommandNeedsReview(listOf("Next.", "text"), floatArrayOf(.2f, .15f), paused = false))
        assertFalse(routineCommandNeedsReview(listOf("Say it again"), floatArrayOf(-1f), paused = false))
        assertFalse(routineCommandNeedsReview(listOf("Resume"), null, paused = true))
        assertFalse(routineCommandNeedsReview(listOf("Next", "Pause"), floatArrayOf(.91f, .25f), paused = false))
    }

    @Test
    fun uncertainOrConflictingRoutineCommandsKeepReview() {
        assertTrue(routineCommandNeedsReview(listOf("Go ahead"), floatArrayOf(.2f), paused = false))
        assertTrue(routineCommandNeedsReview(listOf("What’s next?"), null, paused = false))
        assertTrue(routineCommandNeedsReview(listOf("Next", "Pause"), null, paused = false))
        assertTrue(routineCommandNeedsReview(listOf("Next", "Pause"), floatArrayOf(.72f, .65f), paused = false))
        assertTrue(routineCommandNeedsReview(listOf("Next or pause"), floatArrayOf(.95f), paused = false))
        assertTrue(routineCommandNeedsReview(listOf("Don't advance"), null, paused = false))
    }

    @Test
    fun commonLunchPhrasingsKeepTheSameUnqualifiedLookup() {
        assertTrue(isLunchQuestion("Did I finish my lunch today?"))
        assertTrue(isLunchQuestion("When was lunch?"))
        assertFalse(isLunchQuestion("When was lunch at school?"))
        assertFalse(isLunchQuestion("Did I finish lunch before noon?"))
    }
}
