package dev.processplatform.integration.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.function.DoubleSupplier;

/**
 * A política de retentativa das entregas (ADR 0048): oito tentativas no total,
 * com intervalos crescentes de um minuto a um dia e jitter de 20% para cima e
 * para baixo. O arrendamento é o prazo em que uma tentativa em andamento segura
 * a entrega antes de a varredura poder retomá-la.
 *
 * <p>
 * WHY: o jitter espalha as retentativas de um destino que caiu e voltou, em vez
 * de receber todas no mesmo instante. O limite faz a entrega terminar como
 * falhou, e não ficar na varredura para sempre. O arrendamento fica acima do
 * tempo máximo de uma tentativa, e a varredura só retoma o que passou dele.
 */
public final class RetryPolicy {

  public static final int MAX_ATTEMPTS = 8;
  public static final Duration LEASE = Duration.ofMinutes(5);

  private static final List<Duration> DELAYS = List.of(
      Duration.ofMinutes(1),
      Duration.ofMinutes(5),
      Duration.ofMinutes(30),
      Duration.ofHours(2),
      Duration.ofHours(6),
      Duration.ofHours(12),
      Duration.ofHours(24));
  private static final double JITTER = 0.2;

  private RetryPolicy() {
  }

  /**
   * O próximo instante da tentativa, ou vazio quando o limite se esgotou.
   * {@code attempts} é a contagem já feita, com a tentativa que acabou de falhar.
   */
  public static Optional<Instant> nextAttemptAt(int attempts, Instant now,
      DoubleSupplier random) {
    if (attempts < 1) {
      throw new IllegalArgumentException("a conta de tentativas começa em 1");
    }
    if (attempts >= MAX_ATTEMPTS) {
      return Optional.empty();
    }
    Duration base = DELAYS.get(attempts - 1);
    double factor = 1 + JITTER * (2 * random.getAsDouble() - 1);
    long millis = Math.round(base.toMillis() * factor);
    return Optional.of(now.plusMillis(millis).truncatedTo(ChronoUnit.MILLIS));
  }
}
