package dev.processplatform.access.core.domain.port.out;

import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite a chave desligada e sem versão quando o workspace
 * nunca a gravou. {@code save} emite a chave com a versão nova e falha com
 * {@code precondition_failed} quando a versão lida já não é a gravada.
 */
public interface AgentOperatorsSettings {

  Uni<AgentOperators> find(WorkspaceId workspace);

  Uni<AgentOperators> save(WorkspaceId workspace, AgentOperators settings,
      NewReceipt receipt);
}
