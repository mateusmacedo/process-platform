package dev.processplatform.process.graph.domain.model;

import java.util.List;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * As chaves de correlação que a execução calcula pelos dados do processo (ADR
 * 0057): o valor é o que os vínculos da assinatura dizem dos dados de agora, e
 * muda com eles.
 *
 * <p>
 * WHY: a chave que os dados ainda não deixam calcular fica sem valor, e não
 * livre: livre, ela receberia a mensagem de outra instância.
 */
final class RunContextKeys {

  private RunContextKeys() {
  }

  /**
   * Recalcula as chaves do processo e as de cada versão chamada em que a
   * simulação está; só a que muda de valor é guardada e avisada.
   */
  static void refresh(RunFlow flow) {
    refresh(flow, flow.plan(), RunKeyOwner.RUN, null);
    for (RunToken token : flow.tokens()) {
      RunPlace place = token.state() == RunToken.State.SCOPE
          ? RunPlace.locate(flow.plan(), token.ref())
          : null;
      if (place != null && place.step().inner() != null) {
        refresh(flow, place.step().inner(),
            RunKeyOwner.calledAt(place.ref()), place);
      }
    }
  }

  /** {@code caller} é o subprocesso dono do nível, {@code null} na raiz. */
  private static void refresh(RunFlow flow, RunLevel level,
      RunKeyOwner owner, RunPlace caller) {
    List<RunKeySubscription> subscriptions = level.keySubscriptions();
    if (subscriptions.isEmpty()) {
      return;
    }
    Scope visible = RunExpressions.scopeOf(level, owner.ref(), flow.data());
    for (RunKeySubscription subscription : subscriptions) {
      RunKeyExtraction read = RunKeyExtraction.of(subscription, visible,
          flow.expressions());
      RunKeyValue value = read.complete()
          ? RunKeyValue.filled(owner, subscription.key(), read.values())
          : RunKeyValue.withoutValue(owner, subscription.key(),
              read.failed());
      if (!flow.keys().contains(value)) {
        flow.keepKey(value);
        announce(flow, subscription, value, caller);
      }
    }
  }

  /**
   * WHY: a chave que ficou sem valor só é um problema para quem espera uma
   * mensagem, e quem o diz é a espera ({@link RunCorrelations#announceOpened}).
   */
  private static void announce(RunFlow flow, RunKeySubscription subscription,
      RunKeyValue value, RunPlace caller) {
    if (value.failed().isEmpty()) {
      flow.addEffect(new RunEffect.CorrelationUpdated(value.owner().ref(),
          caller == null ? null : caller.step().name(), null, value.owner(),
          subscription.key(), subscription.name(),
          RunEffect.KeyOrigin.CONTEXT));
    }
  }
}
