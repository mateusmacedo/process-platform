package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.forEach;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.listing;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.CANCELLED;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.terminating;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.split;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.wrapping;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.SignalGraphs;

/** Os fins de término e de sinal, e a conclusão da instância. */
final class EndEventCases {

  private EndEventCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("08:08-211",
            "O término encerra o subprocesso em que está",
            EndEventCases::terminatesTheSubprocess),
        new ConformanceCase("10:10-016",
            "O término encerra na hora as atividades e os itens do \"para "
                + "cada\"",
            EndEventCases::terminatesActivitiesAndItems),
        new ConformanceCase("10:10-016",
            "Nenhuma borda trata o término",
            EndEventCases::noBoundaryHandlesTheTermination),
        new ConformanceCase("10:10-151",
            "Sem Fim, a etapa sem saída encerra o caminho dela e o processo "
                + "espera os paralelos",
            EndEventCases::waitsForEveryPathWithoutAnEnd),
        new ConformanceCase("10:10-152",
            "Sem Fim, a ficha é consumida quando a última etapa termina",
            EndEventCases::consumesTheTokenAfterTheLastStep),
        new ConformanceCase("10:10-170",
            "O fim de sinal difunde o sinal a qualquer nível do processo",
            EndEventCases::broadcastsTheSignalOfTheEnd),
        new ConformanceCase("10:10-171",
            "O término encerra todas as atividades do processo",
            EndEventCases::terminatesEveryActivity),
        new ConformanceCase("10:10-313",
            "Com uma atividade em curso, a instância não está concluída",
            EndEventCases::isNotCompleteWithAnActiveActivity),
        new ConformanceCase("10:10-315",
            "Uma ficha no término encerra o processo inteiro",
            EndEventCases::oneTokenTerminatesTheProcess),
        new ConformanceCase("11:11-126",
            "As atividades que restavam no processo são encerradas",
            EndEventCases::terminatesTheRemainingActivities),
        new ConformanceCase("11:11-198",
            "O término não afeta outra instância do mesmo processo",
            EndEventCases::anotherInstanceGoesOn),
        new ConformanceCase("11:11-200",
            "A instância conclui quando o Início foi visitado e não resta "
                + "ficha",
            EndEventCases::completesWithoutAnyTokenLeft),
        new ConformanceCase("11:11-201",
            "O término do subprocesso não afeta os níveis de fora",
            EndEventCases::theLevelsOutsideGoOn));
  }

  /** A tarefa "t", que leva ao término, ao lado do outro caminho. */
  private static Graph besides(List<Node> other) {
    return parallel(List.of(task("t"), terminating("x")), other);
  }

  /** A tarefa "t", que leva ao término, ao lado dos outros dois caminhos. */
  private static Graph besides(List<Node> first, List<Node> second) {
    return parallel(List.of(task("t"), terminating("x")), first, second);
  }

  private static RunEffect.ScopeTerminated terminated(RunDriver run) {
    return run.effect(RunEffect.ScopeTerminated.class);
  }

  private static void terminatesTheSubprocess() {
    RunDriver run = RunDriver.started(ErrorGraphs
        .guarded(subprocess("sp", besides(List.of(task("other"))))));

    run.apply(complete("sp/t"));

    assertEquals("sp", terminated(run).scope());
    assertEquals(List.of("after"), run.refs());
  }

  private static void terminatesActivitiesAndItems() {
    RunDriver run = RunDriver.started(
        besides(List.of(request("a")), List.of(forEach("fe", 2))),
        listing("i1", "i2", "i3"));
    String activity = run.state().tokens().get(1).id();

    run.apply(complete("t"));

    assertEquals(List.of(), run.refs());
    assertEquals(List.of(activity), terminated(run).cancelledActivities());
    assertEquals(3, terminated(run).cancelledItems());
    assertEquals(Map.of(), run.state().collections());
  }

  private static void noBoundaryHandlesTheTermination() {
    RunDriver run = RunDriver.started(ErrorGraphs.guarded(
        subprocess("sp", besides(List.of(task("other")))),
        ErrorGraphs.catching("b", "sp", null)));

    run.apply(complete("sp/t"));

    assertEquals(List.of("after"), run.refs());
    assertFalse(run.effects().stream()
        .anyMatch(RunEffect.ErrorCaught.class::isInstance));
  }

  /** O Início, a abertura paralela e duas tarefas sem nada depois. */
  private static Graph withoutEnd() {
    return graph(
        List.of(node("s", NodeKind.START), split("p", "a", "b"), task("ta"),
            task("tb")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "tb")));
  }

  private static void waitsForEveryPathWithoutAnEnd() {
    RunDriver run = RunDriver.started(withoutEnd());

    run.apply(complete("ta"));

    assertEquals("ta", run.effect(RunEffect.PathEnded.class).step());
    assertEquals(List.of("tb"), run.refs());
    assertEquals(RunState.Status.RUNNING, run.state().status());
  }

  private static void consumesTheTokenAfterTheLastStep() {
    RunDriver run = RunDriver.started(withoutEnd()).apply(complete("ta"));

    run.apply(complete("tb"));

    assertEquals("tb", run.effect(RunEffect.PathEnded.class).step());
    assertEquals(List.of(), run.refs());
    assertEquals(RunState.Status.COMPLETED, run.state().status());
  }

  private static void broadcastsTheSignalOfTheEnd() {
    RunDriver run = RunDriver.started(parallel(
        List.of(task("t"), throwing("x", NodeKind.END, "fechado")),
        List.of(waiting("w", "fechado"), task("n1")),
        List.of(wrapping("sp", waiting("inner", "fechado")), task("n2"))));

    run.apply(complete("t"));

    assertEquals(SignalGraphs.CLOSED,
        run.effect(RunEffect.SignalThrown.class).signalName());
    assertEquals(Set.of("n1", "n2"), Set.copyOf(run.refs()));
  }

  private static void terminatesEveryActivity() {
    RunDriver run = RunDriver
        .started(besides(List.of(request("a")), List.of(request("b"))));

    run.apply(complete("t"));

    assertEquals(2, terminated(run).cancelledActivities().size());
    assertEquals(List.of(), run.refs());
  }

  private static void isNotCompleteWithAnActiveActivity() {
    RunDriver run = RunDriver
        .started(parallel(List.of(task("a")), List.of(request("b"))));

    run.apply(complete("a"));

    assertEquals(List.of("b"), run.refs());
    assertEquals(RunState.Status.RUNNING, run.state().status());
    assertNull(run.state().outcome());
  }

  private static void oneTokenTerminatesTheProcess() {
    RunDriver run = RunDriver.started(besides(List.of(task("other"))));
    assertEquals(RunState.Status.RUNNING, run.state().status());

    run.apply(complete("t"));

    run.assertFinishedWith(CANCELLED);
    assertNull(terminated(run).scope());
  }

  private static void terminatesTheRemainingActivities() {
    RunDriver run = RunDriver.started(
        besides(List.of(task("done"), task("active")), List.of(task("b"))));
    run.apply(complete("done"));

    run.apply(complete("t"));

    assertEquals(2, terminated(run).cancelledSteps());
    assertEquals(List.of(), run.refs());
  }

  private static void anotherInstanceGoesOn() {
    Graph drawing = besides(List.of(task("other")));
    RunDriver first = RunDriver.started(RunGraphs.plan(drawing));
    RunDriver second = RunDriver.started(RunGraphs.plan(drawing));

    first.apply(complete("t"));

    first.assertFinishedWith(CANCELLED);
    assertEquals(List.of("t", "other"), second.refs());
  }

  private static void completesWithoutAnyTokenLeft() {
    RunDriver run = RunDriver.started(
        parallel(List.of(task("a")), List.of(wrapping("sp", task("i")))));
    assertEquals("s:out", run.state().takenExits().getFirst());

    run.apply(complete("a"));
    assertEquals(List.of("sp", "sp/i"), run.refs());
    assertEquals(RunState.Status.RUNNING, run.state().status());

    run.apply(complete("sp/i"));
    assertEquals(List.of(), run.refs());
    assertEquals(RunState.Status.COMPLETED, run.state().status());
  }

  private static void theLevelsOutsideGoOn() {
    Node middle = subprocess("sp", besides(List.of(task("other"))));
    Node outer = subprocess("outer",
        parallel(List.of(middle, task("i2")), List.of(task("i3"))));
    RunDriver run = RunDriver
        .started(parallel(List.of(outer), List.of(task("beside"))));

    run.apply(complete("outer/sp/t"));

    assertEquals(Set.of("beside", "outer", "outer/i2", "outer/i3"),
        Set.copyOf(run.refs()));
  }
}
