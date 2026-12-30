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
 * O processo novo, já com a primeira revisão do rascunho (o documento do
 * pedido): cada processo tem um rascunho desde a criação.
 */
public final class CreateProcess {

  public record Command(WorkspaceId workspace, String name,
      String description, ProcessDocument document,
      CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(document, "document");
    }
  }

  private final Grants grants;
  private final CommandReceipts receipts;
  private final Definitions definitions;
  private final DraftDocuments drafts;
  private final Clock clock;
  private final Supplier<ProcessId> processIds;
  private final Supplier<DraftRevisionId> revisionIds;

  public CreateProcess(Grants grants, Definitions definitions,
      DraftDocuments drafts, Clock clock, Supplier<ProcessId> processIds,
      Supplier<DraftRevisionId> revisionIds,
      CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.drafts = Objects.requireNonNull(drafts, "drafts");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.processIds = Objects.requireNonNull(processIds, "processIds");
    this.revisionIds = Objects.requireNonNull(revisionIds, "revisionIds");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<ProcessSummary> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.CREATE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> Uni.createFrom()
                .item(stored.result(ProcessSummary.class)),
                context -> definitions.names(command.workspace()).flatMap(
                    names -> create(command, granted, names, context))));
  }

  private Uni<ProcessSummary> create(Command command, WorkspaceGrants granted,
      ProcessNames names, CommandContext context) {
    ProcessDefinition definition = ProcessDefinition.create(processIds.get(),
        command.workspace(), command.name(), command.description(), names);
    Instant now = clock.instant();
    ProcessDefinition.DraftSaved saved = definition.saveDraft(0,
        revisionIds.get(), command.document().graph(), granted.person(), now);
    ProcessSummary created = new ProcessSummary(saved.definition(),
        saved.revision(), now);
    DraftRevisionId revision = saved.revision().id();
    return drafts
        .put(command.workspace(), created.id(), revision, command.document())
        .chain(() -> Leftovers.discardingDocumentUnlessWritten(drafts,
            command.workspace(), created.id(), revision,
            definitions.create(created, context)));
  }
}
