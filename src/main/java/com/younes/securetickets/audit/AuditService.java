package com.younes.securetickets.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Garde une trace des evenements de securite : en base et dans les journaux. */
@Service
public class AuditService {

    private static final Logger LOG = LoggerFactory.getLogger("AUDIT");

    private final AuditLogRepository logs;

    public AuditService(AuditLogRepository logs) {
        this.logs = logs;
    }

    // REQUIRES_NEW : la trace est conservee meme si l'action auditee echoue et est annulee
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String action, String actor, String target) {
        String safeActor = clean(actor);
        String safeTarget = clean(target);
        logs.save(new AuditLog(action, safeActor, safeTarget));
        LOG.info("action={} actor={} target={}", action, safeActor, safeTarget);
    }

    /** Retire les retours a la ligne (injection de fausses lignes de log) et limite la taille. */
    static String clean(String value) {
        String cleaned = value == null ? "" : value.replaceAll("\\p{C}", "_");
        return cleaned.length() > 254 ? cleaned.substring(0, 254) : cleaned;
    }
}
