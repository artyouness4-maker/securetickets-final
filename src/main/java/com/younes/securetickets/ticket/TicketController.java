package com.younes.securetickets.ticket;

import com.younes.securetickets.common.PageResponse;
import com.younes.securetickets.ticket.TicketDtos.ChangeStatus;
import com.younes.securetickets.ticket.TicketDtos.CommentView;
import com.younes.securetickets.ticket.TicketDtos.CreateComment;
import com.younes.securetickets.ticket.TicketDtos.CreateTicket;
import com.younes.securetickets.ticket.TicketDtos.TicketView;
import com.younes.securetickets.user.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Traduit HTTP vers le service. Aucune regle de securite metier ici. */
@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<TicketView> list(@RequestParam(defaultValue = "0") int page,
                                         @AuthenticationPrincipal CurrentUser user) {
        return service.list(page, user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketView create(@Valid @RequestBody CreateTicket input, @AuthenticationPrincipal CurrentUser user) {
        return service.create(input, user);
    }

    @GetMapping("/{id}")
    public TicketView get(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return service.get(id, user);
    }

    @PostMapping("/{id}/close")
    public TicketView close(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return service.close(id, user);
    }

    @PatchMapping("/{id}/status")
    public TicketView changeStatus(@PathVariable UUID id, @Valid @RequestBody ChangeStatus input,
                                   @AuthenticationPrincipal CurrentUser user) {
        return service.changeStatus(id, input.status(), user);
    }

    @PostMapping("/{id}/assign")
    public TicketView assignToMe(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return service.assignToMe(id, user);
    }

    @GetMapping("/{id}/comments")
    public List<CommentView> comments(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return service.comments(id, user);
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentView addComment(@PathVariable UUID id, @Valid @RequestBody CreateComment input,
                                  @AuthenticationPrincipal CurrentUser user) {
        return service.addComment(id, input, user);
    }
}
