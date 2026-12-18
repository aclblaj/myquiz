package com.unitbv.myquiz.thy.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AdminApiUrlProviderTest {

    @Test
    void derivesAdminEndpointFromAuthApiHostAndOptionalTrailingSlash() {
        AdminApiUrlProvider provider = new AdminApiUrlProvider("https://auth.example.test/context/api/auth/");

        assertEquals("https://auth.example.test/context/api/admin", provider.getAdminApiBaseUrl());
    }

    @Test
    void rejectsAuthUrlThatCannotResolveAdminEndpoint() {
        assertThrows(IllegalArgumentException.class,
                () -> new AdminApiUrlProvider("https://auth.example.test/auth"));
    }
}
