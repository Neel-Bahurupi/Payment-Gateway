package com.project.payment_gateway.payment.config;

import com.project.payment_gateway.common.enums.PaymentMethod;
import com.project.payment_gateway.payment.gateway.PaymentAdapter;
import com.project.payment_gateway.payment.gateway.adaptar.CardPaymentAdapter;
import com.project.payment_gateway.payment.gateway.adaptar.NetBankingAdapter;
import com.project.payment_gateway.payment.gateway.adaptar.UpiPaymentAdapter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Configuration
@RequiredArgsConstructor
public class PaymentAdapterConfig {

    private final NetBankingAdapter netBankingAdapter;
    private final UpiPaymentAdapter upiPaymentAdapter;
    private final CardPaymentAdapter cardPaymentAdapter;

    @Bean
    public Map<PaymentMethod, PaymentAdapter> paymentAdapterMap() {
        return Map.of(
                PaymentMethod.CARD, cardPaymentAdapter,
                PaymentMethod.UPI, upiPaymentAdapter,
                PaymentMethod.NETBANKING, netBankingAdapter
        );
    }
}
