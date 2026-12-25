package dev.processplatform.process.graph.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/**
 * O prazo em que a mensagem que chega antes da espera fica guardada, escrito na
 * declaração dela como um intervalo ISO 8601 ({@code PT24H}, {@code P2D}).
 *
 * <p>
 * NOTE: não lê relógio: o instante da chegada vem de quem guarda a mensagem.
 */
public final class MessageRetention {

  /** O menor prazo, a menor unidade dos outros prazos do processo. */
  public static final Duration MIN = Duration.ofMinutes(1);

  /**
   * O maior prazo.
   *
   * <p>
   * WHY: a entrega guarda por 30 dias a espera escolhida para cada mensagem;
   * uma mensagem guardada por mais tempo poderia ser entregue duas vezes.
   */
  public static final Duration MAX = Duration.ofDays(30);

  private MessageRetention() {
  }

  /** O prazo escrito, vazio quando falta ou não serve. */
  public static Optional<Duration> of(String written) {
    String text = RunStep.filled(written);
    if (text == null) {
      return Optional.empty();
    }
    try {
      Duration retention = Duration.parse(text);
      boolean fits = retention.compareTo(MIN) >= 0
          && retention.compareTo(MAX) <= 0;
      return fits ? Optional.of(retention) : Optional.empty();
    } catch (DateTimeParseException e) {
      return Optional.empty();
    }
  }

  /**
   * O instante em que a mensagem que chegou em {@code arrivedAt} vence, vazio
   * quando a declaração não pede que ela seja guardada.
   */
  public static Optional<Instant> expiresAt(Instant arrivedAt,
      String written) {
    return of(written).map(arrivedAt::plus);
  }
}
