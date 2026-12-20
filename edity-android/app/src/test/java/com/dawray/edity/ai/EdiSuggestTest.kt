package com.dawray.edity.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EdiSuggestTest {
    @Test fun everySuggestionIsUnderstoodWhenTapped() {
        for (k in EdiCommands.all) {
            assertEquals(k.id, EdiCommands.byRules(EdiCommands.phrase(k))?.id)
        }
    }

    @Test fun unclearRequestsGetCloseSuggestions() {
        val s = EdiCommands.suggest("make the caption pop more")
        assertTrue(s.isNotEmpty() && s.size <= 3)
        assertTrue(s.all { k -> k.keywords.flatten().contains("caption") })
        assertEquals(3, EdiCommands.suggest("xyzzy").size)
    }
}
