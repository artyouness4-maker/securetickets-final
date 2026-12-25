package com.younes.securetickets.ticket;

import com.younes.securetickets.audit.AuditService;
import com.younes.securetickets.common.PageResponse;
import com.younes.securetickets.ticket.TicketDtos.CommentView;
import com.younes.securetickets.ticket.TicketDtos.CreateComment;
import com.younes.securetickets.ticket.TicketDtos.CreateTicket;
import com.younes.securetickets.ticket.TicketDtos.TicketView;
import com.younes.securetickets.user.CurrentUser;
import com.younes.securetickets.user.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class TicketService {

    private static final String STAFF = "hasAnyRole('AGENT', 'ADMIN')";

    private final TicketRepository tickets;
    private final CommentRepository comments;
    private final UserRepository users;
    private final AuditService audit;

    public TicketService(TicketRepository tickets, CommentRepository comments, UserRepository users,
                         AuditService audit) {
        this.tickets = tickets;
        this.comments = comments;
        this.users = users;
        this.audit = audit;
    }

    /**
     * LE point de controle du projet : toute operation sur un ticket passe par ici.
     * On repond 404 et non 403, pour ne pas confirmer que le ticket d'un autre existe.
     */
    private Ticket findAccessible(UUID id, CurrentUser user) {
        Optional<Ticket> ticket = user.isStaff()
                ? tickets.findById(id)
                : tickets.findByIdAndOwnerId(id, user.id());
        return ticket.orElseThrow(() -> {
            if (tickets.existsById(id)) {
                // Le ticket existe mais appartient a quelqu'un d'autre : tentative d'IDOR
                audit.record("TICKET_ACCESS_DENIED", user.email(), id.toString());
            }
            return new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket introuvable");
        });
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketView> list(int page, CurrentUser user) {
        PageRequest request = PageResponse.request(page);
        Page<Ticket> result = user.isStaff()
                ? tickets.findAll(request)
                : tickets.findByOwnerId(user.id(), request);
        return PageResponse.of(result, TicketView::of);
    }

    @Transactional(readOnly = true)
    public TicketView get(UUID id, CurrentUser user) {
        return TicketView.of(findAccessible(id, user));
    }

    public TicketView create(CreateTicket input, CurrentUser user) {
        // Le proprietaire vient de la session, jamais du JSON envoye par le client
        Ticket ticket = tickets.save(new Ticket(input.title().trim(), input.description().trim(),
                input.priority(), users.getReferenceById(user.id())));
        return TicketView.of(ticket);
    }

    /** Le proprietaire peut fermer son ticket. */
    public TicketView close(UUID id, CurrentUser user) {
        return move(findAccessible(id, user), TicketStatus.CLOSED, user);
    }

    @PreAuthorize(STAFF)
    public TicketView changeStatus(UUID id, TicketStatus status, CurrentUser user) {
        return move(findAccessible(id, user), status, user);
    }

    @PreAuthorize(STAFF)
    public TicketView assignToMe(UUID id, CurrentUser user) {
        Ticket ticket = findAccessible(id, user);
        requireNotClosed(ticket);
        ticket.setAssignee(users.getReferenceById(user.id()));
        audit.record("TICKET_ASSIGNED", user.email(), id.toString());
        return TicketView.of(ticket);
    }

    @Transactional(readOnly = true)
    public List<CommentView> comments(UUID id, CurrentUser user) {
        findAccessible(id, user);
        List<Comment> result = user.isStaff()
                ? comments.findByTicketIdOrderByCreatedAt(id)
                : comments.findByTicketIdAndInternalFalseOrderByCreatedAt(id);
        return result.stream().map(CommentView::of).toList();
    }

    public CommentView addComment(UUID id, CreateComment input, CurrentUser user) {
        Ticket ticket = findAccessible(id, user);
        requireNotClosed(ticket);
        boolean internal = Boolean.TRUE.equals(input.internal());
        if (internal && !user.isStaff()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Notes internes reservees a l'equipe");
        }
        return CommentView.of(comments.save(
                new Comment(ticket, users.getReferenceById(user.id()), input.body().trim(), internal)));
    }

    private TicketView move(Ticket ticket, TicketStatus next, CurrentUser user) {
        if (!ticket.getStatus().canMoveTo(next)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Changement de statut impossible");
        }
        ticket.setStatus(next);
        audit.record("TICKET_" + next.name(), user.email(), ticket.getId().toString());
        return TicketView.of(ticket);
    }

    private static void requireNotClosed(Ticket ticket) {
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce ticket est ferme");
        }
    }
}
