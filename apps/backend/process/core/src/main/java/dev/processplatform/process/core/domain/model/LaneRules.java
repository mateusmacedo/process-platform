package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Names;

/**
 * Raias sem nome ou com nome repetido deixam o papel responsável ambíguo
 * ({@code document.ts}).
 */
final class LaneRules {

  private LaneRules() {
  }

  static List<ValidationIssue> of(List<Lane> lanes) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    int position = 0;
    for (Lane lane : lanes) {
      position++;
      String key = Names.key(lane.name());
      if (key.isEmpty()) {
        issues.add(ValidationIssue.ofLane("unnamed-lane", lane.id(),
            "A raia " + position + " está sem nome."));
      } else if (seen.contains(key)) {
        issues.add(ValidationIssue.ofLane("duplicate-lane", lane.id(),
            "Há mais de uma raia chamada \"" + Names.trim(lane.name())
                + "\"."));
      }
      seen.add(key);
    }
    return issues;
  }
}
