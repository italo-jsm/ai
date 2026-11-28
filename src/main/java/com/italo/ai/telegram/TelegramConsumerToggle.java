package com.italo.ai.telegram;

import com.italo.ai.flags.FlagsmithFlags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.listener.AbstractMessageListenerContainer;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = {"app.telegram.enabled", "app.flagsmith.enabled"}, havingValue = "true")
final class TelegramConsumerToggle {

    private static final Logger log = LoggerFactory.getLogger(TelegramConsumerToggle.class);
    private final RabbitListenerEndpointRegistry registry;
    private final boolean defaultEnabled;

    TelegramConsumerToggle(RabbitListenerEndpointRegistry registry,
            @Value("${spring.rabbitmq.listener.${spring.rabbitmq.listener.type:simple}.auto-startup:true}")
            boolean defaultEnabled) {
        this.registry = registry;
        this.defaultEnabled = defaultEnabled;
    }

    @EventListener
    void reconcile(FlagsmithFlags.Refreshed event) {
        var listener = registry.getListenerContainer(TelegramConsumer.LISTENER_ID);
        boolean enabled = event.flags().isEnabled("telegram_consumer_enabled", defaultEnabled);
        if (enabled && !listener.isRunning()) {
            listener.start();
            log.info("Telegram queue consumption started");
        } else if (!enabled && listener.isRunning()) {
            if (listener instanceof AbstractMessageListenerContainer container) {
                container.setForceStop(true);
            }
            listener.stop();
            log.info("Telegram queue consumption paused");
        }
    }
}
