package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Uma etapa localizada na execução: o endereço, a etapa, o nível a que ela
 * pertence e o subprocesso dono do nível ({@code scope}, {@code null} na
 * raiz), como o {@code engine-places.ts} do painel.
 */
record RunPlace(String ref, RunStep step, RunLevel level, String scope) {

  /** A etapa {@code id} do nível, ou {@code null} sem ela. */
  static RunPlace in(RunLevel level, String scope, String id) {
    if (id == null) {
      return null;
    }
    return level.step(id)
        .map(step -> new RunPlace(RunRefs.of(scope, step.id()), step, level,
            scope))
        .orElse(null);
  }

  /** A etapa do endereço, ou {@code null} quando ele não leva a uma. */
  static RunPlace locate(RunLevel root, String ref) {
    String scope = RunRefs.scopeOf(ref);
    if (scope == null) {
      return in(root, null, ref);
    }
    RunPlace owner = locate(root, scope);
    RunLevel inner = owner == null ? null : owner.step().inner();
    return inner == null ? null : in(inner, scope, RunRefs.idOf(ref));
  }

  /** A etapa aberta na execução, que sempre está no desenho dela. */
  static RunPlace locateOpen(RunLevel root, RunOpenStep step) {
    RunPlace place = locate(root, step.step());
    if (place == null) {
      throw new IllegalStateException(
          "A etapa aberta não está no desenho da execução: " + step.step());
    }
    return place;
  }

  /** Todas as etapas, com as dos canvas internos em que a execução entra. */
  static List<RunPlace> all(RunLevel root) {
    List<RunPlace> places = new ArrayList<>();
    collect(root, null, places);
    return places;
  }

  private static void collect(RunLevel level, String scope,
      List<RunPlace> places) {
    for (RunStep step : level.steps()) {
      RunPlace place = new RunPlace(RunRefs.of(scope, step.id()), step,
          level, scope);
      places.add(place);
      if (step.inner() != null) {
        collect(step.inner(), place.ref(), places);
      }
    }
  }

  /** O Início do canvas interno, ou {@code null} quando não dá para entrar. */
  RunPlace innerStart() {
    RunLevel inner = step.inner();
    return inner == null ? null : in(inner, ref, inner.startId());
  }

  /** A etapa aonde o caminho leva, no mesmo nível, ou {@code null}. */
  RunPlace target(RunStep.Way way) {
    return in(level, scope, way.target());
  }
}
