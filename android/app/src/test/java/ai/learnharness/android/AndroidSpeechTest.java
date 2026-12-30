package ai.learnharness.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import org.junit.Test;

public class AndroidSpeechTest {
    @Test public void splitKeepsAllTextAndPrefersWhitespace() {
        String text = "The next passage continues here.";
        ArrayList<String> chunks = AndroidSpeech.splitText(text, 13);
        assertEquals("The next", chunks.get(0));
        assertEquals(text, String.join("", chunks));
        assertTrue(chunks.stream().allMatch(chunk -> chunk.length() <= 13));
    }

    @Test public void splitDoesNotDivideEmojiSurrogates() {
        String text = "1234🌱abcdefgh";
        ArrayList<String> chunks = AndroidSpeech.splitText(text, 5);
        assertEquals("1234", chunks.get(0));
        assertTrue(chunks.get(1).startsWith("🌱"));
        assertEquals(text, String.join("", chunks));
    }
}
