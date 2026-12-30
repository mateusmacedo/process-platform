package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.DraftSnapshot;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Lê o rascunho de um processo no serviço dono dele, com a permissão da pessoa
 * do pedido (ADR 0024). Falha com {@code not_found} quando ele não existe no
 * espaço e com {@code forbidden} quando ela não pode lê-lo.
 */
public interface ProcessDrafts {

  Uni<DraftSnapshot> read(WorkspaceId workspace, String processId);
}
