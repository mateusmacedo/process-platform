package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.choose;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class InterpreterSubprocessTest {

  private static final CalledProcess CALLED = new CalledProcess("process-2",
      "Pagamento", 1);

  @Test
  void entersTheSubprocessWithTheInputsComputedOutside() {
    RunDriver run = RunDriver.started(orderAndPayment())
        .apply(complete("Pedido", Map.of("v", "1500")));

    assertEquals(new RunEffect.SubprocessEntered("pay", "pay",
        Map.of("valor", 1500.0)),
        run.effect(RunEffect.SubprocessEntered.class));
    assertEquals(List.of("pay", "pay/Cobrança"), run.refs());
    assertEquals(RunToken.State.SCOPE, run.state().tokens().get(0).state());
  }

  @Test
  void leavesTheSubprocessWithTheOutputsComputedInside() {
    RunDriver run = RunDriver.started(orderAndPayment())
        .apply(complete("Pedido", Map.of("v", "1500")))
        .apply(complete("pay/Cobrança", Map.of("c", "Aprovado")));

    assertEquals(new RunEffect.SubprocessFinished("pay", "pay",
        Map.of("situacao", "Aprovado", "recebido", 1500.0)),
        run.effect(RunEffect.SubprocessFinished.class));
    RunStepData data = run.state().data().get("pay");
    assertEquals(Map.of("valor", 1500.0), data.inputs());
    assertEquals(List.of("after"), run.refs());
  }

  @Test
  void inputsAndOutputsThatCannotBeComputedBecomeProblemsOfTheNode() {
    Node payment = subprocess("pay", around(task("it")))
        .with(NodeField.DATA_INPUTS,
            List.of(new DataMapping("i1", "valor", "etapas.nada.valor")))
        .with(NodeField.DATA_OUTPUTS,
            List.of(new DataMapping("o1", "total", "entrada.total")));

    RunDriver run = RunDriver.started(around(payment));
    assertEquals(new RunEffect.NodeProblem("pay", "pay",
        RunRules.INPUTS_NOT_EVALUATED, "Entradas não calculadas. valor: "
            + "O dado etapas.nada.valor não existe."),
        run.effect(RunEffect.NodeProblem.class));

    run.apply(complete("pay/it"));
    assertEquals(new RunEffect.NodeProblem("pay", "pay",
        RunRules.OUTPUTS_NOT_EVALUATED, "Saídas não calculadas. total: "
            + "O dado entrada.total não existe."),
        run.effect(RunEffect.NodeProblem.class));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void aMappingNeedsTextNumberOrTrueOrFalse() {
    Node payment = subprocess("pay", around(task("it")))
        .with(NodeField.DATA_INPUTS,
            List.of(new DataMapping("i1", "parcelas", "three"),
                new DataMapping("i2", "itens", "list"),
                new DataMapping("i3", "taxa", "infinite")));
    ScriptedExpressions rules = new ScriptedExpressions()
        .returning("three", 3).returning("list", List.of(1))
        .returning("infinite", Double.NaN);

    RunDriver run = RunDriver.started(around(payment), rules);

    assertEquals(Map.of("parcelas", 3.0),
        run.effect(RunEffect.SubprocessEntered.class).inputs());
    assertEquals("Entradas não calculadas. itens: "
        + RunExpressions.NOT_A_VALUE + " taxa: " + RunExpressions.NOT_A_VALUE,
        run.effect(RunEffect.NodeProblem.class).message());
  }

  @Test
  void aSubprocessWithoutStartIsASimpleTask() {
    Node payment = subprocess("pay", graph(List.of(task("it")), List.of()));

    RunDriver run = RunDriver.started(around(payment));

    assertEquals(List.of("pay"), run.refs());
    run.apply(complete("pay"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void anEndInsideTheSubprocessEndsOnlyItsPath() {
    Node inner = node("ie", NodeKind.END).with(NodeField.OUTCOME,
        "cancelled");
    Graph canvas = graph(List.of(node("is", NodeKind.START), inner),
        List.of(link("is", "ie")));

    RunDriver run = RunDriver.started(around(subprocess("pay", canvas)));

    assertEquals(new RunEffect.PathEnded("pay/ie", "ie",
        new RunStep.Outcome("cancelled", "Cancelado")),
        run.effect(RunEffect.PathEnded.class));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void anExceptionOnTheRunningSubprocessClosesItsInsideToo() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START),
            subprocess("pay", around(task("it"))), exception("x", "pay"),
            task("handle"), end("e")),
        List.of(link("s", "pay"), link("pay", "e"), link("x", "handle"),
            link("handle", "e")));
    RunDriver run = RunDriver.started(drawing);

    run.apply(raise("pay", "x"));

    assertEquals(List.of("handle"), run.refs());
    RunEffect.ExceptionRaised raised = run
        .effect(RunEffect.ExceptionRaised.class);
    assertTrue(raised.interrupting());
    assertEquals("x", raised.exceptionName());
  }

  @Test
  void entersAgainWithoutTheDataOfThePreviousPass() {
    Node inner = withFields(task("it"), RunGraphs.field("f", "text"));
    Node back = gateway("d", NodeKind.DECISION, branch("again", null),
        branch("done", null));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), subprocess("pay", around(inner)),
            back, end("e")),
        List.of(link("s", "pay"), link("pay", "d"), link("d", "again", "pay"),
            link("d", "done", "e")));
    RunDriver run = RunDriver.started(drawing)
        .apply(complete("pay/it", Map.of("f", "primeira")));
    assertTrue(run.state().data().containsKey("pay/it"));

    run.apply(choose("d", "again"));

    assertFalse(run.state().data().containsKey("pay/it"));
    assertEquals(List.of("pay", "pay/it"), run.refs());
  }

  @Test
  void usesThePublishedVersionWhenTheNodeHasNoCopy() {
    Node call = node("pay", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        CALLED);
    PublishedGraphs published = PublishedGraphs
        .of(Map.of(CALLED.ref(), around(task("it"))));

    RunLevel plan = RunLevel.of(around(call), published,
        Semantics.CURRENT);
    InterpreterResult result = new Interpreter(new ScriptedExpressions())
        .start(plan);

    RunState state = assertInstanceOf(InterpreterResult.Accepted.class,
        result).state();
    assertEquals("pay/it", state.tokens().get(1).ref());
  }

  @Test
  void aVersionThatCallsItselfStopsAtTheDepthLimit() {
    Node call = node("pay", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        CALLED);
    PublishedGraphs published = PublishedGraphs
        .of(Map.of(CALLED.ref(), around(call)));

    RunLevel plan = RunLevel.of(around(call), published,
        Semantics.CURRENT);
    InterpreterResult result = new Interpreter(new ScriptedExpressions())
        .start(plan);

    RunState state = assertInstanceOf(InterpreterResult.Accepted.class,
        result).state();
    RunToken deepest = state.tokens().get(state.tokens().size() - 1);
    assertEquals("pay/pay/pay/pay/pay/pay", deepest.ref());
    assertEquals(RunToken.State.PENDING, deepest.state());
  }

  @Test
  void aCallToAVersionThatCannotBeReadIsASimpleTask() {
    Node call = node("pay", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        CALLED);

    RunDriver run = RunDriver.started(around(call));

    assertEquals(List.of("pay"), run.refs());
  }

  /**
   * Pedido com o valor, o subprocesso de pagamento (entrada {@code valor},
   * saídas {@code situacao} e {@code recebido}) e uma tarefa depois dele.
   */
  private static Graph orderAndPayment() {
    Node order = withFields(task("Pedido"),
        RunGraphs.field("v", "number").withKey("valor"));
    Node charge = withFields(task("Cobrança"),
        RunGraphs.choice("c", "Aprovado", "Negado").withKey("situacao"));
    Node payment = subprocess("pay", around(charge))
        .with(NodeField.DATA_INPUTS,
            List.of(new DataMapping("i1", "valor", "etapas.pedido.valor")))
        .with(NodeField.DATA_OUTPUTS,
            List.of(new DataMapping("o1", "situacao",
                "etapas.cobranca.situacao"),
                new DataMapping("o2", "recebido", "entrada.valor")));
    return graph(
        List.of(node("s", NodeKind.START), order, payment, task("after"),
            end("e")),
        List.of(link("s", "Pedido"), link("Pedido", "pay"),
            link("pay", "after"), link("after", "e")));
  }
}
