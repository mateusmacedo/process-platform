package dev.processplatform.outbox;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import org.jboss.logging.Logger;
import org.jboss.logging.MDC;

/**
 * O registro da gravação que outro pedido disputou e que por isso se repetiu:
 * uma linha no fim, {@code WARN} quando quem gravava desistiu e {@code INFO}
 * quando não, e a medida {@link MetricLines#WRITE_DISPUTES}.
 *
 * <p>
 * WHY: a gravação termina na continuação do cliente assíncrono, em outra
 * thread, onde as chaves do pedido não chegam; a linha sai com as da própria
 * gravação. As que estiverem na thread voltam depois dela, porque o
 * {@link LogContext} tira todas.
 */
public final class WriteDisputeLines {

  private static final Logger LOG = Logger.getLogger(WriteDisputeLines.class);

  private final MetricLines metrics;

  public WriteDisputeLines(MetricLines metrics) {
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  /** O registro com as medidas da aplicação em curso. */
  public static WriteDisputeLines ofThisApplication() {
    return new WriteDisputeLines(MetricLines.ofThisApplication());
  }

  /**
   * Registra como terminou a gravação, com as tentativas feitas, a primeira
   * incluída; a que valeu na primeira não foi disputada e não registra nada.
   * Os {@code ids} com nome de chave do {@link LogContext} vão para o MDC da
   * linha, e os outros, para o texto dela, em {@code nome=valor}.
   */
  public void ended(Map<String, String> ids, int attempts, boolean gaveUp) {
    if (attempts < 2) {
      return;
    }
    Map<String, Object> inPlace = new HashMap<>(MDC.getMap());
    LogContext.during(ids, () -> logged(ids, attempts, gaveUp));
    inPlace.forEach(MDC::put);
    metrics.count(MetricLines.WRITE_DISPUTES, 1, Map.of("attempts",
        String.valueOf(attempts), "gaveUp", String.valueOf(gaveUp)));
  }

  private static void logged(Map<String, String> ids, int attempts,
      boolean gaveUp) {
    Logger.Level level = gaveUp ? Logger.Level.WARN : Logger.Level.INFO;
    LOG.logf(level, "Write disputed by another request attempts=%d gaveUp=%s%s",
        attempts, gaveUp, textOf(ids));
  }

  private static String textOf(Map<String, String> ids) {
    StringBuilder text = new StringBuilder();
    for (Map.Entry<String, String> id : new TreeMap<>(ids).entrySet()) {
      if (!LogContext.KEYS.contains(id.getKey())) {
        text.append(' ').append(id.getKey()).append('=').append(id.getValue());
      }
    }
    return text.toString();
  }
}
