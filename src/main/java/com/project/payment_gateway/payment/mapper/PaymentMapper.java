package com.project.payment_gateway.payment.mapper;

import com.project.payment_gateway.payment.dto.response.PaymentResponse;
import com.project.payment_gateway.payment.entity.Payment;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface PaymentMapper {
    PaymentResponse toResponse(Payment payment);
}
