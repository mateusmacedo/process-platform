package dev.processplatform.outbox;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import dev.processplatform.outbox.ChangeLog.Position;
import io.smallrye.mutiny.Uni;

/**
 * A leitura do registro de mudanças do workspace pelo cursor opaco que cada
 * dono ({@code board}, {@code run} e {@code task}) entrega na rota
 * {@code /v1/workspaces/{workspaceId}/changes} (ADR 0045). Sem cursor,
 * responde a posição atual, sem mudanças; com ele, até {@value #PAGE_SIZE}
 * mudanças depois do cursor e mais velhas que a margem, em ordem, com o
 * cursor da última (o mesmo, quando não há nenhuma). O cursor mais velho que
 * a retenção e o que não se lê são recusados com o erro do núcleo de quem lê
 * ({@link Refusals}).
 *
 * <p>
 * WHY: a margem cobre a gravação concorrente e o índice eventual: o que ainda
 * não apareceu no índice tem o instante dentro dela e entra numa leitura
 * seguinte. A retenção é a da outbox, cujo TTL pode ter apagado o que veio
 * depois de um cursor mais velho.
 */
public final class ChangeFeed {

  public static final int PAGE_SIZE = 100;
  static final Duration SETTLING = Duration.ofSeconds(1);
  static final Duration RETENTION = Duration.ofDays(7);
  static final String INVALID = "Cursor do registro de mudanças inválido";
  static final String EXPIRED = "O cursor passou dos 7 dias do registro de"
      + " mudanças. Leia de novo o estado atual.";
  private static final String SEPARATOR = "#";

  /** A leitura dos itens do registro depois de uma posição. */
  @FunctionalInterface
  public interface Source {

    Uni<ChangeLogReader.Page> after(String workspaceId, Position after,
        Instant until, int limit);
  }

  /**
   * O erro do núcleo de quem lê para o cursor que não se lê (a entrada
   * inválida) e para o que passou da retenção ({@code changes_cursor_expired}),
   * a partir da mensagem.
   */
  public record Refusals(Function<String, ? extends RuntimeException> invalid,
      Function<String, ? extends RuntimeException> expired) {

    public Refusals {
      Objects.requireNonNull(invalid, "invalid");
      Objects.requireNonNull(expired, "expired");
    }
  }

  /**
   * Uma página do registro, em ordem: {@code cursor} é a posição da última
   * mudança lida (o mesmo cursor pedido quando não há nenhuma) e pede a
   * página seguinte, e {@code hasMore} diz se já há mudança depois dela.
   */
  public record Page(List<ChangeLogReader.Change> changes, String cursor,
      boolean hasMore) {

    public Page {
      changes = List.copyOf(changes);
      Objects.requireNonNull(cursor, "cursor");
    }
  }

  private final Source source;
  private final Clock clock;
  private final Refusals refusals;

  public ChangeFeed(Source source, Clock clock, Refusals refusals) {
    this.source = Objects.requireNonNull(source, "source");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.refusals = Objects.requireNonNull(refusals, "refusals");
  }

  /** NOTE: {@code cursor} vazio pede a posição atual. */
  public Uni<Page> read(String workspaceId, Optional<String> cursor) {
    Instant now = clock.instant();
    Instant until = now.minus(SETTLING);
    if (cursor.isEmpty()) {
      return Uni.createFrom().item(new Page(List.of(),
          cursorOf(new Position(until, "")), false));
    }
    String given = cursor.get();
    Optional<Position> after = positionOf(given);
    if (after.isEmpty()) {
      return Uni.createFrom().failure(refusals.invalid().apply(INVALID));
    }
    if (after.get().at().isBefore(now.minus(RETENTION))) {
      return Uni.createFrom().failure(refusals.expired().apply(EXPIRED));
    }
    return source.after(workspaceId, after.get(), until, PAGE_SIZE)
        .map(page -> new Page(page.changes(),
            page.last().map(ChangeFeed::cursorOf).orElse(given),
            page.hasMore()));
  }

  /**
   * O cursor opaco da posição: o instante e o {@code eventId}, em base64 url,
   * sem os caracteres que a query string trocaria.
   */
  public static String cursorOf(Position position) {
    String text = position.at() + SEPARATOR + position.eventId();
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  /** A posição do cursor que {@link #cursorOf} gerou; vazia para outro texto. */
  public static Optional<Position> positionOf(String cursor) {
    Optional<String> decoded = decoded(cursor);
    if (decoded.isEmpty()) {
      return Optional.empty();
    }
    int separator = decoded.get().indexOf(SEPARATOR);
    if (separator < 0) {
      return Optional.empty();
    }
    try {
      return Optional.of(new Position(
          Instant.parse(decoded.get().substring(0, separator)),
          decoded.get().substring(separator + SEPARATOR.length())));
    } catch (DateTimeParseException notAnInstant) {
      return Optional.empty();
    }
  }

  private static Optional<String> decoded(String cursor) {
    try {
      return Optional.of(new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8));
    } catch (IllegalArgumentException notBase64) {
      return Optional.empty();
    }
  }
}
