package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;

/**
 * O lançamento e a captura da escalação do BPMN (ADR 0043, semântica 4). A
 * escalação não é crítica: o caminho que a lançou segue, a borda que não
 * interrompe abre um caminho a mais, e sem captura ela só fica registrada.
 */
final class RunEscalations {

  private static final String NOT_EVALUATED = "Dados da escalação não "
      + "calculados.";
  private static final String NOT_CAPTURED = "Dados da escalação não "
      + "capturados.";

  private record Raised(RunEscalation escalation, RunHandlers.Handler handler) {
  }

  private RunEscalations() {
  }

  /**
   * As escalações que o fim ou o evento intermediário lança. As capturas de
   * todas são achadas antes, porque saem ao mesmo tempo; as que não
   * interrompem valem primeiro, e uma atividade já interrompida não captura
   * outra. {@code errorFollows} diz que o mesmo fim lança um erro, que é
   * crítico e prevalece sobre a captura que interromperia.
   *
   * @return {@code true} quando uma captura interrompeu a atividade em que o
   *         lançamento está, e o caminho dele acabou
   */
  static boolean throwAt(RunFlow flow, RunPlace place, boolean errorFollows) {
    List<Raised> raised = new ArrayList<>();
    for (RunStep.ThrownEscalation thrown : place.step().escalations()) {
      RunEscalation escalation = new RunEscalation(thrown.code(),
          thrown.name(), RunPayloads.thrown(flow, place, thrown.payload(),
              thrown.mappings(), NOT_EVALUATED));
      announce(flow, place, escalation, RunEffect.EscalationOrigin.EVENT);
      raised.add(new Raised(escalation, find(flow, place, escalation)));
    }
    for (Raised one : raised) {
      if (one.handler() == null) {
        unhandled(flow, place, one.escalation(),
            RunEffect.EscalationOrigin.EVENT);
      } else if (!one.handler().boundary().interrupting()) {
        capture(flow, one.handler(), one.escalation());
      }
    }
    if (errorFollows) {
      return false;
    }
    List<String> interrupted = new ArrayList<>();
    for (Raised one : raised) {
      RunHandlers.Handler handler = one.handler();
      if (handler == null || !handler.boundary().interrupting()) {
        continue;
      }
      String ref = handler.place().ref();
      if (interrupted.stream().noneMatch(
          done -> done.equals(ref) || RunRefs.isWithin(ref, done))) {
        capture(flow, handler, one.escalation());
        interrupted.add(ref);
      }
    }
    return !interrupted.isEmpty();
  }

  /**
   * A execução filha da etapa {@code call} lançou uma escalação que ela não
   * captura: a borda da etapa ou a de um subprocesso de fora a recebe, com a
   * filha em andamento ou já terminada.
   */
  static InterpreterResult childEscalated(RunTarget target,
      RunEscalation escalation) {
    RunStep step = target.step();
    boolean pending = target.token().state() == RunToken.State.PENDING;
    boolean runs = pending && step.runsAsChild()
        && target.plan().semantics().runsEscalationEvents();
    if (!runs) {
      return new InterpreterResult.Refused(RunRefusal.NOT_ACTIONABLE);
    }
    RunPlace call = target.place();
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    announce(flow, call, escalation, RunEffect.EscalationOrigin.CHILD);
    RunHandlers.Handler handler = find(flow, call, escalation);
    if (handler != null) {
      capture(flow, handler, escalation);
    } else {
      unhandled(flow, call, escalation, RunEffect.EscalationOrigin.CHILD);
    }
    return RunSettle.conclude(flow);
  }

  private static RunHandlers.Handler find(RunFlow flow, RunPlace from,
      RunEscalation escalation) {
    return RunHandlers.find(flow.plan(), from, escalation.code(),
        RunStep.Boundary::escalationCatches);
  }

  private static void announce(RunFlow flow, RunPlace place,
      RunEscalation escalation, RunEffect.EscalationOrigin origin) {
    flow.addEffect(new RunEffect.EscalationThrown(place.ref(),
        place.step().name(), escalation.code(), escalation.name(), origin));
  }

  /**
   * A borda que interrompe tira a atividade e o que está dentro dela; a que
   * não interrompe só abre o caminho da borda.
   */
  private static void capture(RunFlow flow, RunHandlers.Handler handler,
      RunEscalation escalation) {
    RunPlace at = handler.place();
    RunStep.Boundary boundary = handler.boundary();
    if (boundary.interrupting()) {
      flow.interrupt(at.ref());
    }
    flow.addEffect(new RunEffect.EscalationCaught(at.ref(), at.step().name(),
        boundary.id(), boundary.name(), escalation.code(),
        boundary.interrupting()));
    RunPayloads.keep(flow, at, boundary, handler.caught(), escalation.values(),
        NOT_CAPTURED);
    flow.depart(at, boundary);
  }

  /** Sem captura: sobe para quem chamou a execução ou só fica registrada. */
  private static void unhandled(RunFlow flow, RunPlace place,
      RunEscalation escalation, RunEffect.EscalationOrigin origin) {
    if (flow.plan().called()) {
      flow.addEffect(new RunEffect.EscalationPropagated(escalation.code(),
          escalation.name(), escalation.values()));
    } else {
      flow.addEffect(new RunEffect.EscalationUnresolved(place.ref(),
          place.step().name(), escalation.code(), escalation.name(), origin));
    }
  }
}
