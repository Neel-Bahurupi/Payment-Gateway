package com.project.payment_gateway.merchant.entity;

import com.project.payment_gateway.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "merchant_webhook_config")
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Builder
public class MerchantWebhookConfig extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "merchant_id", nullable = false)
    private Merchant merchant;

    @Column(nullable = false, length = 500)
    private String targetUrl;

    @Column(length = 255)
    private String webhookSecret;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(length = 1000)
    private String eventTypes; // Comma-separated list of event types

    public boolean isSubscribedToEvent(String eventType) {
        if (eventTypes == null || eventTypes.isBlank()) {
            return true;
        }
        String[] subscribedEvents = eventTypes.split(",");
        for (String subscribedEvent : subscribedEvents) {
            String trimmed = subscribedEvent.trim();
            if (trimmed.equalsIgnoreCase("ALL") || trimmed.equalsIgnoreCase(eventType)) {
                return true;
            }
        }
        return false;
    }
}
