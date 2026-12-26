package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O começo de uma execução (BPMN 13.4.1): a escolha do Início, entre os do
 * processo principal, e a chegada dos dados do evento que o disparou.
 *
 * <p>
 * NOTE: os Inícios são alternativos. A execução passa só pelo escolhido, e os
 * outros não a afetam: cada ocorrência de um deles inicia outra execução.
 */
final class RunStarts {

  /** O gatilho do Início e o que ele captura, que falta no tempo. */
  private record Trigger(EventDefinition.Type type, RunStep.Catch caught) {

    String eventName() {
      return caught == null ? null : caught.code();
    }
  }

  private RunStarts() {
  }

  /** Os ids dos Inícios do nível, na ordem do desenho. */
  static List<String> idsOf(Graph level) {
    List<String> ids = new ArrayList<>();
    for (Node node : level.nodes()) {
      if (node.kind() == NodeKind.START) {
        ids.add(node.id());
      }
    }
    return ids;
  }

  /** O primeiro Início sem gatilho do nível, ou {@code null} sem nenhum. */
  static String plainIdOf(Graph level) {
    for (Node node : level.nodes()) {
      if (node.kind() == NodeKind.START && !node.data().hasEventDefinition()) {
        return node.id();
      }
    }
    return null;
  }

  /** Inicia a execução no ponto dado, ou diz por que não dá. */
  static InterpreterResult begin(RunLevel plan, StartPoint point,
      ExpressionEngine expressions) {
    RunRefusal refusal = refusalOf(plan, point);
    if (refusal != null) {
      return new InterpreterResult.Refused(refusal);
    }
    String chosen = point.node() == null ? plan.startId() : point.node();
    RunPlace start = RunPlace.in(plan, null, chosen);
    RunFlow flow = RunFlow.open(plan, RunState.initial(), expressions);
    if (point instanceof StartPoint.Triggered triggered) {
      occur(flow, start, triggered);
    } else {
      flow.addEffect(startedAt(start, point));
    }
    flow.arrive(start);
    return RunSettle.conclude(flow);
  }

  private static RunEffect startedAt(RunPlace start, StartPoint point) {
    return point.node() == null
        ? new RunEffect.ProcessStarted()
        : new RunEffect.ProcessStarted(start.ref(), start.step().name(), null,
            null);
  }

  private static RunRefusal refusalOf(RunLevel plan, StartPoint point) {
    List<RunStep> starts = plan.steps().stream()
        .filter(step -> step.kind() == NodeKind.START).toList();
    if (starts.isEmpty()) {
      return RunRefusal.MISSING_START;
    }
    if (point.node() == null) {
      return unchosenRefusal(starts);
    }
    for (RunStep start : starts) {
      if (start.id().equals(point.node())) {
        return chosenRefusal(start, point);
      }
    }
    return RunRefusal.UNKNOWN_START;
  }

  private static RunRefusal unchosenRefusal(List<RunStep> starts) {
    long plain = starts.stream()
        .filter(start -> !start.node().data().hasEventDefinition()).count();
    if (plain == 0) {
      return RunRefusal.ONLY_EVENT_STARTS;
    }
    return plain > 1 ? RunRefusal.START_NOT_CHOSEN : null;
  }

  private static RunRefusal chosenRefusal(RunStep start, StartPoint point) {
    if (point instanceof StartPoint.Triggered triggered) {
      return triggerOf(start, triggered.definition()) == null
          ? RunRefusal.UNKNOWN_START_EVENT
          : null;
    }
    return start.node().data().hasEventDefinition()
        ? RunRefusal.START_BY_EVENT
        : null;
  }

  /** O gatilho da definição, ou {@code null} quando o Início não a tem. */
  private static Trigger triggerOf(RunStep start, String definition) {
    RunStep.Catch message = catchOf(start.messageCatches(), definition);
    if (message != null) {
      return new Trigger(EventDefinition.Type.MESSAGE, message);
    }
    RunStep.Catch signal = catchOf(start.signalCatches(), definition);
    if (signal != null) {
      return new Trigger(EventDefinition.Type.SIGNAL, signal);
    }
    BoundaryClock clock = start.flowEvent().clock();
    return clock != null && clock.definitionId().equals(definition)
        ? new Trigger(EventDefinition.Type.TIMER, null)
        : null;
  }

  private static RunStep.Catch catchOf(List<RunStep.Catch> catches,
      String definition) {
    for (RunStep.Catch caught : catches) {
      if (definition.equals(caught.definitionId())) {
        return caught;
      }
    }
    return null;
  }

  /** Os dados do evento ficam na saída do Início, antes de a ficha seguir. */
  private static void occur(RunFlow flow, RunPlace start,
      StartPoint.Triggered point) {
    Trigger trigger = triggerOf(start.step(), point.definition());
    flow.addEffect(new RunEffect.ProcessStarted(start.ref(),
        start.step().name(), trigger.type(), trigger.eventName()));
    if (trigger.type() == EventDefinition.Type.MESSAGE) {
      RunMessageEvents.keepAtStart(flow, start, trigger.caught(),
          point.values());
    }
    if (trigger.type() == EventDefinition.Type.SIGNAL) {
      keepSignal(flow, start, trigger.caught(), point.values());
    }
  }

  private static void keepSignal(RunFlow flow, RunPlace start,
      RunStep.Catch caught, Map<String, Object> values) {
    RunPayloads.report(flow, start,
        RunPayloads.store(flow, start.ref(), caught, values, null),
        RunSignalEvents.NOT_CAPTURED);
  }
}
