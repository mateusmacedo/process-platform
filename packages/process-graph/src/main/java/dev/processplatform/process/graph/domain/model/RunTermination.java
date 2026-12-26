package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * O fim de término do BPMN: encerra na hora o que está em curso no nível dele,
 * sem compensar e sem tratar evento, e diz o que saiu. Dentro de um subprocesso
 * o nível de fora segue pela saída dele; na raiz, a execução termina.
 */
final class RunTermination {

  private RunTermination() {
  }

  static void at(RunFlow flow, RunPlace end) {
    String scope = end.scope();
    List<String> activities = RunMessageEvents.activitiesWithin(flow, scope);
    int steps = 0;
    Set<String> collecting = new LinkedHashSet<>();
    for (RunToken token : within(flow, scope)) {
      if (flow.collection(token.ref()) != null) {
        collecting.add(token.ref());
      } else if (token.state() != RunToken.State.SCOPE) {
        steps++;
      }
    }
    int items = collecting.stream()
        .mapToInt(ref -> flow.collection(ref).unfinished()).sum();
    int arrivals = flow.arrivalsWithin(scope);
    flow.terminate(scope);
    flow.addEffect(new RunEffect.ScopeTerminated(scope, end.ref(),
        end.step().name(), activities, steps + collecting.size(), items,
        arrivals));
  }

  private static List<RunToken> within(RunFlow flow, String scope) {
    List<RunToken> found = new ArrayList<>();
    for (RunToken token : flow.tokens()) {
      if (scope == null || RunRefs.isWithin(token.ref(), scope)) {
        found.add(token);
      }
    }
    return found;
  }
}
