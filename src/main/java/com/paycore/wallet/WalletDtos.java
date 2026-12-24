package com.paycore.wallet;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

public final class WalletDtos {
    private WalletDtos() {}
    public record CreateWalletRequest(@NotBlank @Pattern(regexp="^[A-Z]{3}$") String currency) {}
    public record WalletResponse(String id, String currency, BigDecimal availableBalance, String status) {}
}
