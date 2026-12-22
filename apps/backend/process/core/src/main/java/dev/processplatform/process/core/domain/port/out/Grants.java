package dev.processplatform.process.core.domain.port.out;

import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: responde pela pessoa que fez o pedido, que o adaptador conhece pela
 * requisição, e consulta o {@code access} a cada comando, sem guardar nada
 * entre pedidos (ADR 0033). Quem não participa do workspace recebe as
 * permissões vazias; a falha do {@code access} chega como falha do
 * {@code Uni}.
 */
public interface Grants {

  Uni<WorkspaceGrants> in(WorkspaceId workspace);
}
