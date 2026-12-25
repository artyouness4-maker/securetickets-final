package com.younes.securetickets.ticket;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** EntityGraph charge le proprietaire et l'agent dans la meme requete SQL. */
public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    // L'isolation est faite ici, dans la requete : WHERE id = ? AND owner_id = ?
    @EntityGraph(attributePaths = {"owner", "assignee"})
    Optional<Ticket> findByIdAndOwnerId(UUID id, UUID ownerId);

    @EntityGraph(attributePaths = {"owner", "assignee"})
    Page<Ticket> findByOwnerId(UUID ownerId, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"owner", "assignee"})
    Page<Ticket> findAll(Pageable pageable);
}
