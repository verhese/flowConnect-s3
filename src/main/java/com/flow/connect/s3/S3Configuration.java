package com.flow.connect.s3;

/**
 * Configuration class for S3 connections
 */
public class S3Configuration {
    private String region;
    private String accessKeyId;
    private String secretAccessKey;
    private String bucket;
    private String endpoint;
    private boolean usePathStyle;

    public S3Configuration() {
        this.usePathStyle = false;
    }

    public S3Configuration(String region, String accessKeyId, String secretAccessKey, String bucket) {
        this.region = region;
        this.accessKeyId = accessKeyId;
        this.secretAccessKey = secretAccessKey;
        this.bucket = bucket;
        this.usePathStyle = false;
    }

    // Getters and Setters
    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public String getAccessKeyId() {
        return accessKeyId;
    }

    public void setAccessKeyId(String accessKeyId) {
        this.accessKeyId = accessKeyId;
    }

    public String getSecretAccessKey() {
        return secretAccessKey;
    }

    public void setSecretAccessKey(String secretAccessKey) {
        this.secretAccessKey = secretAccessKey;
    }

    public String getBucket() {
        return bucket;
    }

    public void setBucket(String bucket) {
        this.bucket = bucket;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public boolean isUsePathStyle() {
        return usePathStyle;
    }

    public void setUsePathStyle(boolean usePathStyle) {
        this.usePathStyle = usePathStyle;
    }

    @Override
    public String toString() {
        return "S3Configuration{" +
                "region='" + region + '\'' +
                ", bucket='" + bucket + '\'' +
                ", endpoint='" + endpoint + '\'' +
                ", usePathStyle=" + usePathStyle +
                '}';
    }
}
