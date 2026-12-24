package com.paycore.transfer;

import com.paycore.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class TransferController {
    private final TransferService service;
    public TransferController(TransferService service) { this.service = service; }
    @PostMapping("/transfers") @ResponseStatus(HttpStatus.CREATED)
    public TransferDtos.TransferResponse create(@RequestHeader(value="Idempotency-Key", required=false) String key,
                                                 @Valid @RequestBody TransferDtos.CreateTransferRequest request) {
        return service.create(CurrentUser.id(), key, request);
    }
    @GetMapping("/transfers/{transferId}")
    public TransferDtos.TransferResponse get(@PathVariable UUID transferId) { return service.get(CurrentUser.id(), transferId); }
    @GetMapping("/transactions")
    public List<TransferDtos.TransferResponse> history(@RequestParam(defaultValue="20") @Min(1) @Max(100) int limit,
                                                        @RequestParam(defaultValue="0") @Min(0) int offset) {
        return service.history(CurrentUser.id(), limit, offset);
    }
    @GetMapping("/wallets/{walletId}/ledger")
    public List<TransferDtos.LedgerEntryResponse> ledger(@PathVariable UUID walletId,
                                                          @RequestParam(defaultValue="20") @Min(1) @Max(100) int limit,
                                                          @RequestParam(defaultValue="0") @Min(0) int offset) {
        return service.ledger(CurrentUser.id(), walletId, limit, offset);
    }
}
