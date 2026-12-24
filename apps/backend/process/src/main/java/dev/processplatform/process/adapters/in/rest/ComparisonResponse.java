package dev.processplatform.process.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.application.service.CompareRevisions;
import dev.processplatform.process.core.domain.model.DeclarationChange;
import dev.processplatform.process.core.domain.model.EdgeChange;
import dev.processplatform.process.core.domain.model.LaneChange;
import dev.processplatform.process.core.domain.model.NodeChange;
import dev.processplatform.process.core.domain.model.RevisionChange;

/**
 * O que mudou entre dois lados da comparação, por nó, ligação, raia e definição
 * do processo: acrescentados, removidos e alterados (com os campos que mudaram,
 * nos nós).
 */
public record ComparisonResponse(String from, String to, Group<NodeEntry> nodes,
    Group<EdgeEntry> edges, Group<LaneEntry> lanes,
    Group<DeclarationEntry> declarations) {

  public record Group<T>(List<T> added, List<T> removed, List<T> changed) {
  }

  public record NodeEntry(String nodeId, String name, String kindLabel,
      List<String> fields) {
  }

  public record EdgeEntry(String edgeId, String description) {
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record LaneEntry(String laneId, String name, String previousName) {
  }

  public record DeclarationEntry(String declarationId, String name,
      String kindLabel) {
  }

  static ComparisonResponse of(CompareRevisions.Result result) {
    return new ComparisonResponse(result.from(), result.to(),
        group(result.diff().nodes(), NodeChange::change,
            change -> new NodeEntry(change.nodeId(), change.name(),
                change.kindLabel(), change.fields())),
        group(result.diff().edges(), EdgeChange::change,
            change -> new EdgeEntry(change.edgeId(), change.description())),
        group(result.diff().lanes(), LaneChange::change,
            change -> new LaneEntry(change.laneId(), change.name(),
                change.previousName())),
        group(result.diff().declarations(), DeclarationChange::change,
            change -> new DeclarationEntry(change.declarationId(),
                change.name(), change.kindLabel())));
  }

  private static <C, T> Group<T> group(List<C> changes,
      Function<C, RevisionChange> kind, Function<C, T> entry) {
    List<T> added = new ArrayList<>();
    List<T> removed = new ArrayList<>();
    List<T> changed = new ArrayList<>();
    for (C change : changes) {
      switch (kind.apply(change)) {
        case ADDED -> added.add(entry.apply(change));
        case REMOVED -> removed.add(entry.apply(change));
        case CHANGED -> changed.add(entry.apply(change));
      }
    }
    return new Group<>(added, removed, changed);
  }
}
