package dev.playground.board.core.application.service;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.ChangeCursor;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.ResourceChange;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Changes;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Lê o registro de mudanças do workspace com a permissão
 * {@code boards:read} (ADR 0045). Sem cursor, responde a posição atual, sem
 * mudanças; com ele, até {@value #PAGE_SIZE} mudanças depois do cursor e mais
 * velhas que a margem, em ordem, com o cursor da última (o mesmo, quando não
 * há nenhuma). O cursor mais velho que a retenção é
 * {@code changes_cursor_expired}, e o que não se lê, entrada inválida.
 *
 * <p>
 * WHY: a margem cobre a gravação concorrente e o índice eventual: o que ainda
 * não apareceu no índice tem o instante dentro dela e entra numa leitura
 * seguinte. A retenção é a da outbox, cujo TTL pode ter apagado o que veio
 * depois de um cursor mais velho.
 */
public final class ListChanges {

  static final int PAGE_SIZE = 100;
  static final Duration SETTLING = Duration.ofSeconds(1);
  static final Duration RETENTION = Duration.ofDays(7);
  private static final String EXPIRED = "O cursor passou dos 7 dias do"
      + " registro de mudanças. Leia de novo o estado atual.";

  /** NOTE: {@code after} vazio pede a posição atual. */
  public record Command(WorkspaceId workspace, Optional<String> after) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(after, "after");
    }
  }

  public record Result(List<ResourceChange> changes, String cursor,
      boolean hasMore) {

    public Result {
      changes = List.copyOf(changes);
      Objects.requireNonNull(cursor, "cursor");
    }
  }

  private final Grants grants;
  private final Changes changes;
  private final Clock clock;

  public ListChanges(Grants grants, Changes changes, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.changes = Objects.requireNonNull(changes, "changes");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Result> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> read(command));
  }

  private Uni<Result> read(Command command) {
    Instant now = clock.instant();
    Instant until = now.minus(SETTLING);
    if (command.after().isEmpty()) {
      return Uni.createFrom().item(new Result(List.of(),
          ChangeCursor.startingAt(until).encode(), false));
    }
    String given = command.after().get();
    ChangeCursor after = ChangeCursor.parse(given);
    if (after.at().isBefore(now.minus(RETENTION))) {
      throw BoardError.changesCursorExpired(EXPIRED);
    }
    return changes.after(command.workspace(), after, until, PAGE_SIZE)
        .map(page -> new Result(page.changes(),
            page.last().map(ChangeCursor::encode).orElse(given),
            page.hasMore()));
  }
}
