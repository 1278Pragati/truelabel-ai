package com.truelabelai.truelabel_ai.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class RestClientConfig {

    @Bean(name = "geminiRestClient")
    public RestClient geminiRestClient(
            @Value("${gemini.api.connect-timeout-ms:5000}") long connectTimeoutMs,
            @Value("${gemini.api.read-timeout-ms:30000}") long readTimeoutMs) {
        return buildRestClient(connectTimeoutMs, readTimeoutMs);
    }

    @Bean(name = "offRestClient")
    public RestClient offRestClient(
            @Value("${openfoodfacts.connect-timeout-ms:3000}") long connectTimeoutMs,
            @Value("${openfoodfacts.read-timeout-ms:8000}") long readTimeoutMs) {
        return buildRestClient(connectTimeoutMs, readTimeoutMs);
    }

    public static RestClient buildRestClient(long connectTimeoutMs, long readTimeoutMs) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        return RestClient.builder().requestFactory(factory).build();
    }

    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper().findAndRegisterModules();
    }
}
