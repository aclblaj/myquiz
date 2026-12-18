package com.unitbv.myquiz.error.contract;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiErrorCatalogContractTest {

    @Test
    void everyPublicErrorCodeHasNonBlankTitleAndDetail() throws IOException {
        Properties messages = loadCatalog();

        for (ApiErrorCode code : ApiErrorCode.values()) {
            assertNonBlank(messages, code.titleKey());
            assertNonBlank(messages, code.detailKey());
        }
    }

    @Test
    void catalogContainsNoOrphanErrorKeys() throws IOException {
        Properties messages = loadCatalog();
        Set<String> expectedKeys = new HashSet<>();
        for (ApiErrorCode code : ApiErrorCode.values()) {
            expectedKeys.add(code.titleKey());
            expectedKeys.add(code.detailKey());
        }

        for (String key : messages.stringPropertyNames()) {
            if (key.startsWith("error.")) {
                assertTrue(expectedKeys.contains(key), "Orphan public error key: " + key);
            }
        }
    }

    private Properties loadCatalog() throws IOException {
        Properties messages = new Properties();
        try (InputStream stream = getClass().getResourceAsStream("/error-messages.properties")) {
            assertNotNull(stream, "The public error catalog must be packaged");
            messages.load(stream);
        }
        return messages;
    }

    private void assertNonBlank(Properties messages, String key) {
        String value = messages.getProperty(key);
        assertNotNull(value, "Missing public error message: " + key);
        assertFalse(value.isBlank(), "Blank public error message: " + key);
    }
}
