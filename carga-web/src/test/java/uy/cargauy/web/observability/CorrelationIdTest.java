package uy.cargauy.web.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import uy.cargauy.common.CorrelationId;

class CorrelationIdTest {

    @AfterEach
    void cleanUp() {
        CorrelationId.clear();
    }

    @Test
    void keepsAValidIncomingId() {
        String fromApp = "b4e8c12a-7f62-4b21-99e1-23847f912b3c";
        assertEquals(fromApp, CorrelationId.resolve(fromApp));
    }

    @Test
    void trimsSpacesAroundTheIncomingId() {
        assertEquals("abc-123", CorrelationId.resolve("  abc-123  "));
    }

    @Test
    void generatesAnIdWhenMissingOrBlank() {
        assertIsUuid(CorrelationId.resolve(null));
        assertIsUuid(CorrelationId.resolve(""));
        assertIsUuid(CorrelationId.resolve("   "));
    }

    @Test
    void replacesIdsThatCouldBreakTheLog() {
        String withNewLine = "abc\nINFO fake log line";
        assertNotEquals(withNewLine, CorrelationId.resolve(withNewLine));
        assertIsUuid(CorrelationId.resolve(withNewLine));
        assertIsUuid(CorrelationId.resolve("a b"));
        assertIsUuid(CorrelationId.resolve("x".repeat(65)));
    }

    @Test
    void generatedIdsAreDifferent() {
        assertNotEquals(CorrelationId.resolve(null), CorrelationId.resolve(null));
    }

    @Test
    void currentIsAvailableUntilCleared() {
        assertFalse(CorrelationId.current().isPresent());
        CorrelationId.set("abc-123");
        assertEquals("abc-123", CorrelationId.current().orElseThrow());
        CorrelationId.clear();
        assertTrue(CorrelationId.current().isEmpty());
    }

    private static void assertIsUuid(String value) {
        assertEquals(value, UUID.fromString(value).toString());
    }
}
