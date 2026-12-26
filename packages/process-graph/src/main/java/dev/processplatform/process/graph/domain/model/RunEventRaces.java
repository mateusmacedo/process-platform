package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A corrida da decisão por evento (BPMN 10.5.6 e 13.3.4): a ficha espera em
 * cada destino ao mesmo tempo, e a primeira que sai escolhe o caminho; as
 * outras da mesma passagem deixam de esperar.
 *
 * <p>
 * NOTE: a passagem não tem estado próprio. Cada uma deixa uma ficha em cada
 * destino, na mesma ordem, e por isso a enésima ficha de um destino corre com a
 * enésima dos outros. Vale porque o destino só tem a entrada que vem da
 * decisão, conferido na publicação.
 */
final class RunEventRaces {

  private RunEventRaces() {
  }

  /**
   * Fecha as esperas que perderam para a ficha {@code token}, que ainda está em
   * {@code winner}. Não faz nada quando a etapa não vem de uma decisão por
   * evento.
   */
  static void decide(RunFlow flow, RunPlace winner, RunToken token) {
    Optional<RunPlace> gateway = gatewayBefore(winner);
    int turn = turnOf(flow, token);
    if (gateway.isEmpty() || turn < 0) {
      return;
    }
    List<RunEffect.LostWait> lost = lostWaits(flow, gateway.get(), winner,
        turn);
    flow.removeTokens(held -> lost.stream()
        .anyMatch(wait -> wait.token().equals(held.id())));
    flow.addEffect(new RunEffect.EventRaceDecided(gateway.get().ref(),
        gateway.get().step().name(), winner.ref(), winner.step().name(),
        token.id(), lost));
  }

  private static Optional<RunPlace> gatewayBefore(RunPlace target) {
    return target.level().steps().stream()
        .filter(step -> leadsTo(step, target.step().id())).findFirst()
        .map(step -> RunPlace.in(target.level(), target.scope(), step.id()));
  }

  private static boolean leadsTo(RunStep step, String target) {
    return step.kind() == NodeKind.EVENT_GATEWAY && step.exits().stream()
        .anyMatch(exit -> target.equals(exit.target()));
  }

  private static List<RunEffect.LostWait> lostWaits(RunFlow flow,
      RunPlace gateway, RunPlace winner, int turn) {
    List<RunEffect.LostWait> lost = new ArrayList<>();
    for (RunStep.Exit exit : gateway.step().exits()) {
      RunPlace rival = gateway.target(exit);
      if (rival == null || rival.ref().equals(winner.ref())) {
        continue;
      }
      List<RunToken> waiting = tokensAt(flow, rival.ref());
      if (turn < waiting.size()) {
        lost.add(new RunEffect.LostWait(rival.ref(), waiting.get(turn).id(),
            rival.step().name()));
      }
    }
    return lost;
  }

  private static int turnOf(RunFlow flow, RunToken token) {
    return tokensAt(flow, token.ref()).stream().map(RunToken::id).toList()
        .indexOf(token.id());
  }

  private static List<RunToken> tokensAt(RunFlow flow, String ref) {
    return flow.tokens().stream().filter(token -> token.ref().equals(ref))
        .toList();
  }
}
