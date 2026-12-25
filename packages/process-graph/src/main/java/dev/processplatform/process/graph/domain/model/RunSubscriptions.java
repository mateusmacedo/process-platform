package dev.processplatform.process.graph.domain.model;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Os sinais que a execução escuta num estado: os da espera por evento parada e
 * os das bordas das atividades ativas. Quem executa a versão grava uma
 * inscrição por item, para entregar o sinal lançado por outra execução.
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
    for (RunListening listening : RunListening.of(plan, tokens, collections)) {
      for (RunStep.Boundary boundary : listening.boundaries()) {
        addAll(subscriptions, listening.token(), boundary.signalCatches());
      }
      addAll(subscriptions, listening.token(),
          listening.step().signalCatches());
    }
    return List.copyOf(subscriptions);
  }

  private static void addAll(Set<RunSubscription> subscriptions,
      RunToken token, List<RunStep.Catch> catches) {
    for (RunStep.Catch caught : catches) {
      subscriptions
          .add(new RunSubscription(token.ref(), token.id(), caught.code()));
    }
  }
}
