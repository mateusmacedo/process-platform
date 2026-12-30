package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.WorkspaceClosures;
import io.smallrye.mutiny.Uni;

/**
 * O que o workspace excluído deixa de fazer nos quadros: grava a marca e desliga
 * as automações agendadas. Nada é apagado do banco (ADR 0046).
 */
public final class ShutDownBoardWorkspace {

  /** O que esta entrega desligou; a repetição não conta o que já estava. */
  public record Report(int automations) {
  }

  /** As contagens da entrega em curso. */
  public static final class Progress {

    private final AtomicInteger automations = new AtomicInteger();

    public Report report() {
      return new Report(automations.get());
    }
  }

  private static final int PAGE = 50;

  private final WorkspaceClosures closures;
  private final Boards boards;
  private final Automations automations;
  private final Clock clock;

  public ShutDownBoardWorkspace(WorkspaceClosures closures, Boards boards,
      Automations automations, Clock clock) {
    this.closures = Objects.requireNonNull(closures, "closures");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.automations = Objects.requireNonNull(automations, "automations");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** WHY: a marca vem antes, e a falha no meio não reabre o workspace. */
  public Uni<Report> execute(WorkspaceClosure closure) {
    return execute(closure, new Progress());
  }

  /**
   * NOTE: {@code progress} guarda o que já foi feito também quando a entrega
   * falha no meio.
   */
  public Uni<Report> execute(WorkspaceClosure closure, Progress progress) {
    return closures.record(closure)
        .chain(() -> boardsFrom(closure.workspace(), null, List.of()))
        .flatMap(found -> RunAutomations.inOrder(found,
            board -> disabledIn(closure, board.id(), progress)))
        .map(done -> progress.report());
  }

  private Uni<List<Board>> boardsFrom(WorkspaceId workspace, String cursor,
      List<Board> read) {
    return boards.list(workspace, new Boards.Listing(cursor, PAGE))
        .flatMap(page -> {
          List<Board> all = new ArrayList<>(read);
          all.addAll(page.boards());
          if (page.nextCursor() == null) {
            return Uni.createFrom().item(all);
          }
          return boardsFrom(workspace, page.nextCursor(), all);
        });
  }

  private Uni<List<Automation>> disabledIn(WorkspaceClosure closure,
      BoardId board, Progress progress) {
    return automations.of(closure.workspace(), board)
        .flatMap(all -> RunAutomations.inOrder(
            all.stream().filter(ShutDownBoardWorkspace::isLiveSchedule)
                .toList(),
            automation -> disabled(closure, automation)
                .invoke(() -> progress.automations.incrementAndGet())));
  }

  private static boolean isLiveSchedule(Automation automation) {
    return automation.definition().enabled() && automation.definition()
        .trigger() instanceof AutomationTrigger.Schedule;
  }

  private Uni<Automation> disabled(WorkspaceClosure closure,
      Automation automation) {
    Automation.Definition current = automation.definition();
    Automation.Definition off = new Automation.Definition(current.name(),
        false, current.trigger(), current.condition(), current.actions());
    Change<Automation> change = automation.redefine(off, new Authorship(
        closure.workspace(), Actor.system(), clock.instant()));
    String key = closure.eventId() + ":" + automation.id().value();
    return automations.saveForShutdown(closure.workspace(), change,
        new CommandContext(Actor.system(), new IdempotencyKey(key), key,
            closure.eventId()));
  }
}
