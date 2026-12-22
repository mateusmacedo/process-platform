package dev.processplatform.run.core.application.service;

import java.util.Objects;

import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Lista a linha do tempo da execução, do registro mais recente ao mais
 * antigo, em páginas, com a permissão {@code executions:read}; a execução de
 * outro workspace, a que não existe e a de início pendente respondem
 * {@code not_found}.
 */
public final class ListRunTimeline {

  public static final int PAGE_SIZE = 20;

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  public record Command(RunTarget target, String cursor) {

    public Command {
      Objects.requireNonNull(target, "target");
    }
  }

  private final Grants grants;
  private final Runs runs;
  private final RunTimeline timeline;

  public ListRunTimeline(Grants grants, Runs runs, RunTimeline timeline) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.timeline = Objects.requireNonNull(timeline, "timeline");
  }

  public Uni<RunTimeline.Results> execute(Command command) {
    Objects.requireNonNull(command, "command");
    RunTarget target = command.target();
    RunTimeline.Listing listing = new RunTimeline.Listing(target.run(),
        command.cursor(), PAGE_SIZE);
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(RunPermission.READ))
        .flatMap(granted -> RunLookup.require(runs, target.workspace(),
            target.run()))
        .flatMap(run -> timeline.list(target.workspace(), listing));
  }
}
