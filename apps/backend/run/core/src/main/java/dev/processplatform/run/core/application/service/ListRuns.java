package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Lista as execuções do workspace, num ciclo de vida ou em todos, ou as de um
 * cartão, em páginas, com a permissão {@code executions:read}.
 */
public final class ListRuns {

  public static final int PAGE_SIZE = 20;

  /**
   * NOTE: {@code cursor} é {@code null} na primeira página; a lista do cartão
   * não leva o ciclo de vida.
   */
  public record Command(WorkspaceId workspace, Optional<Lifecycle> state,
      Optional<CardId> card, String cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(state, "state");
      Objects.requireNonNull(card, "card");
    }
  }

  /** Uma página; {@code nextCursor} é nulo na última. */
  public record Page(List<ProcessRun> runs, String nextCursor) {

    public Page {
      runs = List.copyOf(runs);
    }
  }

  private final Grants grants;
  private final Runs runs;

  public ListRuns(Grants grants, Runs runs) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.runs = Objects.requireNonNull(runs, "runs");
  }

  public Uni<Page> execute(Command command) {
    Objects.requireNonNull(command, "command");
    Runs.Listing listing = new Runs.Listing(command.state(), command.card(),
        command.cursor(), PAGE_SIZE);
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(RunPermission.READ))
        .flatMap(granted -> runs.list(command.workspace(), listing))
        .map(found -> new Page(found.runs(), found.nextCursor()));
  }
}
