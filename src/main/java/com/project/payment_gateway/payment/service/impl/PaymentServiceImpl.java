package com.project.payment_gateway.payment.service.impl;

import com.project.payment_gateway.common.enums.EventAggregateType;
import com.project.payment_gateway.common.enums.OrderStatus;
import com.project.payment_gateway.common.enums.PaymentEvent;
import com.project.payment_gateway.common.enums.PaymentStatus;
import com.project.payment_gateway.common.exception.BusinessRuleViolationException;
import com.project.payment_gateway.common.exception.ResourceNotFoundException;
import com.project.payment_gateway.merchant.security.MerchantContext;
import com.project.payment_gateway.payment.dto.request.PaymentInitRequest;
import com.project.payment_gateway.payment.dto.response.PaymentResponse;
import com.project.payment_gateway.payment.entity.OrderRecord;
import com.project.payment_gateway.payment.entity.Payment;
import com.project.payment_gateway.payment.gateway.PaymentGatewayRouter;
import com.project.payment_gateway.payment.gateway.dto.request.PaymentRequest;
import com.project.payment_gateway.payment.gateway.dto.response.PaymentResult;
import com.project.payment_gateway.payment.mapper.PaymentMapper;
import com.project.payment_gateway.payment.outbox.OutboxEventPublisher;
import com.project.payment_gateway.payment.repository.OrderRepository;
import com.project.payment_gateway.payment.repository.PaymentRepository;
import com.project.payment_gateway.payment.service.PaymentService;
import com.project.payment_gateway.payment.statemachine.PaymentTransitionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentGatewayRouter paymentGatewayRouter;
    private final PaymentMapper paymentMapper;
    private final PaymentTransitionService paymentTransitionService;
    private final OutboxEventPublisher outboxEventPublisher;
    private final MerchantContext merchantContext;

    @Override
    @Transactional
    public PaymentResponse initiate(UUID merchantId, PaymentInitRequest request) {
//        OrderRecord order = orderRepository.findByIdAndMerchantId(request.orderId(), merchantId)
//                .orElseThrow(() -> new ResourceNotFoundException("Order", request.orderId()));

        OrderRecord order = orderRepository.findWithLockByIdAndMerchantId(request.orderId(), merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", request.orderId()));

        if (order.getOrderStatus() != OrderStatus.CREATED && order.getOrderStatus() != OrderStatus.ATTEMPTED) {
            throw new BusinessRuleViolationException("ORDER_NOT_PAYABLE",
                    "Order cannot accept a payment in status " + order.getOrderStatus());
        }
        if (order.getExpiresAt() != null && order.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BusinessRuleViolationException("ORDER_EXPIRED",
                    "Order expired at " + order.getExpiresAt());
        }

        order.setOrderStatus(OrderStatus.ATTEMPTED);
        order.setAttempts(order.getAttempts() + 1);

        Payment payment = Payment.builder()
                .order(order)
                .merchantId(merchantId)
                .amount(order.getAmount())
                .status(PaymentStatus.CREATED)
                .method(request.method())
                .methodDetails(request.methodDetails())
                .idempotencyKey(idempotencyKeyFor(merchantId))
                .build();

        payment = paymentRepository.save(payment);

        PaymentRequest paymentRequest = new PaymentRequest(
                payment.getId(),
                request.orderId(),
                merchantId,
                order.getAmount(),
                request.method(),
                request.methodDetails()
        );

        // CREATED -> AUTHORIZING, recorded before the call leaves us, so a crash
        // mid-flight leaves a row that reconciliation can pick up.
        paymentTransitionService.apply(payment, PaymentEvent.AUTHORIZE_ATTEMPT);
        PaymentResult paymentResult = paymentGatewayRouter.initiate(paymentRequest);

        switch (paymentResult) {
            case PaymentResult.Failure failure -> {
                paymentTransitionService.apply(payment, PaymentEvent.AUTHORIZE_FAIL);
                payment.setErrorCode(failure.errorCode());
                payment.setErrorDescription(failure.errorDescription());
                payment.setFailedAt(LocalDateTime.now());

                log.warn("Payment authorization failed for payment id: {}. Error code: {}, Error description: {}",
                        payment.getId(), failure.errorCode(), failure.errorDescription());
            }
            case PaymentResult.Pending pending -> {
                // Stays AUTHORIZING: the customer still has to approve on their bank/UPI app.
                payment.setProcessorReference(pending.registrationRef());

                log.info("Payment authorization pending for payment id: {}. Registration ref: {}",
                        payment.getId(), pending.registrationRef());
            }
            case PaymentResult.Success success -> {
                log.warn("Invalid state");
                return null;
            }
        }

        payment = paymentRepository.save(payment);
        orderRepository.save(order);

        outboxEventPublisher.publish(EventAggregateType.PAYMENT, payment.getId(), "PAYMENT_INITIATED",
                Map.of("orderId", order.getId(),
                        "paymentId", payment.getId(),
                        "merchantId", merchantId.toString(),
                        "paymentStatus", payment.getStatus().name(),
                        "amountUnits", order.getAmount().getAmountUnits(),
                        "amountCurrency", order.getAmount().getCurrency(),
                        "paymentMethod", payment.getMethod())
        );
        return paymentMapper.toResponse(payment);
    }

    private String idempotencyKeyFor(UUID merchantId) {
        String header = merchantContext.getIdempotencyKey();
        return header != null && !header.isBlank()
                ? merchantId + ":" + header
                : UUID.randomUUID().toString();
    }

    @Override
    @Transactional
    public PaymentResponse capture(UUID merchantId, UUID paymentId) {

        Payment payment = paymentRepository.findWithLockByIdAndMerchantId(paymentId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));

        paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_REQUEST);

        PaymentResult paymentResult = paymentGatewayRouter.capture(payment.getMethod(), paymentId);

        switch (paymentResult) {
            case PaymentResult.Success success -> {
                paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_SUCCESS);
                payment.setBankReference(success.bankReference());
                payment.setCapturedAt(LocalDateTime.now());

                log.info("Payment captured successfully for payment id: {}. Bank reference: {}",
                        paymentId, success.bankReference());
            }
            case PaymentResult.Failure failure -> {

                paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_FAIL);
                payment.setErrorCode(failure.errorCode());
                payment.setErrorDescription(failure.errorDescription());

                log.warn("Payment capture failed for payment id: {}. Error code: {}, Error description: {}",
                        paymentId, failure.errorCode(), failure.errorDescription());
            }
            case PaymentResult.Pending pending -> {

                payment.setProcessorReference(pending.registrationRef());

                log.info("Payment capture pending for payment id: {}. Registration ref: {}",
                        paymentId, pending.registrationRef());
            }
        }

        payment = paymentRepository.save(payment);

        outboxEventPublisher.publish(EventAggregateType.PAYMENT, payment.getId(), "PAYMENT_STATUS_CHANGED",
                Map.of("orderId", payment.getOrder().getId().toString(),
                        "paymentId", payment.getId().toString(),
                        "merchantId", merchantId.toString(),
                        "paymentStatus", payment.getStatus().name(),
                        "amountUnits", payment.getAmount().getAmountUnits(),
                        "amountCurrency", payment.getAmount().getCurrency(),
                        "paymentMethod", payment.getMethod())
        );

        return paymentMapper.toResponse(payment);
    }

    @Override
    @Transactional
    public void resolveAuthorization(UUID paymentId, boolean approve, String bankRef, String errorCode, String errorDescription) {
        Payment payment = paymentRepository.findWithLockById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));

        if (payment.getStatus() != PaymentStatus.AUTHORIZING) {
            log.warn("payment is not in Authorizing state, paymentId: {}, status: {}", paymentId, payment.getStatus());
            return;
        }

        OrderRecord orderRecord = payment.getOrder();

        if (approve) {
            paymentTransitionService.apply(payment, PaymentEvent.AUTHORIZE_SUCCESS);
            payment.setBankReference(bankRef);
            payment.setAuthorizedAt(LocalDateTime.now());

            paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_REQUEST);
            PaymentResult captureResult = paymentGatewayRouter.capture(payment.getMethod(), paymentId);

            if (captureResult instanceof PaymentResult.Success) {
                paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_SUCCESS);
                orderRecord.setOrderStatus(OrderStatus.PAID);
            } else if (captureResult instanceof PaymentResult.Failure(String code, String description)) {
                paymentTransitionService.apply(payment, PaymentEvent.CAPTURE_FAIL);
                payment.setErrorCode(code);
                payment.setErrorDescription(description);
            }
        } else {
            paymentTransitionService.apply(payment, PaymentEvent.AUTHORIZE_FAIL);
            payment.setErrorCode(errorCode);
            payment.setErrorDescription(errorDescription);
        }


        paymentRepository.save(payment);
        orderRepository.save(orderRecord);

        outboxEventPublisher.publish(EventAggregateType.PAYMENT, payment.getId(), "PAYMENT_STATUS_CHANGED",
                Map.of("orderId", payment.getOrder().getId(),
                        "paymentId", payment.getId().toString(),
                        "merchantId", payment.getMerchantId().toString(),
                        "paymentStatus", payment.getStatus().name(),
                        "amountUnits", payment.getAmount().getAmountUnits(),
                        "amountCurrency", payment.getAmount().getCurrency(),
                        "paymentMethod", payment.getMethod())
        );

    }


}
