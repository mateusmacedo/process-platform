package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunSubscription;
import dev.processplatform.process.graph.domain.model.RunSubscriptions;

/**
 * As ativações da execução que recebem um sinal difundido por outra: uma por
 * ficha, a mais interna primeiro, para a captura de dentro agir antes de a
 * borda de fora interromper o escopo dela.
 *
 * <p>
 * NOTE: a lista é a do momento da entrega, para o que a entrega abrir não
 * receber o mesmo sinal.
 */
final class SignalTargets {

  private SignalTargets() {
  }

  static List<RunSubscription> of(RunLevel plan, RunState state,
      String signalName) {
    Map<String, RunSubscription> byToken = new LinkedHashMap<>();
    for (RunSubscription subscription : RunSubscriptions.of(plan, state)) {
      if (subscription.hears(signalName)) {
        byToken.putIfAbsent(subscription.token(), subscription);
      }
    }
    return byToken.values().stream()
        .sorted(Comparator.comparingInt(SignalTargets::depth).reversed())
        .toList();
  }

  private static int depth(RunSubscription subscription) {
    return (int) subscription.step().chars()
        .filter(character -> character == '/').count();
  }
}
