package com.italo.ai.flags;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class FlagsmithEnvironmentProfileTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withPropertyValues(
                    "FLAGSMITH_HOMOLOGATION_ENVIRONMENT_KEY=homologation-key",
                    "FLAGSMITH_ENVIRONMENT_KEY=legacy-production-key");

    @Test
    void localUsesHomologationEvenWhenTheLegacyProductionKeyIsPresent() {
        runner.withPropertyValues("spring.profiles.active=ollama")
                .run(context -> assertThat(context.getEnvironment().getProperty("app.flagsmith.environment-key"))
                        .isEqualTo("homologation-key"));
    }

    @Test
    void productionUsesItsOwnKey() {
        runner.withPropertyValues(
                        "spring.profiles.active=ollama,production",
                        "FLAGSMITH_PRODUCTION_ENVIRONMENT_KEY=production-key")
                .run(context -> assertThat(context.getEnvironment().getProperty("app.flagsmith.environment-key"))
                        .isEqualTo("production-key"));
    }

    @Test
    void productionSupportsTheExistingKubernetesSecret() {
        runner.withPropertyValues("spring.profiles.active=ollama,production")
                .run(context -> assertThat(context.getEnvironment().getProperty("app.flagsmith.environment-key"))
                        .isEqualTo("legacy-production-key"));
    }
}
