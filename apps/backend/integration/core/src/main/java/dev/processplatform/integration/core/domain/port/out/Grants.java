package dev.processplatform.integration.core.domain.port.out;

import dev.processplatform.integration.core.domain.model.WorkspaceGrants;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Quem é a pessoa do pedido e o que ela pode fazer no workspace. O adaptador
 * consulta o {@code access} a cada pedido, sem guardar nada entre eles (ADR
 * 0033).
 */
public interface Grants {

  Uni<WorkspaceGrants> in(WorkspaceId workspace);
}
