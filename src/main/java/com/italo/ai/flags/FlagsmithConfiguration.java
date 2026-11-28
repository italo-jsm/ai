package com.italo.ai.flags;

import org.springframework.ai.chat.client.ChatClientBuilderCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.flagsmith.enabled", havingValue = "true")
@EnableScheduling
class FlagsmithConfiguration {

    @Bean
    FlagsmithFlags flagsmithFlags(
            @Value("${app.flagsmith.flags-url}") String flagsUrl,
            @Value("${app.flagsmith.environment-key}") String environmentKey,
            ApplicationEventPublisher events) {
        if (flagsUrl.isBlank() || environmentKey.isBlank()) {
            throw new IllegalArgumentException("Flagsmith requires a flags URL and environment key");
        }
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(2));
        return new FlagsmithFlags(RestClient.builder()
                .baseUrl(flagsUrl)
                .defaultHeader("X-Environment-Key", environmentKey)
                .requestFactory(factory)
                .build(), events);
    }

    @Bean
    @Profile("ollama")
    ChatClientBuilderCustomizer ollamaModelCustomizer(
            FlagsmithFlags flags,
            @Value("${app.ollama.allowed-models}") String allowedModels) {
        Set<String> models = Arrays.stream(allowedModels.split(","))
                .map(String::strip)
                .filter(model -> !model.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        return builder -> builder.defaultAdvisors(new OllamaModelAdvisor(flags, models));
    }
}
