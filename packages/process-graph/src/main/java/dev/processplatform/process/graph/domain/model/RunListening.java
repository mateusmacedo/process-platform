package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Uma ficha ativa e o que ela pode capturar: a etapa em que está e as bordas
 * que escutam por ela.
 *
 * <p>
 * NOTE: o "para cada" é uma atividade só: as bordas dele escutam pela ficha do
 * item aberto mais antigo, para o gatilho não disparar uma vez por item.
 */
record RunListening(RunToken token, RunStep step,
    List<RunStep.Boundary> boundaries) {

  /** As fichas ativas, na ordem delas; a que saiu do plano fica de fora. */
  static List<RunListening> of(RunLevel plan, List<RunToken> tokens,
      Map<String, RunCollection> collections) {
    List<RunListening> listening = new ArrayList<>();
    Set<String> collected = new HashSet<>();
    for (RunToken token : tokens) {
      RunPlace place = active(token)
          ? RunPlace.locate(plan, token.ref())
          : null;
      if (place != null) {
        boolean firstOfActivity = !collections.containsKey(token.ref())
            || collected.add(token.ref());
        listening.add(new RunListening(token, place.step(),
            firstOfActivity ? place.step().boundaries() : List.of()));
      }
    }
    return listening;
  }

  private static boolean active(RunToken token) {
    return token.state() == RunToken.State.PENDING
        || token.state() == RunToken.State.SCOPE;
  }
}
