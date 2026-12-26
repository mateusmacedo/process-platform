package dev.processplatform.run.persistence;

import java.util.List;
import java.util.Map;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.RunFact;

/**
 * Quantas instâncias cada repetição de uma etapa manda abrir, com o modo, como
 * a medida {@code RepetitionInstances} (EMF).
 */
final class RepetitionMeasures {

  private RepetitionMeasures() {
  }

  static void count(MetricLines metrics, List<RunFact> facts) {
    for (RunFact fact : facts) {
      if (fact instanceof RunFact.RepetitionStarted started) {
        metrics.count(MetricLines.REPETITION_INSTANCES,
            started.instancesToGenerate(), Map.of("mode", started.mode()));
      }
    }
  }
}
