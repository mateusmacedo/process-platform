package dev.processplatform.process.graph.domain.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Os Laços que ficam dentro do ciclo de cada Laço de um nível (ADR 0041):
 * quando a ficha passa por um Laço, o contador deles volta a zero, para o
 * laço interno recomeçar a cada volta do externo.
 *
 * <p>
 * NOTE: o ciclo de um Laço é o laço natural dele no grafo das etapas. A volta
 * é a ligação que chega ao Laço vindo de uma etapa que o Início só alcança
 * passando por ele, e o ciclo são as etapas que chegam a uma volta sem passar
 * pelo Laço. Dois Laços em sequência no mesmo ciclo não se contêm: só o que o
 * Início alcança primeiro tem voltas, e ele contém o outro.
 */
final class RunLoops {

  private RunLoops() {
  }

  static List<RunStep> withInnerLoops(String startId, List<RunStep> steps) {
    Map<String, List<String>> next = nextOf(steps);
    Map<String, List<String>> previous = previousOf(next);
    Set<String> reached = walk(List.of(startId), next, null);
    List<RunStep> resolved = new ArrayList<>();
    for (RunStep step : steps) {
      if (step.isLoop() && reached.contains(step.id())) {
        Set<String> cycle = cycleOf(step.id(), startId, next, previous,
            reached);
        resolved.add(step.withInnerLoops(loopsIn(steps, cycle, step.id())));
      } else {
        resolved.add(step);
      }
    }
    return resolved;
  }

  /** As etapas que chegam a uma volta do Laço sem passar por ele. */
  private static Set<String> cycleOf(String loopId, String startId,
      Map<String, List<String>> next, Map<String, List<String>> previous,
      Set<String> reached) {
    Set<String> aroundLoop = walk(List.of(startId), next, loopId);
    List<String> backs = new ArrayList<>();
    for (String source : previous.get(loopId)) {
      boolean onlyThroughLoop = reached.contains(source)
          && !aroundLoop.contains(source);
      if (onlyThroughLoop && !source.equals(loopId)) {
        backs.add(source);
      }
    }
    return walk(backs, previous, loopId);
  }

  private static List<String> loopsIn(List<RunStep> steps, Set<String> cycle,
      String loopId) {
    List<String> loops = new ArrayList<>();
    for (RunStep step : steps) {
      if (step.isLoop() && cycle.contains(step.id())
          && !step.id().equals(loopId)) {
        loops.add(step.id());
      }
    }
    return loops;
  }

  /** Para cada etapa, os destinos das saídas e das exceções presas. */
  private static Map<String, List<String>> nextOf(List<RunStep> steps) {
    Map<String, List<String>> next = new LinkedHashMap<>();
    for (RunStep step : steps) {
      List<String> targets = new ArrayList<>();
      for (RunStep.Way way : step.ways()) {
        if (way.target() != null) {
          targets.add(way.target());
        }
      }
      next.put(step.id(), targets);
    }
    return next;
  }

  private static Map<String, List<String>> previousOf(
      Map<String, List<String>> next) {
    Map<String, List<String>> previous = new LinkedHashMap<>();
    for (String id : next.keySet()) {
      previous.put(id, new ArrayList<>());
    }
    for (Map.Entry<String, List<String>> entry : next.entrySet()) {
      for (String target : entry.getValue()) {
        previous.computeIfAbsent(target, id -> new ArrayList<>())
            .add(entry.getKey());
      }
    }
    return previous;
  }

  /**
   * As etapas alcançadas a partir de {@code from}, sem entrar em {@code avoid}.
   */
  private static Set<String> walk(List<String> from,
      Map<String, List<String>> links, String avoid) {
    Set<String> visited = new HashSet<>();
    Deque<String> pending = new ArrayDeque<>(from);
    while (!pending.isEmpty()) {
      String current = pending.pop();
      if (!current.equals(avoid) && visited.add(current)) {
        pending.addAll(links.getOrDefault(current, List.of()));
      }
    }
    return visited;
  }
}
