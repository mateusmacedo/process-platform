package dev.processplatform.process.core.application.service;

import java.util.Objects;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.StoredDraft;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Uma revisão do rascunho com o documento que ela guarda. */
public final class ReadRevision {

  public record Command(WorkspaceId workspace, ProcessId process,
      long number) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final DraftDocuments drafts;

  public ReadRevision(Grants grants, Definitions definitions,
      DraftDocuments drafts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.drafts = Objects.requireNonNull(drafts, "drafts");
  }

  public Uni<StoredDraft> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .flatMap(summary -> RevisionLookup.require(definitions,
            command.workspace(), command.process(), command.number()))
        .flatMap(revision -> drafts
            .find(command.workspace(), command.process(), revision.id())
            .map(document -> new StoredDraft(revision, document)));
  }
}
