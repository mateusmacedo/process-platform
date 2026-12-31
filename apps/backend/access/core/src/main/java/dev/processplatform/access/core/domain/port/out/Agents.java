package dev.processplatform.access.core.domain.port.out;

import java.util.List;

import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite {@code null} quando o workspace não tem o agente.
 * {@code add} e {@code replace} emitem o agente com a versão nova e falham com o
 * erro de domínio {@code agent_name_taken} quando outro agente do workspace já
 * tem o nome, sem diferenciar maiúsculas. {@code replace} falha com
 * {@code precondition_failed} quando a versão lida já não é a gravada.
 *
 * <p>
 * NOTE: quem passa a supervisora recebe a marca de supervisão no vínculo dela,
 * na mesma gravação, para a remoção dela em curso ser recusada; se ela deixou de
 * ser membro ativo, a gravação falha com {@code invalid_input} no campo
 * {@code supervisorId}. Toda gravação leva o {@link NewReceipt} junto, como nas
 * demais portas.
 */
public interface Agents {

  Uni<List<Agent>> in(WorkspaceId workspace);

  Uni<Agent> find(WorkspaceId workspace, AgentId id);

  Uni<Agent> add(WorkspaceId workspace, Agent agent, NewReceipt receipt);

  Uni<Agent> replace(WorkspaceId workspace, Agent read, Agent changed,
      NewReceipt receipt);
}
