package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.CANCELLED;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.chain;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.cycling;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.dated;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.everyEvent;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.lasting;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.milestone;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunSignal;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.SignalGraphs;

/** Os eventos intermediários no fluxo normal: o lançamento e a captura. */
final class FlowEventCases {

  private static final Instant ARRIVAL = Instant
      .parse("2026-01-31T12:00:00Z");
  private static final RunEvent DUE = new RunEvent.DeadlineReached("w", null,
      null);

  private FlowEventCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("01:01-557",
            "O gatilho capturado é a causa que faz o fluxo seguir",
            FlowEventCases::theTriggerIsTheCauseThatMovesTheFlow),
        new ConformanceCase("01:01-557",
            "O evento lançado tem um resultado, e o fluxo segue",
            FlowEventCases::theThrownEventHasAResult),
        new ConformanceCase("01:01-557",
            "Um processo com cada evento do fluxo roda do Início ao fim de "
                + "término",
            FlowEventCases::runsAProcessWithEveryEvent),
        new ConformanceCase("01:01-580",
            "O evento intermediário não inicia nem termina o processo",
            FlowEventCases::neitherStartsNorEndsTheProcess),
        new ConformanceCase("01:01-672",
            "A espera por uma data vence no instante dela, mesmo já passado",
            FlowEventCases::waitsForTheDate),
        new ConformanceCase("01:01-672",
            "A espera por uma repetição vence uma vez, na próxima ocorrência",
            FlowEventCases::waitsForTheNextOccurrence),
        new ConformanceCase("10:10-194",
            "O lançamento sem gatilho marca um ponto do processo e a ficha "
                + "segue",
            FlowEventCases::marksAPointOfTheProcess),
        new ConformanceCase("10:10-194",
            "A mensagem, o sinal e a escalação saem na chegada da ficha, que "
                + "segue",
            FlowEventCases::throwsAsTheTokenArrives),
        new ConformanceCase("10:10-195",
            "A ficha fica na captura de tempo até o vencimento",
            FlowEventCases::holdsTheTokenUntilTheTime),
        new ConformanceCase("10:10-195",
            "A ficha fica na captura de sinal até o sinal chegar",
            FlowEventCases::holdsTheTokenUntilTheSignal),
        new ConformanceCase("10:10-226",
            "O lançamento múltiplo lança cada gatilho atribuído, e a ficha "
                + "segue",
            FlowEventCases::throwsEveryTrigger),
        new ConformanceCase("10:10-320",
            "O tempo só começa a contar quando a ficha chega ao evento",
            FlowEventCases::startsCountingOnArrival),
        new ConformanceCase("11:11-057",
            "Cada definição do lançamento tem o resultado do tipo dela",
            FlowEventCases::eachDefinitionHasTheResultOfItsType),
        new ConformanceCase("11:11-099",
            "O evento é consumido ao ocorrer, e o fluxo que sai dele é seguido",
            FlowEventCases::consumesTheEventAndGoesOn));
  }

  private static RunDriver startedWith(Node event) {
    return RunDriver.started(chain(event, task("t")));
  }

  private static Instant dueOf(RunDriver run) {
    return run.clocksStartedAt(ARRIVAL).state().stepTimers().getFirst()
        .timer().dueAt(ARRIVAL);
  }

  private static void theTriggerIsTheCauseThatMovesTheFlow() {
    RunDriver run = startedWith(lasting("w", NodeKind.WAIT_EVENT, "PT2H"));
    assertEquals(List.of("s:out"), run.state().takenExits());

    run.apply(DUE);

    assertEquals(List.of("s:out", "w:received"), run.state().takenExits());
  }

  private static void theThrownEventHasAResult() {
    RunDriver run = RunDriver.started(MessageGraphs.sequence(
        MessageGraphs.throwing("m", NodeKind.THROW_EVENT, "cancelado"),
        task("t")));

    assertEquals(MessageGraphs.CANCELLED,
        run.effect(RunEffect.MessageSent.class).messageName());
    assertEquals(List.of("t"), run.refs());
  }

  private static void runsAProcessWithEveryEvent() {
    RunDriver run = RunDriver.started(everyEvent());
    assertEquals("m", run.effect(RunEffect.MilestoneReached.class).step());
    assertEquals("sm", run.effect(RunEffect.MessageSent.class).step());
    assertEquals(List.of("wm"), run.refs());

    run.apply(new RunEvent.MessageReceived("wm", null, MessageGraphs.CANCELLED,
        Map.of()));
    assertEquals(List.of("wt"), run.refs());

    run.apply(new RunEvent.DeadlineReached("wt", null, null));
    assertEquals("bl",
        run.effect(RunEffect.EscalationCaught.class).exception());
    assertEquals("be", run.effect(RunEffect.ErrorCaught.class).exception());
    assertEquals("ts", run.effect(RunEffect.SignalThrown.class).step());
    assertEquals(Set.of("conferir", "aprovar"), Set.copyOf(run.refs()));

    run.apply(complete("aprovar"));
    run.assertFinishedWith(CANCELLED);
  }

  private static void neitherStartsNorEndsTheProcess() {
    RunDriver run = RunDriver.started(chain(task("a"),
        milestone("m", "Separação"),
        lasting("w", NodeKind.TIMER, "PT2H")));
    assertEquals(List.of("a"), run.refs());

    run.apply(complete("a"));
    assertEquals(RunState.Status.RUNNING, run.state().status());

    run.apply(DUE);
    assertEquals("e", run.effect(RunEffect.PathEnded.class).step());
  }

  private static void waitsForTheDate() {
    RunDriver later = startedWith(
        dated("w", NodeKind.TIMER, "2026-12-25T10:00Z"));
    RunDriver past = startedWith(
        dated("w", NodeKind.TIMER, "2020-12-25T10:00Z"));

    assertEquals(Instant.parse("2026-12-25T10:00:00Z"), dueOf(later));
    assertEquals(Instant.parse("2020-12-25T10:00:00Z"), dueOf(past));
    assertEquals(List.of("t"), past.apply(DUE).refs());
  }

  private static void waitsForTheNextOccurrence() {
    RunDriver run = startedWith(
        cycling("w", NodeKind.TIMER, "R/2026-01-31T09:00Z/PT2H"));

    assertEquals(Instant.parse("2026-01-31T13:00:00Z"), dueOf(run));

    run.apply(DUE);

    assertEquals(List.of("t"), run.refs());
    assertEquals(List.of(), run.state().stepTimers());
    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(DUE));
  }

  private static void marksAPointOfTheProcess() {
    RunDriver run = startedWith(milestone("m", "Separação"));

    assertEquals("Separação",
        run.effect(RunEffect.MilestoneReached.class).milestone());
    assertEquals(List.of("t"), run.refs());
  }

  private static void throwsAsTheTokenArrives() {
    RunDriver message = RunDriver.started(chain(
        MessageGraphs.throwing("x", NodeKind.THROW_EVENT, "cancelado"),
        task("t")).withDeclarations(MessageGraphs.declarations()));
    RunDriver signal = RunDriver.started(chain(
        SignalGraphs.throwing("x", NodeKind.THROW_EVENT, "fechado"),
        task("t")).withDeclarations(SignalGraphs.declarations()));
    RunDriver escalation = RunDriver.started(chain(
        EscalationGraphs.throwing("x", NodeKind.THROW_EVENT, "atraso"),
        task("t")).withDeclarations(EscalationGraphs.declarations()));

    assertEquals("x", message.effect(RunEffect.MessageSent.class).step());
    assertEquals("x", signal.effect(RunEffect.SignalThrown.class).step());
    assertEquals("x",
        escalation.effect(RunEffect.EscalationThrown.class).step());
    for (RunDriver run : List.of(message, signal, escalation)) {
      assertEquals(List.of("t"), run.refs());
    }
  }

  private static RunDriver throwingSeveral() {
    return RunDriver.started(
        chain(FlowEventGraphs.throwingSeveral("x"), task("t"))
            .withDeclarations(FlowEventGraphs.eachDeclaration()));
  }

  private static <T extends RunEffect> List<T> effectsOf(RunDriver run,
      Class<T> type) {
    return run.effects().stream().filter(type::isInstance).map(type::cast)
        .toList();
  }

  private static void throwsEveryTrigger() {
    RunDriver run = throwingSeveral();

    assertEquals(1, effectsOf(run, RunEffect.MessageSent.class).size());
    assertEquals(1, effectsOf(run, RunEffect.SignalThrown.class).size());
    assertEquals(2, effectsOf(run, RunEffect.EscalationThrown.class).size());
    assertEquals(List.of("t"), run.refs());
  }

  private static void eachDefinitionHasTheResultOfItsType() {
    RunDriver run = throwingSeveral();

    assertEquals(MessageGraphs.CANCELLED,
        run.effect(RunEffect.MessageSent.class).messageName());
    assertEquals(SignalGraphs.CLOSED,
        run.effect(RunEffect.SignalThrown.class).signalName());
    assertEquals(
        List.of(EscalationGraphs.LATE_CODE, EscalationGraphs.LIMIT_CODE),
        effectsOf(run, RunEffect.EscalationThrown.class).stream()
            .map(RunEffect.EscalationThrown::escalationCode).toList());
  }

  private static void holdsTheTokenUntilTheTime() {
    RunDriver run = startedWith(lasting("w", NodeKind.TIMER, "PT2H"));
    assertEquals(List.of("w"), run.refs());

    run.apply(DUE);

    assertEquals(List.of("t"), run.refs());
  }

  private static void holdsTheTokenUntilTheSignal() {
    RunDriver run = RunDriver
        .started(SignalGraphs.parallel(List.of(
            SignalGraphs.waiting("w", "fechado"), task("t"))));
    assertEquals(List.of("w"), run.refs());

    run.receive(new RunSignal(SignalGraphs.CLOSED, Map.of()));

    assertEquals(List.of("t"), run.refs());
  }

  private static void startsCountingOnArrival() {
    RunDriver run = RunDriver.started(
        chain(task("a"), lasting("w", NodeKind.TIMER, "PT2H")));
    assertEquals(List.of(), run.state().stepTimers());

    run.apply(complete("a"));

    assertEquals(Instant.parse("2026-01-31T14:00:00Z"), dueOf(run));
  }

  private static void consumesTheEventAndGoesOn() {
    RunSignal closed = new RunSignal(SignalGraphs.CLOSED, Map.of());
    RunDriver run = RunDriver
        .started(SignalGraphs.parallel(
            List.of(SignalGraphs.waiting("w1", "fechado"),
                SignalGraphs.waiting("w2", "fechado"), task("t"))));

    run.receive(closed);
    assertEquals(List.of("w2"), run.refs());

    run.receive(closed);
    assertEquals(List.of("t"), run.refs());
  }
}
