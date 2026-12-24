package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalListenerView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalListeners;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalSubscriptions;

/**
 * Diz de onde vem cada inscrição em sinal que o passo projeta: a espera da
 * própria etapa ou uma borda dela, com o nome das duas.
 *
 * <p>
 * WHY: o plano da versão está no workflow; a API da execução não o tem, e
 * buscá-lo a cada leitura pediria a permissão de ler a versão do processo a
 * quem só lê execuções.
 *
 * <p>
 * NOTE: quais fichas escutam é decisão do interpretador
 * ({@code RunSubscriptions}), que lê o mesmo plano: a etapa da inscrição
 * existe nele. A inscrição que a espera e as bordas dividem vira uma escuta de
 * cada.
 */
final class SignalOrigins {

  private SignalOrigins() {
  }

  /** Os mesmos efeitos, com quem escuta cada sinal no lugar da inscrição. */
  static List<EffectView> describedIn(RunLevel plan,
      List<EffectView> effects) {
    List<EffectView> described = new ArrayList<>();
    for (EffectView effect : effects) {
      described.add(effect instanceof SignalSubscriptions listening
          ? new SignalListeners(
              listenersOf(plan, listening.subscriptions()))
          : effect);
    }
    return described;
  }

  private static List<SignalListenerView> listenersOf(RunLevel plan,
      List<SignalSubscription> subscriptions) {
    List<SignalListenerView> listeners = new ArrayList<>();
    for (List<SignalSubscription> ofToken : byToken(subscriptions)) {
      RunStep step = plan.stepAt(ofToken.getFirst().step()).orElseThrow();
      listeners.addAll(listenersOf(step, ofToken));
    }
    return listeners;
  }

  private static Collection<List<SignalSubscription>> byToken(
      List<SignalSubscription> subscriptions) {
    Map<String, List<SignalSubscription>> byToken = new LinkedHashMap<>();
    for (SignalSubscription subscription : subscriptions) {
      byToken.computeIfAbsent(subscription.token(),
          token -> new ArrayList<>()).add(subscription);
    }
    return byToken.values();
  }

  /** A espera da etapa primeiro e depois as bordas, na ordem do desenho. */
  private static List<SignalListenerView> listenersOf(RunStep step,
      List<SignalSubscription> subscriptions) {
    List<SignalListenerView> listeners = new ArrayList<>(listenersOf(step,
        subscriptions, step.signalCatches(), null));
    for (RunStep.Boundary boundary : step.boundaries()) {
      listeners.addAll(listenersOf(step, subscriptions,
          boundary.signalCatches(), EffectViews.exceptionOf(boundary)));
    }
    return listeners;
  }

  private static List<SignalListenerView> listenersOf(RunStep step,
      List<SignalSubscription> subscriptions, List<RunStep.Catch> catches,
      ExceptionView exception) {
    List<SignalListenerView> listeners = new ArrayList<>();
    for (SignalSubscription subscription : subscriptions) {
      if (hears(catches, subscription.signal())) {
        listeners.add(new SignalListenerView(subscription.step(),
            EffectViews.nameOr(step.name(), subscription.step()),
            subscription.token(), subscription.signal(), exception));
      }
    }
    return listeners;
  }

  private static boolean hears(List<RunStep.Catch> catches, String signal) {
    return catches.stream()
        .anyMatch(caught -> Objects.equals(caught.code(), signal));
  }
}
