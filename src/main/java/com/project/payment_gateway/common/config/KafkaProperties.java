package com.project.payment_gateway.common.config;

import com.project.payment_gateway.common.enums.EventAggregateType;
import org.springframework.boot.context.properties.ConfigurationProperties;


import java.util.Map;

@ConfigurationProperties(prefix = "app.kafka")
public record KafkaProperties(
        Map<String, String> topics
) {
    public String topicFor(EventAggregateType aggregateType) {
        String topic = topics.get(aggregateType.name().toLowerCase());
        if (topic == null) {
            throw new IllegalStateException("No kafka topic is configured for aggregate type");
        }
        return topic;
    }

}
