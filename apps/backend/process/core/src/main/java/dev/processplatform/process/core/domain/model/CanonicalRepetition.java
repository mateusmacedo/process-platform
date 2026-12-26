package dev.processplatform.process.core.domain.model;

import java.util.Map;
import java.util.TreeMap;

import dev.processplatform.process.graph.domain.model.Repetition;

/** A forma canônica da repetição de uma etapa, só com o que foi escrito. */
final class CanonicalRepetition {

  private CanonicalRepetition() {
  }

  static String of(Repetition repetition) {
    Map<String, String> members = new TreeMap<>();
    CanonicalGraph.putText(members, "completionCondition",
        repetition.completionCondition());
    if (repetition.maxConcurrency() != null) {
      members.put("maxConcurrency",
          CanonicalGraph.number(repetition.maxConcurrency()));
    }
    CanonicalGraph.putText(members, "mode", repetition.mode());
    members.put("source", source(repetition.source()));
    return CanonicalGraph.object(members);
  }

  private static String source(Repetition.Source source) {
    Map<String, String> members = new TreeMap<>();
    CanonicalGraph.putText(members, "expression", source.expression());
    CanonicalGraph.putText(members, "kind", source.kind());
    return CanonicalGraph.object(members);
  }
}
