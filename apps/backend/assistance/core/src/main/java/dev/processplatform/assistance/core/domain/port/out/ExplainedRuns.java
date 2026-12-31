package dev.processplatform.assistance.core.domain.port.out;

import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.PathExplanationFact;
import dev.processplatform.assistance.core.domain.model.PathExplanationPage;
import dev.processplatform.assistance.core.domain.model.PathExplanationRun;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Lê as execuções no {@code run}, com a permissão da pessoa do pedido. Falha
 * com {@code not_found}, {@code forbidden} ou, em qualquer outra falha, como
 * fonte sem responder.
 */
public interface ExplainedRuns {

  /** O id da execução mais recente do cartão; vazio se ele não tem nenhuma. */
  Uni<Optional<String>> latestOf(WorkspaceId workspace, String cardId);

  Uni<PathExplanationRun> view(WorkspaceId workspace, String runId);

  /** Uma página da linha do tempo, do fato mais novo ao mais antigo. */
  Uni<PathExplanationPage<PathExplanationFact>> timeline(WorkspaceId workspace,
      String runId, Optional<String> cursor);
}
