package com.project.payment_gateway.operations.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class WebhookClientConfig {
    
    @Bean
    public RestClient webhookRestClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(2000); // 5 seconds
        requestFactory.setReadTimeout(5000); // 5 seconds

        return RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }
}
