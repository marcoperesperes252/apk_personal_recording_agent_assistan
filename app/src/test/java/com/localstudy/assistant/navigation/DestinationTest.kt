package com.localstudy.assistant.navigation

import com.localstudy.assistant.ui.navigation.Destination
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DestinationTest {

    @Test
    fun `transcript route omits the id when it is null`() {
        assertEquals("transcript", Destination.transcriptRoute())
    }

    @Test
    fun `transcript route includes the recording id when provided`() {
        assertEquals("transcript?recordingId=rec-42", Destination.transcriptRoute("rec-42"))
    }

    @Test
    fun `quiz route includes the document id when provided`() {
        assertEquals("quiz?documentId=doc-7", Destination.quizRoute("doc-7"))
    }

    @Test
    fun `quiz route joins multiple documents when provided`() {
        assertEquals(
            "quiz?documentIds=doc-7,doc-8",
            Destination.quizRoute(listOf("doc-7", "doc-8")),
        )
    }

    @Test
    fun `bottom bar only exposes the four top level destinations`() {
        assertEquals(
            listOf("home", "recorder", "documents", "settings"),
            Destination.bottomBarDestinations.map { it.route },
        )
    }
}
