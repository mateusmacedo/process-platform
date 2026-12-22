package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Cancela as execuções abertas de um workspace excluído
 * ({@code workspace.deleted.v1}, ADR 0046): cada uma fica em cancelamento, em
 * nome do sistema (a pessoa que excluiu fica no evento), e o pedido segue ao
 * motor pelo mesmo caminho do cancelamento
 * da API (o fato {@code run.cancel-requested.v1} chega ao worker e ao
 * {@link ForwardIntervention}, que propaga às filhas, ADR 0043). Emite quantas
 * execuções passaram a aguardar o cancelamento.
 *
 * <p>
 * NOTE: não consulta o {@code Grants}: quando o evento chega, o {@code access}
 * já responde 404 para o workspace, e o autor é o sistema. A chave de cada
 * gravação é {@code eventId/runId}, para a repetição do evento ser inofensiva
 * execução a execução, e a causa dos fatos é o {@code eventId}. A lista das
 * execuções é eventual (porta {@link Runs}): a que acabou de ser gravada pode
 * ficar de fora. As execuções são listadas por páginas, e só depois canceladas,
 * com no máximo {@link #CONCURRENCY} gravações ao mesmo tempo, porque o
 * cancelamento tira a execução do índice da lista e deslocaria o cursor.
 */
public final class CancelWorkspaceRuns {

  public static final int PAGE_SIZE = 50;
  public static final int CONCURRENCY = 4;

  static final String REASON = "O workspace foi excluído";

  static final String IN_MIGRATION = "Há execução em migração: o cancelamento volta a ser entregue depois.";
  private static final List<Lifecycle> OPEN = List.of(Lifecycle.ACTIVE,
      Lifecycle.PAUSED);

  public record Command(WorkspaceId workspace, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final Clock clock;

  public CancelWorkspaceRuns(Runs runs, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Integer> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return openRuns(command.workspace())
        .flatMap(ids -> Multi.createFrom().iterable(ids).onItem()
            .transformToUni(id -> cancel(command, id)).merge(CONCURRENCY)
            .collect().asList())
        .flatMap(outcomes -> outcomes.contains(Outcome.IN_MIGRATION)
            ? Uni.createFrom().failure(RunError.migrationInProgress(
                IN_MIGRATION))
            : Uni.createFrom().item((int) outcomes.stream()
                .filter(outcome -> outcome == Outcome.CANCELLED).count()));
  }

  private Uni<List<RunId>> openRuns(WorkspaceId workspace) {
    Uni<List<RunId>> collected = Uni.createFrom().item(new ArrayList<>());
    for (Lifecycle lifecycle : OPEN) {
      collected = collected.flatMap(ids -> page(workspace, lifecycle, null,
          ids));
    }
    return collected;
  }

  private Uni<List<RunId>> page(WorkspaceId workspace, Lifecycle lifecycle,
      String cursor, List<RunId> ids) {
    Runs.Listing listing = new Runs.Listing(Optional.of(lifecycle),
        Optional.empty(), cursor, PAGE_SIZE);
    return runs.list(workspace, listing).flatMap(results -> {
      results.runs().forEach(run -> ids.add(run.id()));
      if (results.nextCursor() == null) {
        return Uni.createFrom().item(ids);
      }
      return page(workspace, lifecycle, results.nextCursor(), ids);
    });
  }

  private Uni<Outcome> cancel(Command command, RunId id) {
    WorkspaceId workspace = command.workspace();
    CommandContext context = perRun(command.context(), id);
    return RunWrites.retrying(() -> RunLookup.require(runs, workspace, id)
        .flatMap(run -> {
          Change<ProcessRun> change = run.requestCancellation(
              Optional.of(REASON), authorship(command));
          return RunWrites.save(runs, workspace, change, context)
              .replaceWith(change.isEmpty()
                  ? Outcome.IGNORED
                  : Outcome.CANCELLED);
        }))
        .onFailure(CancelWorkspaceRuns::isClosed)
        .recoverWithItem(Outcome.IGNORED)
        .onFailure(CancelWorkspaceRuns::isInMigration)
        .recoverWithItem(Outcome.IN_MIGRATION);
  }

  /**
   * O que aconteceu a uma execução: cancelada, já encerrada, ou em migração
   * (o pedido de cancelamento é recusado e o evento volta a ser entregue).
   */
  private enum Outcome {
    CANCELLED,
    IGNORED,
    IN_MIGRATION
  }

  private static boolean isInMigration(Throwable failure) {
    return failure instanceof RunError error
        && error.code() == RunError.Code.MIGRATION_IN_PROGRESS;
  }

  private static boolean isClosed(Throwable failure) {
    return failure instanceof RunError error
        && error.code() == RunError.Code.RUN_CLOSED;
  }

  private Authorship authorship(Command command) {
    return new Authorship(command.workspace(), Actor.system(),
        command.context().key(), clock.instant());
  }

  private static CommandContext perRun(CommandContext event, RunId id) {
    IdempotencyKey key = new IdempotencyKey(
        event.key().value() + "/" + id.value());
    return new CommandContext(Actor.system(), key, event.requestHash(),
        event.correlationId());
  }
}
