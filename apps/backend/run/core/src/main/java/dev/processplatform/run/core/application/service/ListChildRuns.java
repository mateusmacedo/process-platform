package dev.processplatform.run.core.application.service;

import java.util.Objects;

import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Lista as execuções filhas de uma execução (ADR 0043), em páginas, com a
 * permissão {@code executions:read}; a execução que não existe, a de outro
 * workspace e a de início ainda pendente respondem {@code not_found}.
 */
public final class ListChildRuns {

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  public record Command(RunTarget target, String cursor) {

    public Command {
      Objects.requireNonNull(target, "target");
    }
  }

  private final Grants grants;
  private final Runs runs;

  public ListChildRuns(Grants grants, Runs runs) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.runs = Objects.requireNonNull(runs, "runs");
  }

  public Uni<ListRuns.Page> execute(Command command) {
    Objects.requireNonNull(command, "command");
    RunTarget target = command.target();
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(RunPermission.READ))
        .flatMap(granted -> RunLookup.require(runs, target.workspace(),
            target.run()))
        .flatMap(mother -> runs.children(target.workspace(), mother.id(),
            command.cursor(), ListRuns.PAGE_SIZE))
        .map(found -> new ListRuns.Page(found.runs(), found.nextCursor()));
  }
}
