package com.nextgen.demo.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Bean
    RestClient conductorClient(@Value("${demo.conductor.base-url}") String baseUrl) {
        return RestClient.builder().baseUrl(baseUrl).build();
    }

    @Bean
    RestClient reimbursementClient(@Value("${demo.services.reimbursement-url}") String baseUrl) {
        return RestClient.builder().baseUrl(baseUrl).build();
    }
}
