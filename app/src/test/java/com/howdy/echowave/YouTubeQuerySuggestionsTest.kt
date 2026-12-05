package com.howdy.echowave

import com.howdy.echowave.data.remote.innertube.parseQueryCompletions
import org.junit.Assert.assertEquals
import org.junit.Test

class YouTubeQuerySuggestionsTest {
    @Test fun `parses provider query completion array and removes duplicates`() {
        assertEquals(
            listOf("kesariya arijit singh", "kesariya brahmastra"),
            parseQueryCompletions("""["kesariya",["kesariya arijit singh","kesariya brahmastra","kesariya arijit singh"],[]]"""),
        )
    }

    @Test fun `invalid or empty completion response is safe`() {
        assertEquals(emptyList<String>(), parseQueryCompletions("not json"))
        assertEquals(emptyList<String>(), parseQueryCompletions("[\"x\",[]]"))
    }
}
