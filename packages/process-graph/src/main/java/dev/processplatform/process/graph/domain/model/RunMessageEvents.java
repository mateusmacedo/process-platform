package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;

/**
 * O envio e o recebimento da mensagem do BPMN (semântica 4). Quem envia segue o
 * caminho sem esperar resposta; a mensagem recebida é endereçada a uma ativação
 * e consumida uma vez, pela borda ou pela própria etapa que a espera.
 *
 * <p>
 * NOTE: a mensagem enviada não volta às esperas da mesma execução: ela é uma
 * comunicação entre participantes, e quem executa a versão a leva para fora.
 */
final class RunMessageEvents {

  private static final String NOT_EVALUATED = "Dados da mensagem não "
      + "calculados.";

  private RunMessageEvents() {
  }

  /** As mensagens que o fim, o evento intermediário ou a tarefa envia. */
  static void sendAt(RunFlow flow, RunPlace place) {
    for (RunStep.SentMessage sent : place.step().messages()) {
      flow.addEffect(new RunEffect.MessageSent(place.ref(),
          place.step().name(), sent.name(), RunPayloads.thrown(flow, place,
              sent.payload(), sent.mappings(), NOT_EVALUATED)));
    }
  }

  /**
   * Entrega a mensagem à ativação. Sem nome, é a resolução direta, que só serve
   * à espera por evento que não refere mensagem.
   */
  static InterpreterResult received(RunTarget target,
      RunEvent.MessageReceived event) {
    if (event.message() == null) {
      return target.step().messageCatches().isEmpty()
          ? RunSignals.messageReceived(target)
          : refused();
    }
    if (!awaits(target, event.message())) {
      return refused();
    }
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    RunStep.Catch own = matching(target.step().messageCatches(),
        event.message());
    if (own == null) {
      captureAtBoundary(flow, target, event);
    } else {
      resolve(flow, target, own, event);
    }
    return RunSettle.conclude(flow);
  }

  private static boolean awaits(RunTarget target, String message) {
    String token = target.token().id();
    return RunMessageWaits.of(target.plan(), target.state()).stream()
        .anyMatch(
            wait -> wait.token().equals(token) && wait.awaits(message));
  }

  private static RunStep.Catch matching(List<RunStep.Catch> catches,
      String message) {
    for (RunStep.Catch caught : catches) {
      if (message.equals(caught.code())) {
        return caught;
      }
    }
    return null;
  }

  /** A espera por evento segue pela saída do recebido; a tarefa, pela única. */
  private static void resolve(RunFlow flow, RunTarget target,
      RunStep.Catch caught, RunEvent.MessageReceived event) {
    RunPlace place = target.place();
    RunStep step = place.step();
    RunStep.Exit received = step.exit(Ports.RECEIVED);
    String resolved = target.token().id();
    flow.removeTokens(token -> token.id().equals(resolved));
    List<RunEffect.ExitTaken> taken = received == null
        ? List.of()
        : List.of(
            new RunEffect.ExitTaken(received.id(), received.name(), null));
    flow.addEffect(new RunEffect.StepResolved(place.ref(), step.name(),
        RunEffect.ResolvedBy.MESSAGE, taken, List.of(), null));
    announceMismatch(flow, place, event.message(),
        RunPayloads.store(flow, place.ref(), caught, event.values(),
            received == null ? null : received.name()));
    flow.depart(place, received == null ? step.firstExit() : received);
  }

  /**
   * A mensagem é consumida uma vez: com mais de uma borda à espera da mesma, só
   * a primeira do desenho a recebe.
   */
  private static void captureAtBoundary(RunFlow flow, RunTarget target,
      RunEvent.MessageReceived event) {
    for (RunStep.Boundary boundary : target.step().boundaries()) {
      RunStep.Catch caught = matching(boundary.messageCatches(),
          event.message());
      if (caught != null) {
        capture(flow, target, boundary, caught, event);
        return;
      }
    }
  }

  private static void capture(RunFlow flow, RunTarget target,
      RunStep.Boundary boundary, RunStep.Catch caught,
      RunEvent.MessageReceived event) {
    RunPlace at = target.place();
    List<String> cancelled = List.of();
    if (boundary.interrupting()) {
      cancelled = activitiesWithin(flow, at.ref());
      flow.interrupt(at.ref());
    }
    flow.addEffect(new RunEffect.MessageCaught(at.ref(), target.token().id(),
        at.step().name(), boundary.id(), boundary.name(), event.message(),
        boundary.interrupting(), cancelled));
    announceMismatch(flow, at, event.message(),
        RunPayloads.store(flow, RunRefs.of(at.scope(), boundary.id()), caught,
            event.values(), null));
    flow.depart(at, boundary);
  }

  /** As fichas da etapa e de dentro dela que executam uma atividade. */
  private static List<String> activitiesWithin(RunFlow flow, String ref) {
    List<String> activities = new ArrayList<>();
    for (RunToken token : flow.tokens()) {
      boolean within = token.ref().equals(ref)
          || RunRefs.isWithin(token.ref(), ref);
      RunPlace place = within
          ? RunPlace.locate(flow.plan(), token.ref())
          : null;
      if (place != null && ActivityBlocks.runsActivity(place.step().node(),
          flow.plan().semantics())) {
        activities.add(token.id());
      }
    }
    return activities;
  }

  private static void announceMismatch(RunFlow flow, RunPlace place,
      String message, List<String> fields) {
    if (!fields.isEmpty()) {
      flow.addEffect(new RunEffect.MessageMismatched(place.ref(),
          place.step().name(), message, fields));
    }
  }

  private static InterpreterResult refused() {
    return new InterpreterResult.Refused(RunRefusal.MESSAGE_NOT_AWAITED);
  }
}
