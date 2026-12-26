package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * O lançamento e a captura do sinal do BPMN (ADR 0043, semântica 4). O sinal é
 * difundido sem alvo: quem o lança segue o caminho, e toda ativação à escuta o
 * recebe, a que interrompe e a que não interrompe.
 *
 * <p>
 * NOTE: a própria execução entrega o sinal às capturas dela; quem a executa
 * entrega o mesmo lançamento às outras execuções e não de volta a esta. As
 * duas entregas passam por {@link #deliver}, para o mesmo desenho dar o mesmo
 * resultado qualquer que seja a origem do sinal.
 */
final class RunSignalEvents {

  static final String NOT_CAPTURED = "Dados do sinal não capturados.";

  private static final String NOT_EVALUATED = "Dados do sinal não "
      + "calculados.";

  /** Uma borda que escuta o sinal, na ficha da atividade em que está. */
  private record Listener(RunToken token, RunPlace place,
      RunStep.Boundary boundary, RunStep.Catch caught) {
  }

  private RunSignalEvents() {
  }

  /**
   * Os sinais que o fim ou o evento intermediário lança. A entrega às capturas
   * da execução espera as chegadas que já estavam a caminho, para quem segue
   * depois do lançamento não receber o que ele próprio lançou.
   */
  static void throwAt(RunFlow flow, RunPlace place) {
    for (RunStep.ThrownSignal thrown : place.step().signals()) {
      RunSignal signal = new RunSignal(thrown.name(), RunPayloads.thrown(flow,
          place, thrown.payload(), thrown.mappings(), NOT_EVALUATED));
      flow.addEffect(new RunEffect.SignalThrown(place.ref(),
          place.step().name(), signal.name(), signal.values()));
      flow.deliverLater(signal);
    }
  }

  /**
   * O sinal lançado fora desta execução, entregue a todas as ativações dela à
   * escuta.
   */
  static InterpreterResult receivedByRun(RunFlow flow, RunSignal signal) {
    boolean listening = flow.subscriptions().stream()
        .anyMatch(subscription -> subscription.hears(signal.name()));
    if (!listening) {
      return new InterpreterResult.Refused(RunRefusal.NOT_ACTIONABLE);
    }
    deliver(flow, signal, flow.tokens());
    return RunSettle.conclude(flow);
  }

  /**
   * O sinal lançado fora desta execução, respondido por uma ativação à escuta
   * na simulação: a entrega vale para a execução inteira, pela mesma regra de
   * {@link #receivedByRun}.
   */
  static InterpreterResult received(RunTarget target, RunSignal signal) {
    String tokenId = target.token().id();
    boolean listening = RunSubscriptions
        .of(target.plan(), target.state()).stream()
        .anyMatch(subscription -> subscription.token().equals(tokenId)
            && subscription.hears(signal.name()));
    if (!listening) {
      return new InterpreterResult.Refused(RunRefusal.NOT_ACTIONABLE);
    }
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    deliver(flow, signal, flow.tokens());
    return RunSettle.conclude(flow);
  }

  /**
   * Entrega às fichas: primeiro as bordas que não interrompem, depois as que
   * interrompem, da atividade de fora para a de dentro e, na mesma, a do nome
   * antes da de qualquer sinal, e por fim as esperas que sobraram.
   *
   * <p>
   * NOTE: as fichas são as do momento da entrega; o que ela abre não recebe o
   * mesmo sinal.
   */
  static void deliver(RunFlow flow, RunSignal signal, List<RunToken> tokens) {
    List<Listener> listeners = boundaryListeners(flow, signal, tokens);
    for (Listener listener : listeners) {
      if (!listener.boundary().interrupting()) {
        capture(flow, listener, signal);
      }
    }
    listeners.stream()
        .filter(listener -> listener.boundary().interrupting())
        .sorted(Comparator.comparingLong(RunSignalEvents::depthOf)
            .thenComparing(RunSignalEvents::isGeneric))
        .forEach(listener -> {
          if (flow.holds(listener.token())) {
            capture(flow, listener, signal);
          }
        });
    for (RunToken token : tokens) {
      if (flow.holds(token)) {
        receiveAtWait(flow, token, signal);
      }
    }
  }

  private static List<Listener> boundaryListeners(RunFlow flow,
      RunSignal signal, List<RunToken> tokens) {
    List<RunSubscription> subscriptions = flow.subscriptions();
    List<Listener> listeners = new ArrayList<>();
    for (RunToken token : tokens) {
      boolean subscribed = subscriptions.stream().anyMatch(
          subscription -> subscription.token().equals(token.id())
              && subscription.hears(signal.name()));
      RunPlace place = subscribed
          ? RunPlace.locate(flow.plan(), token.ref())
          : null;
      if (place == null) {
        continue;
      }
      for (RunStep.Boundary boundary : place.step().boundaries()) {
        RunStep.Catch caught = matching(boundary.signalCatches(), signal);
        if (caught != null) {
          listeners.add(new Listener(token, place, boundary, caught));
        }
      }
    }
    return listeners;
  }

  /** A captura do nome vale antes da genérica. */
  private static RunStep.Catch matching(List<RunStep.Catch> catches,
      RunSignal signal) {
    RunStep.Catch generic = null;
    for (RunStep.Catch caught : catches) {
      if (signal.name().equals(caught.code())) {
        return caught;
      }
      if (caught.code() == null && generic == null) {
        generic = caught;
      }
    }
    return generic;
  }

  private static boolean isGeneric(Listener listener) {
    return listener.caught().code() == null;
  }

  /** Quantos subprocessos envolvem a atividade da borda. */
  private static long depthOf(Listener listener) {
    return listener.place().ref().chars()
        .filter(character -> character == '/').count();
  }

  private static void capture(RunFlow flow, Listener listener,
      RunSignal signal) {
    RunPlace at = listener.place();
    RunStep.Boundary boundary = listener.boundary();
    if (boundary.interrupting()) {
      flow.interrupt(at.ref());
    }
    flow.addEffect(new RunEffect.SignalCaught(at.ref(), at.step().name(),
        boundary.id(), boundary.name(), signal.name(),
        boundary.interrupting()));
    RunPayloads.keep(flow, at, boundary, listener.caught(), signal.values(),
        NOT_CAPTURED);
    flow.depart(at, boundary);
  }

  private static void receiveAtWait(RunFlow flow, RunToken token,
      RunSignal signal) {
    RunPlace place = RunPlace.locate(flow.plan(), token.ref());
    if (place == null || token.state() != RunToken.State.PENDING) {
      return;
    }
    RunStep step = place.step();
    RunStep.Catch caught = matching(step.signalCatches(), signal);
    RunStep.Exit received = step.exit(Ports.RECEIVED);
    if (caught == null || received == null) {
      return;
    }
    RunEventRaces.decide(flow, place, token);
    flow.removeTokens(item -> item.id().equals(token.id()));
    flow.addEffect(new RunEffect.StepResolved(place.ref(), step.name(),
        RunEffect.ResolvedBy.SIGNAL,
        List.of(new RunEffect.ExitTaken(received.id(), received.name(), null)),
        List.of(), null));
    RunPayloads.report(flow, place, RunPayloads.store(flow, place.ref(),
        caught, signal.values(), received.name()), NOT_CAPTURED);
    flow.depart(place, received);
  }
}
