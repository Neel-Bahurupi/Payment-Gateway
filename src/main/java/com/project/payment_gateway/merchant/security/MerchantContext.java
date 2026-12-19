package com.project.payment_gateway.merchant.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

import java.util.UUID;

@Component
@Getter
@Setter
@RequestScope
public class MerchantContext {

    private UUID merchantId;
    private String keyId;
    private String idempotencyKey;

}
