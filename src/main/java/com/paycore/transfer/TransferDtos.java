package com.paycore.transfer;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public final class TransferDtos {
    private TransferDtos() {}
    public record CreateTransferRequest(@NotNull java.util.UUID sourceWalletId,
                                        @NotNull java.util.UUID destinationWalletId,
                                        @NotNull @DecimalMin(value="0.0001") BigDecimal amount,
                                        @Size(max=100) String reference) {}
    public record TransferResponse(String id, String sourceWalletId, String destinationWalletId,
                                    BigDecimal amount, String currency, String status, String createdAt) {}
    public record LedgerEntryResponse(String id, String transferId, String walletId, String entryType,
                                      BigDecimal amount, String currency, String createdAt) {}
}
