package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.process.graph.domain.model.Graph;
import io.smallrye.mutiny.Uni;

/**
 * Lê no {@code process} o desenho de uma versão publicada, com a permissão da
 * pessoa do pedido. Falha com {@code not_found}, {@code forbidden} ou, em
 * qualquer outra falha, como fonte sem responder.
 */
public interface ExplainedVersions {

  Uni<Graph> read(WorkspaceId workspace, String processId, int version);
}
