package com.flow.connect.s3;

import com.flow.connect.model.ChannelConfiguration;
import com.flow.connect.exception.ChannelException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Factory for creating and managing S3 object storage connections.
 * Provides singleton pattern support for application-wide instance.
 */
public class S3ConnectionFactory {
    private static final Logger logger = LoggerFactory.getLogger(S3ConnectionFactory.class);

    private static S3ObjectStorage instance;

    /**
     * Create a new S3 storage instance with configuration
     *
     * @param config S3 configuration
     * @return S3ObjectStorage instance
     * @throws ChannelException if connection fails
     */
    public static S3ObjectStorage createConnection(S3Configuration config) throws ChannelException {
        logger.info("Creating new S3 connection");
        S3ObjectStorage storage = new S3ObjectStorage(config);
        
        // Convert to ChannelConfiguration and connect
        ChannelConfiguration channelConfig = new ChannelConfiguration(
            formatEndpoint(config),
            null,                          // callbackUrl (not used for S3)
            null,                          // credentials (embedded in S3Configuration)
            Duration.ofSeconds(30),        // timeout
            buildProperties(config),       // properties
            null,                          // activeEnvironment
            Map.of()                       // environments
        );
        
        storage.connect(channelConfig);
        return storage;
    }

    /**
     * Create and set as singleton instance
     *
     * @param config S3 configuration
     * @return S3ObjectStorage singleton instance
     * @throws ChannelException if connection fails
     */
    public static synchronized S3ObjectStorage createSingleton(S3Configuration config) throws ChannelException {
        if (instance == null || !instance.isConnected()) {
            logger.info("Creating S3 singleton instance");
            instance = createConnection(config);
        }
        return instance;
    }

    /**
     * Get the singleton instance
     *
     * @return S3ObjectStorage singleton instance
     * @throws ChannelException if singleton not initialized
     */
    public static S3ObjectStorage getInstance() throws ChannelException {
        if (instance == null) {
            throw new ChannelException("S3 connection not initialized. Call createSingleton() first");
        }
        return instance;
    }

    /**
     * Close the singleton instance
     */
    public static synchronized void closeSingleton() {
        if (instance != null) {
            logger.info("Closing S3 singleton instance");
            try {
                instance.close();
            } catch (ChannelException e) {
                logger.error("Error closing S3 singleton", e);
            } finally {
                instance = null;
            }
        }
    }

    /**
     * Format endpoint for logging
     */
    private static String formatEndpoint(S3Configuration config) {
        if (config.getEndpoint() != null) {
            return config.getEndpoint();
        }
        return "https://s3." + config.getRegion() + ".amazonaws.com";
    }

    /**
     * Build properties map from configuration
     */
    private static Map<String, String> buildProperties(S3Configuration config) {
        Map<String, String> props = new HashMap<>();
        props.put("bucket", config.getBucket());
        props.put("region", config.getRegion());
        if (config.isUsePathStyle()) {
            props.put("usePathStyle", "true");
        }
        if (config.getEndpoint() != null) {
            props.put("endpoint", config.getEndpoint());
        }
        return props;
    }

    /**
     * Main method for testing the connection
     */
    public static void main(String[] args) {
        if (args.length < 2) {
            logger.error("Usage: java S3ConnectionFactory <region> <bucket> [endpoint] [usePathStyle]");
            logger.error("Example: java S3ConnectionFactory us-east-1 my-bucket http://localhost:9000 true");
            System.exit(1);
        }

        String region = args[0];
        String bucket = args[1];
        String endpoint = args.length > 2 ? args[2] : null;
        boolean usePathStyle = args.length > 3 && Boolean.parseBoolean(args[3]);

        S3Configuration config = new S3Configuration();
        config.setRegion(region);
        config.setBucket(bucket);
        if (endpoint != null && !endpoint.isEmpty()) {
            config.setEndpoint(endpoint);
        }
        config.setUsePathStyle(usePathStyle);

        try {
            S3ObjectStorage storage = createConnection(config);
            
            if (storage.isConnected()) {
                logger.info("✓ S3 connection successful!");
                logger.info("  Configuration: {}", config);
            } else {
                logger.warn("✗ S3 connection failed");
            }

            try {
                storage.close();
            } catch (ChannelException e) {
                logger.error("Error closing storage connection", e);
            }
        } catch (Exception e) {
            logger.error("✗ Failed to establish S3 connection: {}", e.getMessage(), e);
            System.exit(1);
        }
    }
}
