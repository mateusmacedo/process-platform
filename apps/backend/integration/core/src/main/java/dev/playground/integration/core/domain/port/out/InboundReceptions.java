package dev.playground.integration.core.domain.port.out;

import dev.playground.integration.core.domain.model.InboundReception;
import dev.playground.integration.core.domain.model.IntegrationId;
import dev.playground.integration.core.domain.model.ReceptionPage;
import dev.playground.integration.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As recepções das integrações de entrada, para a tela de atividade. A gravação
 * acontece quando a mensagem é tratada; a leitura é paginada, da mais recente.
 */
public interface InboundReceptions {

  Uni<Void> record(WorkspaceId workspace, IntegrationId integration,
      InboundReception reception);

  /** Lê uma página, a partir do cursor (nulo na primeira página). */
  Uni<ReceptionPage> latest(WorkspaceId workspace, IntegrationId integration,
      int limit, String cursor);
}
