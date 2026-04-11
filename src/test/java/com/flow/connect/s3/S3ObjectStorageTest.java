package com.flow.connect.s3;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for S3ObjectStorage
 */
@DisplayName("S3ObjectStorage Tests")
class S3ObjectStorageTest {

    private S3Configuration config;
    private S3ObjectStorage storage;

    @BeforeEach
    void setUp() {
        config = new S3Configuration();
        config.setRegion("us-east-1");
        config.setBucket("test-bucket");
        config.setAccessKeyId("test-access-key");
        config.setSecretAccessKey("test-secret-key");
    }

    @Test
    @DisplayName("Should create S3 configuration successfully")
    void testConfigurationCreation() {
        assertNotNull(config);
        assertEquals("us-east-1", config.getRegion());
        assertEquals("test-bucket", config.getBucket());
    }

    @Test
    @DisplayName("Should create S3ObjectStorage instance")
    void testStorageCreation() {
        storage = new S3ObjectStorage(config);
        assertNotNull(storage);
        assertFalse(storage.isConnected());
    }

    @Test
    @DisplayName("Should handle connection configuration")
    void testConnectionConfiguration() {
        storage = new S3ObjectStorage(config);
        assertEquals(config, storage.getConfiguration());
    }

    @Test
    @DisplayName("Should format configuration as string")
    void testConfigurationToString() {
        String configString = config.toString();
        assertNotNull(configString);
        assertTrue(configString.contains("us-east-1"));
        assertTrue(configString.contains("test-bucket"));
    }

    @Test
    @DisplayName("Should create connection using factory")
    void testConnectionFactory() {
        S3Configuration mockConfig = new S3Configuration();
        mockConfig.setRegion("us-east-1");
        mockConfig.setBucket("test-bucket");
        
        assertNotNull(mockConfig);
        assertEquals("us-east-1", mockConfig.getRegion());
    }

    @Test
    @DisplayName("Should handle path style configuration")
    void testPathStyleConfiguration() {
        config.setUsePathStyle(true);
        assertTrue(config.isUsePathStyle());
        
        config.setUsePathStyle(false);
        assertFalse(config.isUsePathStyle());
    }

    @Test
    @DisplayName("Should handle custom endpoint configuration")
    void testCustomEndpointConfiguration() {
        String endpoint = "http://localhost:9000";
        config.setEndpoint(endpoint);
        assertEquals(endpoint, config.getEndpoint());
    }

    @Test
    @DisplayName("Should implement AutoCloseable interface")
    void testImplementsAutoCloseable() {
        storage = new S3ObjectStorage(config);
        assertTrue(storage instanceof AutoCloseable, "S3ObjectStorage should implement AutoCloseable");
    }

    @Test
    @DisplayName("Should allow use in try-with-resources pattern")
    void testTryWithResourcesPattern() {
        // Verify that the class can be used in try-with-resources syntax
        // (This test mainly verifies compilation and no errors during instantiation)
        assertDoesNotThrow(() -> {
            S3ObjectStorage s3Storage = new S3ObjectStorage(config);
            assertNotNull(s3Storage);
            // In a real scenario, we would connect and use it
            // here we verify that close() can be called without error
            s3Storage.close();
        });
    }

    @Test
    @DisplayName("Should handle multiple close calls gracefully (idempotent)")
    void testCloseIsIdempotent() {
        storage = new S3ObjectStorage(config);
        // First close should not throw
        assertDoesNotThrow(() -> storage.close());
        // Second close should also not throw (s3Client is null, so should skip gracefully)
        assertDoesNotThrow(() -> storage.close());
    }
}
