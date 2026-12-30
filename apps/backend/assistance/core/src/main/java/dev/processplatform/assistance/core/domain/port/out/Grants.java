package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Pergunta ao {@code access} o que a pessoa do pedido pode fazer no workspace
 * (ADR 0033). Falha com o erro de domínio {@code not_found} quando ela não é
 * membro dele, para não revelar que ele existe.
 */
public interface Grants {

  Uni<WorkspaceGrants> in(WorkspaceId workspace);
}
