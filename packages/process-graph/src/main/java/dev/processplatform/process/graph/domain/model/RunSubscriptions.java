package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Os sinais que a execução escuta num estado: os da espera por evento parada e
 * os das bordas das atividades ativas. Quem executa a versão grava uma
 * inscrição por item, para entregar o sinal lançado por outra execução.
 *
 * <p>
 * NOTE: o "para cada" é uma atividade só: as bordas dele escutam pela ficha do
 * item aberto mais antigo, para o sinal não disparar uma vez por item.
 */
public final class RunSubscriptions {

  private RunSubscriptions() {
  }

  public static List<RunSubscription> of(RunLevel plan, RunState state) {
    return of(plan, state.tokens(), state.collections());
  }

  static List<RunSubscription> of(RunLevel plan, List<RunToken> tokens,
      Map<String, RunCollection> collections) {
    if (!plan.semantics().runsSignalEvents()) {
      return List.of();
    }
    Set<RunSubscription> subscriptions = new LinkedHashSet<>();
    Set<String> collected = new HashSet<>();
    for (RunToken token : tokens) {
      RunPlace place = activePlace(plan, token);
      if (place != null) {
        boolean firstOfActivity = !collections.containsKey(token.ref())
            || collected.add(token.ref());
        if (firstOfActivity) {
          addAll(subscriptions, token, boundarySignals(place.step()));
        }
        addAll(subscriptions, token, place.step().signalCatches());
      }
    }
    return List.copyOf(subscriptions);
  }

  /** Onde a ficha está; nulo quando ela não está ativa ou saiu do plano. */
  private static RunPlace activePlace(RunLevel plan, RunToken token) {
    return active(token) ? RunPlace.locate(plan, token.ref()) : null;
  }

  private static boolean active(RunToken token) {
    return token.state() == RunToken.State.PENDING
        || token.state() == RunToken.State.SCOPE;
  }

  private static List<RunStep.Catch> boundarySignals(RunStep step) {
    List<RunStep.Catch> catches = new ArrayList<>();
    for (RunStep.Boundary boundary : step.boundaries()) {
      catches.addAll(boundary.signalCatches());
    }
    return catches;
  }

  private static void addAll(Set<RunSubscription> subscriptions,
      RunToken token, List<RunStep.Catch> catches) {
    for (RunStep.Catch caught : catches) {
      subscriptions
          .add(new RunSubscription(token.ref(), token.id(), caught.code()));
    }
  }
}
