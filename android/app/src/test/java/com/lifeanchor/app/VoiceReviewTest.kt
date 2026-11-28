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
    fun commonLunchPhrasingsKeepTheSameUnqualifiedLookup() {
        assertTrue(isLunchQuestion("Did I finish my lunch today?"))
        assertTrue(isLunchQuestion("When was lunch?"))
        assertFalse(isLunchQuestion("When was lunch at school?"))
        assertFalse(isLunchQuestion("Did I finish lunch before noon?"))
    }
}
