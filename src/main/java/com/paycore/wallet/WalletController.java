package com.paycore.wallet;

import com.paycore.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/wallets")
public class WalletController {
    private final WalletService service;
    public WalletController(WalletService service) { this.service = service; }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public WalletDtos.WalletResponse create(@Valid @RequestBody WalletDtos.CreateWalletRequest request) { return service.create(CurrentUser.id(), request); }
    @GetMapping public List<WalletDtos.WalletResponse> list() { return service.list(CurrentUser.id()); }
    @GetMapping("/{walletId}") public WalletDtos.WalletResponse get(@PathVariable UUID walletId) { return service.get(CurrentUser.id(), walletId); }
}
