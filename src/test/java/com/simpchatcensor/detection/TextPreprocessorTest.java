package com.simpchatcensor.detection;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextPreprocessorTest {
    @Test
    void preservesTrailingSeparatorsWithoutQuadraticRescanning() {
        String source = "hello" + ".".repeat(32768);
        org.junit.jupiter.api.Assertions.assertTimeout(java.time.Duration.ofSeconds(2),
                () -> assertEquals(source, TextPreprocessor.advanced(source)));
        assertEquals("hello world", String.join(" ", TextPreprocessor.tokens("hello, world", true)));
    }
    @Test
    void advancedPreprocessNormalizesLeetAccentsAndSpaces() {
        assertEquals("fuck", TextPreprocessor.advanced("f u c k"));
        assertEquals("ass", TextPreprocessor.advanced("@ $ $"));
        assertEquals("angel", TextPreprocessor.advanced("Áng3l"));
        assertEquals("网警卫", TextPreprocessor.advanced("网-警。卫"));
        assertEquals("网警卫", TextPreprocessor.advanced("网----警-卫"));
    }

    @Test
    void tokenizesNormalizedText() {
        var tokens = TextPreprocessor.tokens("hello, 混蛋!", true);
        assertTrue(tokens.contains("混蛋"), tokens.toString());
    }
}
