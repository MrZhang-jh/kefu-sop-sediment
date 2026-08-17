package com.boke.kefusopsediment.api;

import jakarta.validation.constraints.Min;
import java.time.LocalDateTime;

public final class DataSyncDtos {
    private DataSyncDtos() {}

    public record SessionSyncRequest(LocalDateTime startTime, LocalDateTime endTime) {}

    public record TicketSyncRequest(@Min(1) Integer startPage, @Min(1) Integer endPage) {}
}
