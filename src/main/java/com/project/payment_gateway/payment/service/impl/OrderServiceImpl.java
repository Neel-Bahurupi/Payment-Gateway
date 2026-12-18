package com.project.payment_gateway.payment.service.impl;

import com.project.payment_gateway.common.enums.EventAggregateType;
import com.project.payment_gateway.common.enums.OrderStatus;
import com.project.payment_gateway.common.exception.BusinessRuleViolationException;
import com.project.payment_gateway.common.exception.DuplicateResourceException;
import com.project.payment_gateway.common.exception.ResourceNotFoundException;
import com.project.payment_gateway.merchant.service.CustomerService;
import com.project.payment_gateway.payment.dto.request.CreateOrderRequest;
import com.project.payment_gateway.payment.dto.response.OrderResponse;
import com.project.payment_gateway.payment.dto.response.PaymentResponse;
import com.project.payment_gateway.payment.entity.OrderRecord;
import com.project.payment_gateway.payment.entity.Payment;
import com.project.payment_gateway.payment.mapper.OrderMapper;
import com.project.payment_gateway.payment.mapper.PaymentMapper;
import com.project.payment_gateway.payment.outbox.OutboxEventPublisher;
import com.project.payment_gateway.payment.repository.OrderRepository;
import com.project.payment_gateway.payment.repository.PaymentRepository;
import com.project.payment_gateway.payment.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;

    private final PaymentMapper paymentMapper;
    private final OrderMapper orderMapper;

    private final CustomerService customerService;
    private final OutboxEventPublisher outboxEventPublisher;

    @Value("${payment.order.default.expiry.minutes:30}")
    private int defaultOrderExpiryMinutes;

    @Override
    @Transactional
    public OrderResponse create(UUID merchantId, CreateOrderRequest request) {
        if (request.receipt() != null && orderRepository.existsByMerchantIdAndReceipt(merchantId, request.receipt())) {
            throw new DuplicateResourceException("ORDER_RECEIPT_DUPLICATE", "Order with receipt already exists for this merchant.");
        }

        UUID customerId = null;
        if (request.customerDetails() != null) {
            customerId = customerService.findOrCreate(
                    merchantId,
                    request.customerDetails().email(),
                    request.customerDetails().name(),
                    request.customerDetails().phone()
            );
        }

        OrderRecord order = OrderRecord.builder()
                .merchantId(merchantId)
                .customerId(customerId)
                .amount(request.amount())
                .orderStatus(OrderStatus.CREATED)
                .attempts(0)
                .notes(request.notes())
                .receipt(request.receipt())
                .expiresAt(request.expiresAt() != null ? request.expiresAt() : LocalDateTime.now().plusMinutes(defaultOrderExpiryMinutes))
                .build();

        order = orderRepository.save(order);

        outboxEventPublisher.publish(EventAggregateType.ORDER, order.getId(), "ORDER_CREATED",
                Map.of("orderId", order.getId(),
                        "merchantId", merchantId.toString(),
                        "status", order.getOrderStatus().name(),
                        "amountUnits", order.getAmount().getAmountUnits(),
                        "amountCurrency", order.getAmount().getCurrency())
        );

        return orderMapper.toResponse(order);
    }

    @Override
    public OrderResponse getById(UUID merchantId, UUID orderId) {
        OrderRecord order = orderRepository.findByIdAndMerchantId(orderId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        return new OrderResponse(
                order.getId(), order.getMerchantId(),
                order.getCustomerId(),
                order.getReceipt(), order.getAmount(),
                order.getOrderStatus(), order.getAttempts(),
                order.getExpiresAt(), order.getCreatedAt()
        );
    }

    @Override
    @Transactional
    public OrderResponse cancel(UUID merchantId, UUID orderId) {
        OrderRecord order = orderRepository.findByIdAndMerchantId(orderId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        if (order.getOrderStatus() == OrderStatus.CANCELLED || order.getOrderStatus() == OrderStatus.PAID) {
            throw new BusinessRuleViolationException("ORDER_CANNOT_BE_CANCELLED", "Order cannot be cancelled as it is already " + order.getOrderStatus());
        }

        order.setOrderStatus(OrderStatus.CANCELLED);
        orderRepository.save(order);

        outboxEventPublisher.publish(EventAggregateType.ORDER, order.getId(), "ORDER_CANCELLED",
                Map.of("orderId", order.getId(),
                        "merchantId", merchantId.toString(),
                        "status", order.getOrderStatus().name(),
                        "amountUnits", order.getAmount().getAmountUnits(),
                        "amountCurrency", order.getAmount().getCurrency())
        );

        return new OrderResponse(
                order.getId(), order.getMerchantId(),
                order.getCustomerId(),
                order.getReceipt(), order.getAmount(),
                order.getOrderStatus(), order.getAttempts(),
                order.getExpiresAt(), order.getCreatedAt()
        );
    }

    @Override
    public List<PaymentResponse> listPayments(UUID merchantId, UUID orderId) {
        OrderRecord order = orderRepository.findByIdAndMerchantId(orderId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        List<Payment> paymentList = paymentRepository.findByOrderId(order.getId());

        return paymentMapper.toResponseList(paymentList);
    }
}
