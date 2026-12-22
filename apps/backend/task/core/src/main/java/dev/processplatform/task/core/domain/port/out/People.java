package dev.processplatform.task.core.domain.port.out;

import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WorkspaceMember;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: responde se a pessoa participa do workspace agora e com quais papéis,
 * consultando o {@code access} com a identidade de quem fez o pedido, sem
 * guardar nada entre pedidos (ADR 0033): o papel ganho ou perdido vale na
 * leitura seguinte. {@code member} emite {@code null} quando a pessoa não
 * participa do workspace; a falha do {@code access} chega como falha do
 * {@code Uni}.
 */
public interface People {

  Uni<WorkspaceMember> member(WorkspaceId workspace, PersonId person);
}
