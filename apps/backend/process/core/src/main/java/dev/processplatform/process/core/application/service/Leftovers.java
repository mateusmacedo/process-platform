package dev.processplatform.process.core.application.service;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import io.smallrye.mutiny.Uni;

/**
 * Apaga o documento que a tentativa criou e que nenhuma gravação cita.
 *
 * <p>
 * WHY: só a recusa ({@link ProcessError}) garante que nada foi gravado; em
 * desfecho desconhecido (prazo estourado, falha do cliente) o documento fica,
 * porque o ponteiro pode citá-lo.
 */
final class Leftovers {

  private Leftovers() {
  }

  static Uni<ProcessSummary> discardingDocumentUnlessWritten(
      DraftDocuments drafts, WorkspaceId workspace, ProcessId process,
      DraftRevisionId own, Uni<ProcessSummary> write) {
    return write.onFailure(ProcessError.class)
        .call(refused -> discard(drafts, workspace, process, own))
        .call(written -> written.draftRevision().id().equals(own)
            ? Uni.createFrom().voidItem()
            : discard(drafts, workspace, process, own));
  }

  /** NOTE: a limpeza que falha não troca a resposta; o adaptador a registra. */
  private static Uni<Void> discard(DraftDocuments drafts, WorkspaceId workspace,
      ProcessId process, DraftRevisionId revision) {
    return drafts.remove(workspace, process, revision).onFailure()
        .recoverWithNull();
  }
}
