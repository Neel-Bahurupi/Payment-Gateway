package com.project.payment_gateway.operations.settlement;

import com.project.payment_gateway.common.entity.Money;
import com.project.payment_gateway.operations.settlement.dto.BankerTransferResult;

import java.util.UUID;

public interface BankTransferProcessor {

    BankerTransferResult initiate(UUID setlementId, UUID merchantId, Money amount,
                                  String bankAccount, String ifsc);
}
