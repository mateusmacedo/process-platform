package dev.processplatform.process.adapters.in.rest;

import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Severity;
import dev.processplatform.process.core.domain.model.ValidationIssue;

/**
 * A linha e a medida da publicação que o grafo recusou: o código de cada
 * problema e quantas vezes ele aparece, sem a mensagem, que traz o texto da
 * expressão e o valor citado.
 */
final class PublicationRefusals {

  private static final String METRIC = "PublicationRefusals";
  private static final Logger LOG = Logger
      .getLogger(PublicationRefusals.class);
  private static final MetricLines METRICS = MetricLines.ofThisApplication();

  private PublicationRefusals() {
  }

  static void record(Map<String, String> route, ProcessError refused) {
    Map<String, Long> byCode = refused.issues().stream()
        .filter(issue -> issue.severity() == Severity.ERROR)
        .collect(Collectors.groupingBy(ValidationIssue::code, TreeMap::new,
            Collectors.counting()));
    byCode.forEach((code, count) -> {
      LogContext.during(route,
          () -> LOG.infof("Publication refused code=%s count=%d", code, count));
      METRICS.count(METRIC, count, Map.of("code", code));
    });
  }
}
