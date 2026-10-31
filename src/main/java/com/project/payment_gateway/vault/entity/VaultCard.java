package com.project.payment_gateway.vault.entity;

import com.project.payment_gateway.common.entity.BaseEntity;
import com.project.payment_gateway.common.enums.CardBrand;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "vault_card")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VaultCard extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 4)
    private String lastFour; // last four digits of the card number

    @Column(nullable = false, length = 6)
    private String bin; // first six digits of the card number

    @Column(nullable = false)
    private byte[] encryptedPan; // encrypted Primary Account Number (PAN)

    @Column(nullable = false)
    private byte[] encryptedDek; // encrypted Data Encryption Key (DEK) used for encrypting the PAN

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CardBrand brand; // e.g., Visa, MasterCard, etc.

    @Column(nullable = false)
    private String expiryMonth;

    @Column(nullable = false)
    private String expiryYear;

    @Column(nullable = false)
    private String cardHolderName;

    private LocalDateTime deletedAt;

}
