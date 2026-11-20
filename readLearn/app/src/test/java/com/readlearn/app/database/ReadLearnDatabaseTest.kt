package com.readlearn.app.database

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadLearnDatabaseTest {
    @Test
    fun legacyOrdinalMappingRequiresAVerifiedCompatibleQuestionOrder() {
        assertTrue(
            ReadLearnDatabase.isLegacyQuestionOrderCompatible(
                "upper",
                "60bf0147e9cec24a32b7bb5598c66c65f1046647857074680c277fb9d9c4c636",
            ),
        )
        assertTrue(
            ReadLearnDatabase.isLegacyQuestionOrderCompatible(
                "lower",
                "8a25da0dae4a5045f1a561976e888de8e96b2b4baf849a80b718a2014ac30470",
            ),
        )
        assertFalse(ReadLearnDatabase.isLegacyQuestionOrderCompatible("upper", "changed"))
        assertFalse(ReadLearnDatabase.isLegacyQuestionOrderCompatible("new-document", null))
    }
}
