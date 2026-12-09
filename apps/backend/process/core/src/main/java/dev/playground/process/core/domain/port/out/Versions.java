package dev.playground.process.core.domain.port.out;

import dev.playground.process.core.domain.model.CommandContext;
import dev.playground.process.core.domain.model.DraftRevisionId;
import dev.playground.process.core.domain.model.ProcessDefinition;
import dev.playground.process.core.domain.model.ProcessId;
import dev.playground.process.core.domain.model.ProcessSummary;
import dev.playground.process.core.domain.model.StoredVersion;
import dev.playground.process.core.domain.model.VersionSummary;
import dev.playground.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.List;

/**
 * As versões publicadas, imutáveis (ADR 0039).
 *
 * <p>
 * NOTE: {@code publish} grava a versão, a marca da revisão publicada (a mesma
 * revisão nunca vira duas versões), o número da última versão na definição e
 * o recibo da chave, numa transação; recusa a revisão já publicada com
 * {@code revision_already_published} e a definição que mudou com
 * {@code precondition_failed}, e emite a versão da primeira execução quando
 * outro pedido igual gravou antes. {@code find} emite {@code null} quando a
 * versão não existe.
 */
public interface Versions {

  Uni<StoredVersion> find(WorkspaceId workspace, ProcessId id, int number);

  /** As versões da mais nova para a mais antiga, sem o grafo. */
  Uni<List<VersionSummary>> list(WorkspaceId workspace, ProcessId id);

  Uni<VersionSummary> publish(ProcessSummary read,
      ProcessDefinition.Published published, DraftRevisionId source,
      CommandContext context);

  Uni<Void> deactivate(WorkspaceId workspace, ProcessId id, int number);
}
