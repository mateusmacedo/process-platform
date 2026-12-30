package dev.processplatform.process.core.application.service;

import java.util.Objects;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.RevisionDiff;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Versions;
import dev.processplatform.process.graph.domain.model.Graph;
import io.smallrye.mutiny.Uni;

/**
 * O que mudou entre dois lados, cada um o rascunho corrente ({@code draft}),
 * uma revisão dele ({@code r} e o número) ou o número de uma versão publicada;
 * {@code from} é o mais antigo.
 */
public final class CompareRevisions {

  public static final String DRAFT = "draft";

  private static final String REVISION_SIDE = "r";
  private static final String INVALID_SIDE = "Compare o rascunho (draft), uma "
      + "revisão dele (r e o número) ou o número de uma versão.";
  private static final String MISSING_VERSION = "Versão não encontrada.";

  public record Command(WorkspaceId workspace, ProcessId process,
      String from, String to) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
    }
  }

  public record Result(String from, String to, RevisionDiff diff) {

    public Result {
      Objects.requireNonNull(from, "from");
      Objects.requireNonNull(to, "to");
      Objects.requireNonNull(diff, "diff");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final DraftDocuments drafts;
  private final Versions versions;

  public CompareRevisions(Grants grants, Definitions definitions,
      DraftDocuments drafts, Versions versions) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.drafts = Objects.requireNonNull(drafts, "drafts");
    this.versions = Objects.requireNonNull(versions, "versions");
  }

  public Uni<Result> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .flatMap(summary -> Uni.combine().all()
            .unis(graphOf(command, summary, command.from()),
                graphOf(command, summary, command.to()))
            .with((before, after) -> new Result(command.from(),
                command.to(), RevisionDiff.between(before, after))));
  }

  private Uni<Graph> graphOf(Command command, ProcessSummary summary,
      String side) {
    if (DRAFT.equals(side)) {
      return drafts
          .find(command.workspace(), command.process(),
              summary.draftRevision().id())
          .map(ProcessDocument::graph);
    }
    if (side != null && side.startsWith(REVISION_SIDE)) {
      return revisionGraph(command,
          numberOf(side.substring(REVISION_SIDE.length())));
    }
    return versions
        .find(command.workspace(), command.process(), numberOf(side))
        .onItem().ifNull()
        .failWith(() -> ProcessError.notFound(MISSING_VERSION))
        .map(stored -> stored.version().graph());
  }

  private Uni<Graph> revisionGraph(Command command, int number) {
    return RevisionLookup
        .require(definitions, command.workspace(), command.process(), number)
        .flatMap(revision -> drafts.find(command.workspace(),
            command.process(), revision.id()))
        .map(ProcessDocument::graph);
  }

  private static int numberOf(String side) {
    try {
      int number = Integer.parseInt(side == null ? "" : side);
      if (number < 1) {
        throw ProcessError.invalidInput(INVALID_SIDE);
      }
      return number;
    } catch (NumberFormatException notANumber) {
      throw ProcessError.invalidInput(INVALID_SIDE);
    }
  }
}
