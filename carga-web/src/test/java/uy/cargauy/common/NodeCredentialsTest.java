package uy.cargauy.common;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class NodeCredentialsTest {

    @Test
    void secretIsRandomAndUrlSafe() {
        String a = NodeCredentials.newSecret();
        String b = NodeCredentials.newSecret();
        assertEquals(43, a.length());
        assertEquals(43, b.length());
        assertNotEquals(a, b);
        assertTrue(a.matches("[A-Za-z0-9_-]+"));
    }

    @Test
    void hashIsSha256HexAndDoesNotContainSecret() {
        String secret = NodeCredentials.newSecret();
        String hash = NodeCredentials.hash(secret);
        assertEquals(64, hash.length());
        assertTrue(hash.matches("[0-9a-f]+"));
        assertFalse(hash.contains(secret));
    }

    @Test
    void matchesOnlyTheRightSecret() {
        String secret = NodeCredentials.newSecret();
        String stored = NodeCredentials.hash(secret);
        assertTrue(NodeCredentials.matches(secret, stored));
        assertFalse(NodeCredentials.matches(NodeCredentials.newSecret(), stored));
        assertFalse(NodeCredentials.matches(null, stored));
        assertFalse(NodeCredentials.matches(secret, null));
    }

    @Test
    void formatAndParseRoundTrip() {
        String secret = NodeCredentials.newSecret();
        NodeCredentials.Parsed parsed = NodeCredentials.parse(NodeCredentials.format(101, secret));
        assertNotNull(parsed);
        assertEquals(101, parsed.nodeId());
        assertEquals(secret, parsed.secret());
    }

    @Test
    void parseRejectsInvalidFormats() {
        assertNull(NodeCredentials.parse(null));
        assertNull(NodeCredentials.parse(""));
        assertNull(NodeCredentials.parse("abc"));            // sin punto
        assertNull(NodeCredentials.parse(".secreto"));       // sin id
        assertNull(NodeCredentials.parse("101."));           // sin secreto
        assertNull(NodeCredentials.parse("abc.secreto"));    // id no numérico
        assertNull(NodeCredentials.parse("-5.secreto"));     // id negativo
        assertNull(NodeCredentials.parse("0.secreto"));      // id cero
        assertNull(NodeCredentials.parse("101.sec reto"));   // caracteres inválidos
    }
}