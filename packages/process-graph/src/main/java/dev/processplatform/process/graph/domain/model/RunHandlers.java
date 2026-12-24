package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * A busca da borda que captura um erro ou uma escalação: sobe do escopo mais
 * interno para o de fora, e no mesmo nível o código específico vale antes do
 * genérico.
 */
final class RunHandlers {

  /** A borda que captura e a etapa em que ela está presa. */
  record Handler(RunPlace place, RunStep.Boundary boundary,
      RunStep.Catch caught) {
  }

  private RunHandlers() {
  }

  /**
   * A captura do código a partir da etapa {@code from} para fora, ou
   * {@code null}; {@code catchesOf} escolhe as capturas de erro ou as de
   * escalação de cada borda.
   */
  static Handler find(RunLevel plan, RunPlace from, String code,
      Function<RunStep.Boundary, List<RunStep.Catch>> catchesOf) {
    RunPlace place = from;
    while (place != null) {
      Handler handler = at(place, code, catchesOf);
      if (handler != null) {
        return handler;
      }
      place = ownerOf(plan, place);
    }
    return null;
  }

  /** Todas as capturas que a busca alcança a partir da etapa {@code from}. */
  static List<RunStep.Catch> reachable(RunLevel plan, RunPlace from,
      Function<RunStep.Boundary, List<RunStep.Catch>> catchesOf) {
    List<RunStep.Catch> reached = new ArrayList<>();
    RunPlace place = from;
    while (place != null) {
      for (RunStep.Boundary boundary : place.step().boundaries()) {
        reached.addAll(catchesOf.apply(boundary));
      }
      place = ownerOf(plan, place);
    }
    return reached;
  }

  /** O subprocesso que contém a etapa, ou {@code null} na raiz. */
  static RunPlace ownerOf(RunLevel plan, RunPlace place) {
    return place.scope() == null
        ? null
        : RunPlace.locate(plan, place.scope());
  }

  private static Handler at(RunPlace place, String code,
      Function<RunStep.Boundary, List<RunStep.Catch>> catchesOf) {
    Handler generic = null;
    for (RunStep.Boundary boundary : place.step().boundaries()) {
      for (RunStep.Catch caught : catchesOf.apply(boundary)) {
        if (caught.code() == null) {
          generic = generic == null
              ? new Handler(place, boundary, caught)
              : generic;
        } else if (caught.code().equals(code)) {
          return new Handler(place, boundary, caught);
        }
      }
    }
    return generic;
  }
}
