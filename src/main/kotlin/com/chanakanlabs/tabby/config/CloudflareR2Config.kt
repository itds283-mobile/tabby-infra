package com.chanakanlabs.tabby.config

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import java.net.URI

@Configuration
@ConditionalOnProperty(prefix = "cloudflare.r2", name = ["enabled"], havingValue = "true")
class CloudflareR2Config {
    @Bean
    fun r2Client(properties: CloudflareR2Properties): S3Client {
        return S3Client.builder()
            .credentialsProvider(
                StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(properties.accessKeyId, properties.secretAccessKey),
                ),
            )
            .endpointOverride(URI.create(properties.endpoint.trim()))
            .region(Region.of(properties.region.trim()))
            .serviceConfiguration(
                S3Configuration.builder()
                    .pathStyleAccessEnabled(true)
                    .build(),
            )
            .httpClientBuilder(UrlConnectionHttpClient.builder())
            .build()
    }

    @Bean
    fun r2Presigner(properties: CloudflareR2Properties): S3Presigner {
        return S3Presigner.builder()
            .credentialsProvider(
                StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(properties.accessKeyId, properties.secretAccessKey),
                ),
            )
            .endpointOverride(URI.create(properties.endpoint.trim()))
            .region(Region.of(properties.region.trim()))
            .serviceConfiguration(
                S3Configuration.builder()
                    .pathStyleAccessEnabled(true)
                    .build(),
            )
            .build()
    }
}