package com.rivers.user.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordHasherTest {

    @Test
    void plaintextStoredValueIsRejected() {
        assertFalse(PasswordHasher.verifySelfContained("secret", "secret"));
        assertFalse(PasswordHasher.verifySelfContained("secret", ""));
        assertFalse(PasswordHasher.verifySelfContained("secret", null));
        assertFalse(PasswordHasher.verifySelfContained(null, "secret"));
    }

    @Test
    void pbkdf2RoundTrip() {
        String hash = PasswordHasher.hashSelfContained("s3cret!");
        assertTrue(PasswordHasher.verifySelfContained("s3cret!", hash));
        assertFalse(PasswordHasher.verifySelfContained("wrong", hash));
    }

    @Test
    void dummyVerificationCompletes() {
        assertDoesNotThrow(() -> PasswordHasher.verifyDummy("anything"));
        assertDoesNotThrow(() -> PasswordHasher.verifyDummy(null));
    }
}