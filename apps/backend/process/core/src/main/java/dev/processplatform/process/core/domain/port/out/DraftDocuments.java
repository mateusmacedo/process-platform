package dev.processplatform.process.core.domain.port.out;

import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * O documento de cada revisão do rascunho, um objeto imutável por revisão
 * (ADR 0039).
 *
 * <p>
 * NOTE: o objeto é gravado antes do ponteiro; o que ficou sem ponteiro (a
 * gravação do ponteiro foi recusada) é órfão e ninguém o lê. {@code find}
 * falha quando o objeto de uma revisão que existe não está lá.
 */
public interface DraftDocuments {

  Uni<Void> put(WorkspaceId workspace, ProcessId id, DraftRevisionId revision,
      ProcessDocument document);

  Uni<ProcessDocument> find(WorkspaceId workspace, ProcessId id,
      DraftRevisionId revision);

  /** NOTE: só para o documento que nenhuma gravação cita. */
  Uni<Void> remove(WorkspaceId workspace, ProcessId id,
      DraftRevisionId revision);
}
