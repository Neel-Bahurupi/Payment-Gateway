package com.project.payment_gateway.merchant.mapper;

import com.project.payment_gateway.merchant.dto.response.WebhookConfigResponse;
import com.project.payment_gateway.merchant.entity.MerchantWebhookConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface WebhookConfigMapper {

    @Mapping(target = "webhookSecret", source = "rawSecret")
    WebhookConfigResponse toResponse(MerchantWebhookConfig merchantWebhookConfig, String rawSecret);

    // the entity holds the encrypted secret, so it is never mapped out; the raw
    // one is readable only in the create response
    @Mapping(target = "webhookSecret", ignore = true)
    WebhookConfigResponse toResponse(MerchantWebhookConfig merchantWebhookConfig);

    List<WebhookConfigResponse> toResponseList(List<MerchantWebhookConfig> merchantWebhookConfigs);
}
