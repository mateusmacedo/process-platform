package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.function.Supplier;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.StoredDraft;
import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Grava o documento de uma revisão antiga como a revisão seguinte do rascunho,
 * sobre a revisão que quem pede leu; nenhuma revisão é apagada.
 *
 * <p>
 * NOTE: as referências do documento não são conferidas, como na gravação do
 * rascunho: a validação mostra o que deixou de existir.
 */
public final class RestoreRevision {

  private static final String STALE_DRAFT = "O rascunho mudou desde a última "
      + "leitura. Recarregue e tente de novo.";

  public record Command(WorkspaceId workspace, ProcessId process, long number,
      DraftRevisionId expected, CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(key, "key");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final DraftDocuments drafts;
  private final Clock clock;
  private final Supplier<DraftRevisionId> revisionIds;
  private final CommandReceipts receipts;

  public RestoreRevision(Grants grants, Definitions definitions,
      DraftDocuments drafts, Clock clock,
      Supplier<DraftRevisionId> revisionIds, CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.drafts = Objects.requireNonNull(drafts, "drafts");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.revisionIds = Objects.requireNonNull(revisionIds, "revisionIds");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<StoredDraft> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.UPDATE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> restored(command,
                stored.result(ProcessSummary.class)),
                context -> ProcessLookup
                    .require(definitions, command.workspace(),
                        command.process())
                    .flatMap(read -> restore(command, granted, read,
                        context))));
  }

  /** NOTE: a repetição relê a revisão gravada, que guarda de onde voltou. */
  private Uni<StoredDraft> restored(Command command, ProcessSummary written) {
    return RevisionLookup
        .require(definitions, command.workspace(), command.process(),
            written.draftRevision().number())
        .flatMap(revision -> drafts
            .find(command.workspace(), command.process(), revision.id())
            .map(document -> new StoredDraft(revision, document)));
  }

  private Uni<StoredDraft> restore(Command command, WorkspaceGrants granted,
      ProcessSummary read, CommandContext context) {
    if (!read.draftRevision().id().equals(command.expected())) {
      throw ProcessError.preconditionFailed(STALE_DRAFT);
    }
    return RevisionLookup
        .require(definitions, command.workspace(), command.process(),
            command.number())
        .flatMap(source -> drafts.find(command.workspace(), command.process(),
            source.id()))
        .flatMap(document -> write(command, granted, read, document, context));
  }

  private Uni<StoredDraft> write(Command command, WorkspaceGrants granted,
      ProcessSummary read, ProcessDocument document, CommandContext context) {
    ProcessDefinition.DraftSaved saved = read.definition().saveDraft(
        read.draftRevision().number(), revisionIds.get(), document.graph(),
        granted.person(), clock.instant());
    DraftRevision revision = saved.revision().restoring(command.number());
    ProcessDefinition.DraftSaved marked = new ProcessDefinition.DraftSaved(
        saved.definition(), revision);
    return drafts
        .put(command.workspace(), command.process(), revision.id(), document)
        .chain(() -> Leftovers.discardingDocumentUnlessWritten(drafts,
            command.workspace(), command.process(), revision.id(),
            definitions.saveDraft(read, marked, context)))
        .map(written -> new StoredDraft(revision, document));
  }
}
