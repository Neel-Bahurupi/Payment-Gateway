package com.project.payment_gateway.payment.service.impl;

import com.project.payment_gateway.common.enums.OrderStatus;
import com.project.payment_gateway.common.exception.BusinessRuleViolationException;
import com.project.payment_gateway.common.exception.DuplicateResourceException;
import com.project.payment_gateway.common.exception.ResourceNotFoundException;
import com.project.payment_gateway.payment.dto.request.OrderRequest;
import com.project.payment_gateway.payment.dto.response.OrderResponse;
import com.project.payment_gateway.payment.dto.response.PaymentResponse;
import com.project.payment_gateway.payment.entity.OrderRecord;
import com.project.payment_gateway.payment.entity.Payment;
import com.project.payment_gateway.payment.mapper.PaymentMapper;
import com.project.payment_gateway.payment.repository.OrderRepository;
import com.project.payment_gateway.payment.repository.PaymentRespository;
import com.project.payment_gateway.payment.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.hibernate.query.Order;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final PaymentRespository paymentRespository;
    private final PaymentMapper paymentMapper;

    @Value("${payment.order.default.expiry.minutes:30}")
    private int defaultOrderExpiryMinutes;

    @Override
    @Transactional
    public OrderResponse create(UUID merchantId, OrderRequest request) {
        if(request.receipt() != null && orderRepository.existsByMerchantIdAndReceipt(merchantId, request.receipt())) {
            throw new DuplicateResourceException("ORDER_RECEIPT_DUPLICATE","Order with receipt already exists for this merchant.");
        }

        OrderRecord order = OrderRecord.builder()
                .merchantId(merchantId)
                .amount(request.amount())
                .orderStatus(OrderStatus.CREATED)
                .attempts(0)
                .notes(request.notes())
                .expiresAt(request.expiresAt() != null ? request.expiresAt() : LocalDateTime.now().plusMinutes(defaultOrderExpiryMinutes))
                .build();

        order = orderRepository.save(order);

        // TODO: Send kafka event about order creation.

        return new OrderResponse(
                order.getId(), order.getMerchantId(),
                order.getReceipt(), order.getAmount(),
                order.getOrderStatus(), order.getAttempts(),
                order.getExpiresAt(), order.getCreatedAt()
        );
    }

    @Override
    public OrderResponse getById(UUID merchantId, UUID orderId) {
        OrderRecord order = orderRepository.findByIdAndMerchantId(orderId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        return new OrderResponse(
                order.getId(), order.getMerchantId(),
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

        if(order.getOrderStatus() == OrderStatus.CANCELLED || order.getOrderStatus() == OrderStatus.PAID) {
            throw new BusinessRuleViolationException("ORDER_CANNOT_BE_CANCELLED", "Order cannot be cancelled as it is already " + order.getOrderStatus());
        }

        order.setOrderStatus(OrderStatus.CANCELLED);
        orderRepository.save(order);

        return new OrderResponse(
                order.getId(), order.getMerchantId(),
                order.getReceipt(), order.getAmount(),
                order.getOrderStatus(), order.getAttempts(),
                order.getExpiresAt(), order.getCreatedAt()
        );
    }

    @Override
    public List<PaymentResponse> listPayments(UUID merchantId, UUID orderId) {
        OrderRecord order =  orderRepository.findByIdAndMerchantId(orderId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        List<Payment> paymentList = paymentRespository.findByOrderId(order.getId());

        return paymentList.stream()
                .map(payment -> paymentMapper.toResponse(payment))
                .collect(Collectors.toList());
    }
}
