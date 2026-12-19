package com.project.payment_gateway.operations.settlement.impl;

import com.project.payment_gateway.common.entity.Money;
import com.project.payment_gateway.common.util.RandomizerUtil;
import com.project.payment_gateway.operations.settlement.BankTransferProcessor;
import com.project.payment_gateway.operations.settlement.dto.BankerTransferResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@Slf4j
public class BankTransferProcessorImpl implements BankTransferProcessor {

    @Override
    public BankerTransferResult initiate(UUID settlementId, UUID merchantId, Money amount,
                                         String bankAccount, String ifsc) {
        // Call the bank API

        String registrationRef = "TXN_" + RandomizerUtil.randomBase64(12);

        log.debug("Bank transfer initiated for settlementId: {}, merchantId: {}, amount: {}, bankAccount: {}, ifsc: {}, registrationRef: {}",
                settlementId, merchantId, amount, bankAccount, ifsc, registrationRef);

        return new BankerTransferResult(registrationRef);
    }
}
