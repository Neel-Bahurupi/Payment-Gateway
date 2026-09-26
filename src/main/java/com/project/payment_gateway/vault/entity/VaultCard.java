package com.project.payment_gateway.vault.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "vault_card")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class VaultCard {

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

    @Column(nullable = false)
    private String brand; // e.g., Visa, MasterCard, etc.

    @Column(nullable = false)
    private String expiryMonth;

    @Column(nullable = false)
    private String expiryYear;

    @Column(nullable = false)
    private String cardHolderName;

    private LocalDateTime deletedAt;

}
