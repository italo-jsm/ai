package com.italo.ai.flags;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Arrays;
import java.util.Optional;

public final class FlagsmithFlags {

    private static final Logger log = LoggerFactory.getLogger(FlagsmithFlags.class);
    private final RestClient client;
    private final ApplicationEventPublisher events;
    private volatile Flag[] snapshot = {};

    FlagsmithFlags(RestClient client, ApplicationEventPublisher events) {
        this.client = client;
        this.events = events;
    }

    @Scheduled(fixedDelayString = "${app.flagsmith.refresh-interval:30s}")
    void refresh() {
        try {
            var flags = client.get().retrieve().body(Flag[].class);
            if (flags != null) {
                snapshot = flags;
                events.publishEvent(new Refreshed(this));
            }
        } catch (RestClientException failure) {
            log.warn("Flagsmith refresh failed ({}); retaining the last snapshot",
                    failure.getClass().getSimpleName());
        }
    }

    public boolean isEnabled(String name, boolean fallback) {
        return find(name).map(Flag::enabled).orElse(fallback);
    }

    public Optional<String> value(String name) {
        return find(name).filter(Flag::enabled).map(Flag::value);
    }

    private Optional<Flag> find(String name) {
        return Arrays.stream(snapshot)
                .filter(flag -> flag != null && flag.feature() != null && name.equals(flag.feature().name()))
                .findFirst();
    }

    public record Refreshed(FlagsmithFlags flags) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Flag(Feature feature, boolean enabled, @JsonProperty("feature_state_value") String value) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Feature(String name) {}
}
