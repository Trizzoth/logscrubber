package dev.logscrubber.clean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.logscrubber.TestSupport;

class LogRecordScrubberTest {
    @Test
    void dropsMatchingRecordsAndKeepsOthers() {
        String input = "[12:00:00] [main/INFO]: start\n"
            + "[12:00:01] [Render thread/INFO]: [Meteor] hi\n"
            + "[12:00:02] [main/WARN]: keep\n";

        LogRecordScrubber.Result result = LogRecordScrubber.scrub(input, TestSupport.patterns("Meteor"));

        assertTrue(result.changed());
        assertEquals(1, result.removedRecords());
        assertEquals(1, result.removedLines());
        assertEquals("[12:00:00] [main/INFO]: start\n[12:00:02] [main/WARN]: keep\n", result.text());
    }

    @Test
    void dropsWholeEventWhenStackTraceMatches() {
        String input = "[12:00:00] [main/INFO]: Failed\n"
            + "java.lang.RuntimeException: boom\n"
            + "\tat meteordevelopment.meteorclient.Foo.bar(Foo.java:1)\n"
            + "\tat net.minecraft.Other.baz(Other.java:2)\n"
            + "[12:00:01] [main/INFO]: keep\n";

        LogRecordScrubber.Result result = LogRecordScrubber.scrub(input, TestSupport.patterns("Meteor"));

        assertEquals("[12:00:01] [main/INFO]: keep\n", result.text());
        assertEquals(4, result.removedLines());
        assertEquals(1, result.removedRecords());
    }

    @Test
    void preambleLinesAreIndependentAndCrlfSurvives() {
        String input = "\t- meteor-client 1.21.11-82\r\n"
            + "\t|-- safe-dep 1.0\r\n"
            + "\t- other 1.0\r\n";

        LogRecordScrubber.Result result = LogRecordScrubber.scrub(input, TestSupport.patterns("meteor-client"));

        assertEquals("\t|-- safe-dep 1.0\r\n\t- other 1.0\r\n", result.text());
        assertEquals(1, result.removedLines());

        LogRecordScrubber.Result untouched = LogRecordScrubber.scrub(input, TestSupport.patterns("NoSuchThing"));
        assertFalse(untouched.changed());
        assertSame(input, untouched.text());
    }
}
