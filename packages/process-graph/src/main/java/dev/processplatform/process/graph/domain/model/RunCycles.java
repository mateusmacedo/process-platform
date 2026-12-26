package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * As Convergências de um nível por onde entra a volta de um ciclo que não
 * passa por nenhum Laço (ADR 0041): são elas que contam as voltas dele.
 *
 * <p>
 * NOTE: a busca em profundidade ignora os Laços, parte dos Inícios e depois de
 * cada etapa, e marca a Convergência que recebe uma ligação vinda do caminho
 * que ela mesma abriu. Cada ciclo sem Laço tem ao menos uma ligação assim.
 */
final class RunCycles {

  private enum Visit {
    OPEN,
    CLOSED
  }

  private final Map<String, RunStep> steps = new HashMap<>();
  private final Map<String, List<String>> next;
  private final Map<String, Visit> visits = new HashMap<>();
  private final Set<String> closing = new HashSet<>();

  private RunCycles(List<RunStep> level, Map<String, List<String>> next) {
    for (RunStep step : level) {
      if (!step.isLoop()) {
        steps.put(step.id(), step);
      }
    }
    this.next = next;
  }

  /** As etapas do nível, com as Convergências que fecham um ciclo marcadas. */
  static List<RunStep> marked(List<String> startIds, List<RunStep> level,
      Map<String, List<String>> next) {
    RunCycles cycles = new RunCycles(level, next);
    for (String startId : startIds) {
      cycles.visit(startId);
    }
    for (RunStep step : level) {
      cycles.visit(step.id());
    }
    List<RunStep> marked = new ArrayList<>();
    for (RunStep step : level) {
      marked.add(cycles.closing.contains(step.id())
          ? step.closingCycle()
          : step);
    }
    return marked;
  }

  private void visit(String id) {
    if (!steps.containsKey(id) || visits.containsKey(id)) {
      return;
    }
    visits.put(id, Visit.OPEN);
    for (String target : next.get(id)) {
      boolean turnsBack = visits.get(target) == Visit.OPEN;
      if (turnsBack && steps.get(target).kind() == NodeKind.MERGE) {
        closing.add(target);
      }
      visit(target);
    }
    visits.put(id, Visit.CLOSED);
  }
}
