package com.boke.kefusopsediment.api;

import com.boke.kefusopsediment.api.DataSyncDtos.SessionSyncRequest;
import com.boke.kefusopsediment.api.DataSyncDtos.TicketSyncRequest;
import com.boke.kefusopsediment.api.IngestionDtos.BatchResponse;
import com.boke.kefusopsediment.service.DataSyncService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sync")
public class DataSyncController {
    private final DataSyncService service;

    public DataSyncController(DataSyncService service) { this.service = service; }

    @PostMapping("/udesk/sessions")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public BatchResponse sessions(@Valid @RequestBody SessionSyncRequest request) { return service.syncSessions(request); }

    @PostMapping("/udesk/sessions/pending")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public BatchResponse pendingSessions() { return service.syncPendingSessions(); }

    @PostMapping("/udesk/tickets")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public BatchResponse tickets(@Valid @RequestBody TicketSyncRequest request) { return service.syncTickets(request); }
}
