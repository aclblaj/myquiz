package com.unitbv.myquiz.app.controller;

import org.junit.jupiter.api.Test;
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.ResponseEntity;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SystemControllerTest {

    @Test
    void systemInfoUsesControlledMessageWhenBuildMetadataFails() {
        BuildProperties buildProperties = mock(BuildProperties.class);
        when(buildProperties.getVersion()).thenThrow(new IllegalStateException("secret build detail"));

        ResponseEntity<Map<String, Object>> response = new SystemController(
                Optional.empty(), Optional.of(buildProperties)).getSystemInfo();

        assertEquals(500, response.getStatusCode().value());
        assertEquals("System information unavailable", response.getBody().get("error"));
        assertFalse(response.getBody().toString().contains("secret build detail"));
    }

    @Test
    void databaseStatusUsesControlledMessageWhenConnectionFails() throws SQLException {
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenThrow(new SQLException("secret database detail"));

        ResponseEntity<Map<String, Object>> response = new SystemController(
                Optional.of(dataSource), Optional.empty()).getDatabaseStatus();

        assertEquals(503, response.getStatusCode().value());
        assertEquals("Database status unavailable", response.getBody().get("error"));
        assertFalse(response.getBody().toString().contains("secret database detail"));
    }
}
