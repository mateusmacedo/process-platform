package dev.processplatform.process.core.domain.port.out;

import java.util.List;
import java.util.Set;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.VersionSummary;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As versões publicadas, imutáveis (ADR 0039).
 *
 * <p>
 * NOTE: {@code publish} grava a versão, a marca da revisão publicada (a mesma
 * revisão nunca vira duas versões), o número da última versão na definição e
 * o recibo da chave, numa transação, junto com o índice de uso de cada
 * conexão de {@code connections} (ADR 0044), que marca a conexão como usada e
 * a impede de sair; recusa a revisão já publicada com
 * {@code revision_already_published}, a definição que mudou com
 * {@code precondition_failed} e a conexão que não existe mais no workspace com
 * {@code conflict}, e emite a versão da primeira execução quando outro pedido
 * igual gravou antes. {@code find} emite {@code null} quando a versão não
 * existe.
 */
public interface Versions {

  Uni<StoredVersion> find(WorkspaceId workspace, ProcessId id, int number);

  /** As versões da mais nova para a mais antiga, sem o grafo. */
  Uni<List<VersionSummary>> list(WorkspaceId workspace, ProcessId id);

  Uni<VersionSummary> publish(ProcessSummary read,
      ProcessDefinition.Published published, DraftRevisionId source,
      Set<ConnectionId> connections, CommandContext context);

  Uni<Void> deactivate(WorkspaceId workspace, ProcessId id, int number);
}
