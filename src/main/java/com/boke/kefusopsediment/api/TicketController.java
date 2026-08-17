package com.boke.kefusopsediment.api;

import com.boke.kefusopsediment.service.TicketService;
import com.boke.kefusopsediment.service.TicketService.TicketDetail;
import com.boke.kefusopsediment.service.TicketService.TicketView;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;

@RestController
@RequestMapping("/api/v1/tickets")
public class TicketController {
    private final TicketService service;

    public TicketController(TicketService service) { this.service = service; }

    @GetMapping
    public Page<TicketView> list(@RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        return service.list(page, size);
    }

    @GetMapping("/{id}")
    public TicketDetail detail(@PathVariable Long id,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "20") int size) {
        return service.detail(id, page, size);
    }

    @PatchMapping("/links/{linkId}")
    public TicketService.LinkReviewResult reviewLink(@PathVariable Long linkId,
                                                      @RequestBody LinkReviewRequest request) {
        return service.reviewLink(linkId, request.accepted());
    }

    public record LinkReviewRequest(boolean accepted) {}
}
