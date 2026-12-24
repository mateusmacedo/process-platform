package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.ErrorGraphs.CREDIT_CODE;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.STOCK_CODE;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.catching;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.failingSubprocess;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.CaughtByCaller;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunError;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.TestActivities;

final class ErrorCases {

  private ErrorCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("02:02-137",
            "A falha do processamento da atividade gera um erro",
            ErrorCases::raisesAnErrorWhenTheActivityFails),
        new ConformanceCase("07:07-216",
            "A atividade que falha deixa de estar ativa e segue pela borda",
            ErrorCases::leavesTheActiveStateWhenTheActivityFails),
        new ConformanceCase("07:07-233",
            "O fault do serviço é erro interruptivo com o código recebido",
            ErrorCases::treatsTheServiceFaultAsAnInterruptingError),
        new ConformanceCase("09:09-107",
            "O lançamento sem dados de entrada deixa o erro sem carga",
            ErrorCases::throwsNoDataWithoutDataInput),
        new ConformanceCase("09:09-108",
            "A captura sem dados de saída não leva a carga ao processo",
            ErrorCases::keepsNoDataWithoutDataOutput),
        new ConformanceCase("10:10-005",
            "O erro é lançado pelo evento de fim ou pela falha da atividade",
            ErrorCases::throwsExplicitlyAndImplicitly),
        new ConformanceCase("10:10-012",
            "O erro suspende a execução no lugar em que foi lançado",
            ErrorCases::suspendsTheExecutionWhereItWasThrown),
        new ConformanceCase("10:10-158",
            "O erro nomeado termina os caminhos ativos do subprocesso",
            ErrorCases::terminatesEveryActivePathOfTheSubprocess),
        new ConformanceCase("10:10-159",
            "A borda da atividade envolvente mais próxima captura o erro",
            ErrorCases::isCaughtByTheNearestEnclosingActivity),
        new ConformanceCase("10:10-160",
            "Sem captura, uma pessoa confirma o erro e a instância termina",
            ErrorCases::waitsForAPersonWhenNothingCatches),
        new ConformanceCase("10:10-243",
            "A borda captura o erro nomeado ou, sem nome, qualquer erro",
            ErrorCases::catchesTheNamedErrorOrAny),
        new ConformanceCase("08:08-067",
            "O erro do processo chamado sobe até a borda da CallActivity",
            ErrorCases::carriesTheErrorOfTheCalledProcessToTheCallActivity));
  }

  private static RunEvent failure(String code) {
    return new RunEvent.ActivityFailed("a", null, code, Map.of());
  }

  private static RunDriver guardedActivity() {
    return RunDriver.started(guarded(node("a", NodeKind.AUTOMATED_TASK),
        catching("b", "a", "estoque")));
  }

  private static Graph failingProcess() {
    Node errorEnd = throwing("x", "estoque");
    return graph(List.of(node("s", NodeKind.START), task("t"), errorEnd),
        List.of(link("s", "t"), link("t", "x")))
        .withDeclarations(ErrorGraphs.declarations());
  }

  /** O subprocesso "sp" que envia a carga no erro, com a borda "b". */
  private static RunDriver thrownWithData(Node boundary) {
    Node errorEnd = throwing("x", "estoque").with(NodeField.EVENT_INPUTS,
        List.of(new EventInput("def-x",
            TestActivities.mappings("motivo", "etapas.t1.campo_motivo"))));
    return sending(errorEnd, boundary);
  }

  private static RunDriver sending(Node errorEnd, Node boundary) {
    Graph inner = graph(
        List.of(node("is", NodeKind.START),
            withFields(task("t1"), field("motivo", "text")),
            errorEnd),
        List.of(link("is", "t1"), link("t1", "x")));
    return RunDriver.started(guarded(subprocess("sp", inner), boundary))
        .apply(complete("sp/t1", Map.of("motivo", "sem saldo")));
  }

  private static void raisesAnErrorWhenTheActivityFails() {
    RunDriver run = guardedActivity();

    run.apply(failure(STOCK_CODE));

    assertEquals(STOCK_CODE,
        run.effect(RunEffect.ErrorThrown.class).errorCode());
  }

  private static void leavesTheActiveStateWhenTheActivityFails() {
    RunDriver run = guardedActivity();

    run.apply(failure(STOCK_CODE));

    assertEquals("a", run.effect(RunEffect.ErrorCaught.class).step());
    assertEquals(List.of("r-b"), run.refs());
  }

  private static void treatsTheServiceFaultAsAnInterruptingError() {
    RunDriver run = RunDriver.started(guarded(
        node("a", NodeKind.AUTOMATED_TASK), exception("g", "a")));

    run.apply(failure("http_503"));

    RunEffect.ErrorThrown thrown = run.effect(RunEffect.ErrorThrown.class);
    assertEquals("http_503", thrown.errorCode());
    assertEquals(RunEffect.ErrorOrigin.ACTIVITY, thrown.origin());
    assertEquals(List.of("r-g"), run.refs());
  }

  private static void throwsNoDataWithoutDataInput() {
    RunDriver run = sending(throwing("x", "estoque"),
        capturing(catching("b", "sp", "estoque"), "falha"));

    assertEquals(Map.of(), run.values("b"));
  }

  private static void keepsNoDataWithoutDataOutput() {
    RunDriver run = thrownWithData(catching("b", "sp", "estoque"));

    assertEquals(List.of("r-b"), run.refs());
    assertFalse(run.state().data().containsKey("b"));
  }

  private static void throwsExplicitlyAndImplicitly() {
    RunDriver explicit = RunDriver.started(failingProcess())
        .apply(complete("t"));
    RunDriver implicit = guardedActivity().apply(failure(STOCK_CODE));

    assertEquals(RunEffect.ErrorOrigin.EVENT,
        explicit.effect(RunEffect.ErrorThrown.class).origin());
    assertEquals(RunEffect.ErrorOrigin.ACTIVITY,
        implicit.effect(RunEffect.ErrorThrown.class).origin());
  }

  private static void suspendsTheExecutionWhereItWasThrown() {
    RunDriver run = RunDriver.started(failingProcess()).apply(complete("t"));

    assertEquals(RunState.Status.RUNNING, run.state().status());
    assertEquals(List.of("x"), run.refs());
    assertEquals(RunToken.State.FAILED,
        run.state().tokens().get(0).state());
  }

  private static void terminatesEveryActivePathOfTheSubprocess() {
    RunDriver run = RunDriver.started(
        guarded(failingSubprocess(), catching("b", "sp", "estoque")));
    assertEquals(List.of("sp", "sp/t1", "sp/t2"), run.refs());

    run.apply(complete("sp/t1"));

    assertEquals("SemEstoque",
        run.effect(RunEffect.ErrorThrown.class).errorName());
    assertEquals(List.of("r-b"), run.refs());
  }

  private static void isCaughtByTheNearestEnclosingActivity() {
    Graph deepest = graph(
        List.of(node("ds", NodeKind.START), throwing("x", "estoque")),
        List.of(link("ds", "x")));
    Graph inner = graph(
        List.of(node("is", NodeKind.START), subprocess("sp2", deepest),
            exception("near", "sp2"), task("inside")),
        List.of(link("is", "sp2"), link("near", "inside")));

    RunDriver run = RunDriver.started(guarded(subprocess("sp", inner),
        catching("far", "sp", "estoque")));

    assertEquals("sp/sp2",
        run.effect(RunEffect.ErrorCaught.class).step());
    assertEquals(List.of("sp", "sp/inside"), run.refs());
  }

  private static void waitsForAPersonWhenNothingCatches() {
    RunDriver run = RunDriver.started(failingProcess()).apply(complete("t"));
    assertEquals("x",
        run.effect(RunEffect.ErrorUnresolved.class).step());

    run.apply(complete("x"));

    assertEquals(RunState.Status.COMPLETED, run.state().status());
  }

  private static void catchesTheNamedErrorOrAny() {
    Node named = catching("b", "a", "estoque");
    Node any = exception("g", "a");
    Graph drawn = guarded(node("a", NodeKind.AUTOMATED_TASK), any, named);
    RunDriver matching = RunDriver.started(drawn);
    RunDriver other = RunDriver.started(drawn);

    matching.apply(failure(STOCK_CODE));
    other.apply(failure(CREDIT_CODE));

    assertEquals(List.of("r-b"), matching.refs());
    assertEquals(List.of("r-g"), other.refs());
  }

  private static void carriesTheErrorOfTheCalledProcessToTheCallActivity() {
    Graph inner = graph(List.of(node("is", NodeKind.START), task("t1")),
        List.of(link("is", "t1")));
    Node call = subprocess("sp", inner).with(NodeField.CALLED,
        new CalledProcess("p-pay", "Pagamento", 3));
    RunDriver caller = RunDriver.startedWithChildRuns(
        guarded(call, catching("b", "sp", "estoque")),
        new ScriptedExpressions());
    RunDriver callee = RunDriver.started(RunGraphs
        .plan(guarded(node("a", NodeKind.AUTOMATED_TASK)))
        .asCalled(CaughtByCaller.around(caller.plan(), "sp")));

    callee.apply(failure(STOCK_CODE));
    RunEffect.ErrorPropagated raised = callee
        .effect(RunEffect.ErrorPropagated.class);
    caller.apply(new RunEvent.ChildFinished("sp",
        caller.state().tokens().get(0).id(), Map.of(), new RunError(
            raised.errorCode(), raised.errorName(), raised.values())));

    assertEquals(List.of("r-b"), caller.refs());
  }
}
