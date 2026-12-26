package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * O envio e o recebimento da mensagem do BPMN (semântica 4). Quem envia segue o
 * caminho sem esperar resposta; a mensagem recebida é endereçada a uma ativação
 * e consumida uma vez, pela borda ou pela própria etapa que a espera.
 *
 * <p>
 * NOTE: a mensagem enviada não volta às esperas da mesma execução: ela é uma
 * comunicação entre participantes, e quem executa a versão a leva para fora. A
 * enviada e a recebida preenchem as chaves de correlação que a execução ainda
 * não tem ({@link RunCorrelations}).
 */
final class RunMessageEvents {

  private static final String NOT_EVALUATED = "Dados da mensagem não "
      + "calculados.";

  private RunMessageEvents() {
  }

  /**
   * As mensagens que o fim, o evento intermediário ou a tarefa envia.
   *
   * <p>
   * NOTE: a que a atividade da tarefa leva a um serviço não vira envio da
   * plataforma, mas também preenche as chaves: a correlação da tarefa de envio
   * é a mesma pelos dois caminhos, e a resposta do serviço pode chegar antes de
   * a atividade terminar.
   */
  static void sendAt(RunFlow flow, RunPlace place) {
    for (RunStep.SentMessage sent : place.step().messages()) {
      Map<String, Object> values = RunPayloads.thrown(flow, place,
          sent.payload(), sent.mappings(), NOT_EVALUATED);
      if (sent.published()) {
        flow.addEffect(new RunEffect.MessageSent(place.ref(),
            place.step().name(), sent.name(), values, RunCorrelations
                .retentionOf(flow.plan(), place.scope(), sent.name())));
      }
      RunCorrelations.learn(flow, place, sent.name(), values,
          RunEffect.KeyOrigin.SENT);
    }
  }

  /**
   * Entrega a mensagem à ativação. Sem nome, é a resolução direta, que só serve
   * à espera por evento que não refere mensagem. A que leva outro valor numa
   * chave que a execução já tem é de outra execução, e a que não traz uma chave
   * declarada não diz de quem é: as duas são recusadas.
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
    RunRefusal diverged = RunCorrelations.refusalOf(target, event);
    if (diverged != null) {
      return new InterpreterResult.Refused(diverged);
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
    RunEventRaces.decide(flow, place, target.token());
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
    learn(flow, place, event);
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
    learn(flow, at, event);
    flow.depart(at, boundary);
  }

  /**
   * Guarda na saída do Início os dados da mensagem que iniciou a execução, que
   * também dá os primeiros valores das chaves de correlação.
   */
  static void keepAtStart(RunFlow flow, RunPlace start, RunStep.Catch caught,
      Map<String, Object> values) {
    announceMismatch(flow, start, caught.code(),
        RunPayloads.store(flow, start.ref(), caught, values, null));
    RunCorrelations.learn(flow, start, caught.code(), values,
        RunEffect.KeyOrigin.RECEIVED);
  }

  private static void learn(RunFlow flow, RunPlace place,
      RunEvent.MessageReceived event) {
    RunCorrelations.learn(flow, place, event.message(), event.values(),
        RunEffect.KeyOrigin.RECEIVED);
  }

  /**
   * As fichas da etapa e de dentro dela que executam uma atividade; sem a
   * etapa, as da execução inteira.
   */
  static List<String> activitiesWithin(RunFlow flow, String ref) {
    List<String> activities = new ArrayList<>();
    for (RunToken token : flow.tokens()) {
      boolean within = ref == null || token.ref().equals(ref)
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
