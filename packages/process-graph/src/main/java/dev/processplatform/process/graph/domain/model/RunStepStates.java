package dev.processplatform.process.graph.domain.model;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * O estado de cada etapa no diagrama da execução, como o
 * {@code engine-states.ts} do painel: com ficha ativa, com ficha em espera
 * numa junção ou já resolvida. A ficha manda: a etapa resolvida a que um
 * laço voltou aparece como ativa, e o subprocesso em andamento também.
 */
public final class RunStepStates {

  public enum State {
    ACTIVE,
    WAITING,
    DONE
  }

  private RunStepStates() {
  }

  /** Pelo endereço; a etapa que a execução ainda não alcançou fica fora. */
  public static Map<String, State> of(RunLevel plan, RunState state) {
    Map<String, State> states = new LinkedHashMap<>();
    for (String ref : resolvedRefs(plan, state)) {
      states.put(ref, State.DONE);
    }
    for (RunToken token : state.tokens()) {
      boolean waiting = token.state() == RunToken.State.WAITING;
      states.put(token.ref(), waiting ? State.WAITING : State.ACTIVE);
    }
    return states;
  }

  /**
   * As etapas de onde a execução já saiu ao menos uma vez; a sem saída,
   * como o Fim, conta quando a execução chegou a ela e ela está vazia.
   */
  private static Set<String> resolvedRefs(RunLevel plan, RunState state) {
    Set<String> taken = new HashSet<>(state.takenExits());
    List<RunPlace> places = RunPlace.all(plan);
    Set<String> reached = reachedRefs(plan, places, taken);
    Set<String> occupied = new HashSet<>();
    for (RunToken token : state.tokens()) {
      occupied.add(token.ref());
    }
    Set<String> resolved = new LinkedHashSet<>();
    for (RunPlace place : places) {
      boolean ended = place.step().exits().isEmpty()
          && reached.contains(place.ref()) && !occupied.contains(place.ref());
      if (ended || wasLeft(place, taken)) {
        resolved.add(place.ref());
      }
    }
    return resolved;
  }

  /**
   * As etapas a que a execução chegou: o Início, o destino de cada caminho
   * percorrido e o Início do canvas de cada subprocesso alcançado.
   *
   * <p>
   * NOTE: {@link RunPlace#all} traz cada subprocesso antes das etapas de
   * dentro, e uma passada basta para todos os níveis.
   */
  private static Set<String> reachedRefs(RunLevel plan, List<RunPlace> places,
      Set<String> taken) {
    Set<String> reached = new HashSet<>();
    reached.add(plan.startId());
    for (RunPlace place : places) {
      for (RunStep.Way way : place.step().ways()) {
        boolean followed = way.target() != null
            && taken.contains(RunRefs.exitKey(place.ref(), way.id()));
        if (followed) {
          reached.add(RunRefs.of(place.scope(), way.target()));
        }
      }
    }
    for (RunPlace place : places) {
      RunPlace entry = place.innerStart();
      if (entry != null && reached.contains(place.ref())) {
        reached.add(entry.ref());
      }
    }
    return reached;
  }

  /** A execução saiu da etapa por uma saída ou por uma exceção que a fecha. */
  private static boolean wasLeft(RunPlace place, Set<String> taken) {
    for (RunStep.Exit exit : place.step().exits()) {
      if (taken.contains(RunRefs.exitKey(place.ref(), exit.id()))) {
        return true;
      }
    }
    for (RunStep.Boundary boundary : place.step().boundaries()) {
      boolean left = boundary.interrupting()
          && taken.contains(RunRefs.exitKey(place.ref(), boundary.id()));
      if (left) {
        return true;
      }
    }
    return false;
  }
}
