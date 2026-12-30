package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessNames;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * A cópia do processo, com o nome {@code (cópia N)} e o rascunho corrente
 * copiado; a mesma chave de idempotência devolve a cópia da primeira vez.
 */
public final class DuplicateProcess {

  public record Command(WorkspaceId workspace, ProcessId process,
      CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(key, "key");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final DraftDocuments drafts;
  private final CommandReceipts receipts;
  private final Clock clock;
  private final Supplier<ProcessId> processIds;
  private final Supplier<DraftRevisionId> revisionIds;

  public DuplicateProcess(Grants grants, Definitions definitions,
      DraftDocuments drafts, CommandReceipts receipts, Clock clock,
      Supplier<ProcessId> processIds, Supplier<DraftRevisionId> revisionIds) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.drafts = Objects.requireNonNull(drafts, "drafts");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.processIds = Objects.requireNonNull(processIds, "processIds");
    this.revisionIds = Objects.requireNonNull(revisionIds, "revisionIds");
  }

  public Uni<ProcessSummary> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.CREATE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> Uni.createFrom()
                .item(stored.result(ProcessSummary.class)),
                context -> duplicate(command, granted, context)));
  }

  private Uni<ProcessSummary> duplicate(Command command,
      WorkspaceGrants granted, CommandContext context) {
    return ProcessLookup
        .require(definitions, command.workspace(), command.process())
        .flatMap(source -> Uni.combine().all()
            .unis(definitions.names(command.workspace()),
                drafts.find(command.workspace(), source.id(),
                    source.draftRevision().id()))
            .asTuple()
            .flatMap(
                read -> copy(command, source, read.getItem1(), read.getItem2(),
                    granted, context)));
  }

  private Uni<ProcessSummary> copy(Command command, ProcessSummary source,
      ProcessNames names, ProcessDocument document, WorkspaceGrants granted,
      CommandContext context) {
    ProcessDefinition copy = source.definition().duplicate(processIds.get(),
        names);
    Instant now = clock.instant();
    ProcessDefinition.DraftSaved saved = copy.saveDraft(0, revisionIds.get(),
        document.graph(), granted.person(), now);
    ProcessSummary created = new ProcessSummary(saved.definition(),
        saved.revision(), now);
    DraftRevisionId revision = saved.revision().id();
    return drafts.put(created.workspace(), created.id(), revision, document)
        .chain(() -> Leftovers.discardingDocumentUnlessWritten(drafts,
            created.workspace(), created.id(), revision,
            definitions.duplicate(created, context)))
        .invoke(written -> noticeReplay(command, revision, written));
  }

  /** NOTE: a cópia de outra revisão é a de quem gravou antes. */
  private static void noticeReplay(Command command, DraftRevisionId own,
      ProcessSummary written) {
    if (!written.draftRevision().id().equals(own)) {
      command.key().replayed().run();
    }
  }
}
