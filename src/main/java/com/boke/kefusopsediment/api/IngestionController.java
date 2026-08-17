package com.boke.kefusopsediment.api;

import com.boke.kefusopsediment.api.IngestionDtos.*;
import com.boke.kefusopsediment.domain.IngestBatch;
import com.boke.kefusopsediment.service.IngestionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class IngestionController {
    private final IngestionService service;
    public IngestionController(IngestionService service) { this.service = service; }

    @PostMapping("/ingestion/udesk/sessions")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public BatchResponse sessions(@RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
                                  @Valid @RequestBody SessionBatchRequest request) {
        return service.ingestSessions(idempotencyKey, request);
    }

    @PostMapping("/ingestion/udesk/sub-session-details")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public BatchResponse subSessionDetails(@RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
                                           @Valid @RequestBody SubSessionDetailRequest request) {
        return service.ingestSubSessionDetail(idempotencyKey, request);
    }

    @PostMapping("/ingestion/udesk/tickets")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public BatchResponse tickets(@RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
                                 @Valid @RequestBody TicketBatchRequest request) {
        return service.ingestTickets(idempotencyKey, request);
    }

    @GetMapping("/batches/{batchId}")
    public IngestBatch batch(@PathVariable Long batchId) {
        return service.getBatch(batchId);
    }

    @GetMapping("/batches")
    public Page<IngestBatch> batches(@RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return service.getBatches(PageRequest.of(Math.max(page, 0), safeSize));
    }
}
