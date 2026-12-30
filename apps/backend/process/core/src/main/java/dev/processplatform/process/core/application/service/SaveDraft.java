package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.StoredDraft;
import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Grava o documento como a revisão seguinte do rascunho, sobre a revisão que
 * quem pede leu; outra recusa com {@code precondition_failed}, com a corrente
 * para o editor reler (ADR 0039).
 */
public final class SaveDraft {

  private static final String STALE_DRAFT = "O rascunho mudou desde a última "
      + "leitura. Recarregue e tente de novo.";

  public record Command(WorkspaceId workspace, ProcessId process,
      DraftRevisionId expected, ProcessDocument document,
      CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(document, "document");
    }
  }

  private final Grants grants;
  private final CommandReceipts receipts;
  private final Definitions definitions;
  private final DraftDocuments drafts;
  private final Clock clock;
  private final Supplier<DraftRevisionId> revisionIds;

  public SaveDraft(Grants grants, Definitions definitions,
      DraftDocuments drafts, Clock clock,
      Supplier<DraftRevisionId> revisionIds,
      CommandReceipts receipts) {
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
            .run(stored -> storedDraft(command,
                stored.result(ProcessSummary.class)),
                context -> ProcessLookup
                    .require(definitions, command.workspace(),
                        command.process())
                    .flatMap(read -> save(command, granted, read, context))));
  }

  private Uni<StoredDraft> storedDraft(Command command,
      ProcessSummary written) {
    return drafts
        .find(command.workspace(), command.process(),
            written.draftRevision().id())
        .map(document -> new StoredDraft(written.draftRevision(), document));
  }

  private Uni<StoredDraft> save(Command command, WorkspaceGrants granted,
      ProcessSummary read, CommandContext context) {
    if (!read.draftRevision().id().equals(command.expected())) {
      throw ProcessError.preconditionFailed(STALE_DRAFT);
    }
    ProcessDefinition.DraftSaved saved = read.definition().saveDraft(
        read.draftRevision().number(), revisionIds.get(),
        command.document().graph(), granted.person(), clock.instant());
    DraftRevisionId revision = saved.revision().id();
    return drafts
        .put(command.workspace(), command.process(), revision,
            command.document())
        .chain(() -> Leftovers.discardingDocumentUnlessWritten(drafts,
            command.workspace(), command.process(), revision,
            definitions.saveDraft(read, saved, context)))
        .map(written -> new StoredDraft(saved.revision(),
            command.document()));
  }
}
