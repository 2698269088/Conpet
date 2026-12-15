package com.conpet.qqbot.config;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Log4jConfigurationTest {
    @Test
    void log4jConfigurationIsBundledWithConsoleAndRootRollingFile() throws Exception {
        try (InputStream input = getClass().getResourceAsStream("/log4j2.xml")) {
            assertNotNull(input);
            String xml = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(xml.contains("name=\"Console\""));
            assertTrue(xml.contains("name=\"RollingFile\""));
            assertTrue(xml.contains("fileName=\"conpet.log\""));
            assertTrue(xml.contains("conpet-%d{yyyy-MM-dd}-%i.log.gz"));
        }
    }

    @Test
    void slf4jIsBoundToLog4j2() {
        assertEquals(
                "Log4jLoggerFactory",
                LoggerFactory.getILoggerFactory().getClass().getSimpleName()
        );
    }
}
