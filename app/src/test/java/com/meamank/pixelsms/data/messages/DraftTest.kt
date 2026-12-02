package com.meamank.pixelsms.data.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftTest {
    @Test fun previewUsesTheFirstNonBlankLine() {
        assertEquals("See you at 5", Draft(body = "\n  See you at 5  \nand later").previewSnippet())
        assertEquals("", Draft(body = "   ").previewSnippet())
        assertEquals("", Draft().previewSnippet())
    }

    @Test fun onlyMeaningfulFieldsCountAsContent() {
        assertFalse(Draft().hasContent)
        assertFalse(Draft(body = "  ").hasContent)
        assertTrue(Draft(body = "hello").hasContent)
        assertTrue(Draft(recipient = "+12025550123").hasContent)
        assertTrue(
            Draft(attachments = listOf(DraftAttachment("content://x/1", "image/jpeg", "a.jpg")))
                .hasContent,
        )
    }

    @Test fun sameContentIgnoresTheTimestamp() {
        val attachment = DraftAttachment("content://x/1", "image/jpeg", "a.jpg")
        val first = Draft("+1", "Hi", listOf(attachment), 1)
        val second = Draft("+1", "Hi", listOf(attachment), 2)
        assertTrue(first.sameContent(second))
        assertFalse(first.sameContent(second.copy(body = "Hi!")))
    }
}
