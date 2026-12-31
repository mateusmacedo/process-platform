package dev.processplatform.assistance.adapters.in.rest;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.jboss.logging.Logger;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.PathExplanation;
import dev.processplatform.assistance.core.domain.model.PathExplanation.LimitationCode;
import dev.processplatform.outbox.MetricLines;

/**
 * O que um pedido de "Explicar caminho" deixa registrado: uma linha e as
 * medidas, só com códigos e contagens, sem conteúdo do cartão.
 */
final class PathExplanationLog {

  private static final Logger LOG = Logger.getLogger(PathExplanationLog.class);
  private static final String EXPLANATIONS = "PathExplanations";
  private static final String LIMITATIONS = "PathExplanationLimitations";
  private static final String LINE = "path_explained intent=explainPath"
      + " outcome=%s statements=%d limitations=%s unsupported=%s"
      + " unreadable=%s unavailable=%s duration_ms=%d";

  // WHY: são as lacunas de leitura, que tornam o desfecho parcial; as demais
  // limitações dizem o que o produto não registra.
  private static final Set<LimitationCode> READING_GAPS = EnumSet.of(
      LimitationCode.DATA_MISSING, LimitationCode.DEFINITION_UNAVAILABLE,
      LimitationCode.REFERENCES_UNKNOWN, LimitationCode.TASKS_TRUNCATED,
      LimitationCode.TIMELINE_TRUNCATED, LimitationCode.SOURCE_UNAVAILABLE);

  private final MetricLines metrics = MetricLines.ofThisApplication();
  private final long startedNanos = System.nanoTime();

  void explained(PathExplanation explanation) {
    Map<String, Long> byCode = countedByCode(explanation);
    List<String> unreadable = explanation.unreadable().stream()
        .map(missing -> missing.source().value()).toList();
    List<String> unavailable = explanation.limitations().stream()
        .flatMap(limitation -> limitation.source().stream())
        .map(PathExplanation.Source::value).toList();
    boolean gap = explanation.limitations().stream()
        .anyMatch(limitation -> READING_GAPS.contains(limitation.code()));
    String outcome = gap || !unreadable.isEmpty() ? "partial" : "complete";
    write(outcome, explanation.statements().size(), byCode, unreadable,
        unavailable);
    byCode.forEach((code, total) -> metrics.count(LIMITATIONS, total,
        Map.of("code", code)));
  }

  void failed(Throwable failure) {
    String outcome = failure instanceof AssistanceError
        ? "refused"
        : "unavailable";
    write(outcome, 0, Map.of(), List.of(), List.of());
  }

  private void write(String outcome, int statements,
      Map<String, Long> unsupported, List<String> unreadable,
      List<String> unavailable) {
    long millis = Duration.ofNanos(System.nanoTime() - startedNanos)
        .toMillis();
    LOG.infof(LINE, outcome, statements, unsupported.keySet(), unsupported,
        unreadable, unavailable, millis);
    metrics.count(EXPLANATIONS, 1, Map.of("outcome", outcome));
  }

  private static Map<String, Long> countedByCode(PathExplanation explanation) {
    return explanation.limitations().stream()
        .collect(Collectors.groupingBy(
            limitation -> limitation.code().value(), TreeMap::new,
            Collectors.counting()));
  }
}
