package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.startedWithoutClocks;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * A borda que a pessoa registra na etapa (ADR 0060): a de erro e a de
 * escalação, com ou sem definição, na semântica em que o relógio dispara.
 */
class InterpreterPersonBoundariesTest {

  private static final String REASON = "Acabou no depósito";
  private static final String KEY = "ocorrencia";

  private static ActivityField text(String name) {
    return ActivityField.of(name, name, ActivityField.Type.TEXT, false);
  }

  private static ItemDeclaration item(String id, ActivityField... fields) {
    return new ItemDeclaration(id, ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(List.of(fields)), List.of(), Map.of());
  }

  private static Declarations declarations() {
    ActivityField numericCode = ActivityField.of("code", "Código",
        ActivityField.Type.NUMBER, false);
    return new Declarations(
        List.of(
            item("dados", text("code"), text("name"), text("message"),
                text("pedido")),
            item("numerico", numericCode)),
        List.of(ErrorGraphs.error("estoque", "SemEstoque", "NO_STOCK", "dados"),
            ErrorGraphs.error("numerico", "Numerico", "NO_NUMBER", "numerico"),
            ErrorGraphs.error("vazio", "SemEstrutura", null, null)),
        List.of(),
        List.of(
            EscalationGraphs.escalation("alcada", "Alcada", "LIMIT", "dados"),
            EscalationGraphs.escalation("numerica", "Numerica", "OVER",
                "numerico")));
  }

  private static Graph guarded(Node... boundaries) {
    return ErrorGraphs.guarded(task("t"), boundaries)
        .withDeclarations(declarations());
  }

  private static Node onError(String errorId) {
    return ErrorGraphs.catching("b", "t", errorId);
  }

  private static Node onEscalation(String escalationId) {
    return EscalationGraphs.catching("b", "t", escalationId);
  }

  private static RunEvent raiseWithReason() {
    return new RunEvent.Raise("t", null, "b", "  " + REASON + "  ");
  }

  private static List<String> offered(RunDriver run) {
    return RunOpenSteps.of(run.plan(), run.state(), new ScriptedExpressions())
        .get(0).exceptions().stream().map(RunStep.Boundary::id).toList();
  }

  private static Stream<Node> raisedByPerson() {
    return Stream.of(onError("estoque"), onError("vazio"), onError(null),
        onEscalation("alcada"), onEscalation(null),
        nonInterrupting(onEscalation("alcada")), exception("b", "t"),
        nonInterrupting(exception("b", "t")));
  }

  @ParameterizedTest
  @MethodSource("raisedByPerson")
  void aPersonRaisesTheErrorAndTheEscalation(Node boundary) {
    RunDriver run = RunDriver.started(guarded(boundary));

    assertEquals(List.of("b"), offered(run));

    run.apply(raiseWithReason());

    boolean interrupting = !Boolean.FALSE
        .equals(boundary.data().flag(NodeField.INTERRUPTING));
    assertEquals(interrupting ? List.of("r-b") : List.of("t", "r-b"),
        run.refs());
    assertEquals(
        new RunEffect.ExceptionRaised("t", "t", "b", "b", interrupting, REASON,
            RunEffect.ResolvedBy.PERSON),
        run.effect(RunEffect.ExceptionRaised.class));
  }

  private static Stream<Arguments> dataOfTheDeclaration() {
    return Stream.of(
        Arguments.of(onError("estoque"),
            Map.of("ocorrencia.code", "NO_STOCK", "ocorrencia.name",
                "SemEstoque", "ocorrencia.message", REASON)),
        Arguments.of(nonInterrupting(onEscalation("alcada")),
            Map.of("ocorrencia.code", "LIMIT", "ocorrencia.name", "Alcada",
                "ocorrencia.message", REASON)));
  }

  @ParameterizedTest
  @MethodSource("dataOfTheDeclaration")
  void theOutputsReceiveTheDeclarationAndTheReason(Node boundary,
      Map<String, Object> expected) {
    RunDriver run = RunDriver.started(guarded(capturing(boundary, KEY)));

    run.apply(raiseWithReason());

    assertEquals(expected, run.values("b"));
  }

  @Test
  void theReasonIsOptional() {
    RunDriver run = RunDriver
        .started(guarded(capturing(onError("estoque"), KEY)));

    run.apply(raise("t", "b"));

    assertEquals(Map.of("ocorrencia.code", "NO_STOCK", "ocorrencia.name",
        "SemEstoque"), run.values("b"));
    assertNull(run.effect(RunEffect.ExceptionRaised.class).note());
  }

  @Test
  void theBoundaryWithoutOutputsKeepsNoData() {
    RunDriver run = RunDriver.started(guarded(onError("estoque")));

    run.apply(raiseWithReason());

    assertFalse(run.state().data().containsKey("b"));
  }

  private static Stream<Arguments> mismatchedStructures() {
    return Stream.of(
        Arguments.of(onError("numerico"), "Dados do erro não capturados."),
        Arguments.of(onEscalation("numerica"),
            "Dados da escalação não capturados."));
  }

  @ParameterizedTest
  @MethodSource("mismatchedStructures")
  void theFieldOfAnotherTypeIsReportedAndThePathOpens(Node boundary,
      String title) {
    RunDriver run = RunDriver.started(guarded(capturing(boundary, KEY)));

    run.apply(raiseWithReason());

    RunEffect.NodeProblem problem = run.effect(RunEffect.NodeProblem.class);
    assertEquals("payload-not-captured", problem.code());
    assertEquals(title,
        problem.message().substring(0, title.length()));
    assertEquals(List.of("r-b"), run.refs());
  }

  private static Stream<Arguments> raisedOnlyByTheirTrigger() {
    return Stream.of(
        Arguments.of(
            SignalGraphs.guarded(task("t"),
                SignalGraphs.catching("b", "t", "parada")),
            RunRefusal.OCCURRENCE_ONLY),
        Arguments.of(
            MessageGraphs.guarded(task("t"),
                MessageGraphs.catching("b", "t", "cancelado")),
            RunRefusal.OCCURRENCE_ONLY),
        Arguments.of(guarded(BoundaryGraphs.after("b", "t", "PT1H")),
            RunRefusal.CLOCK_ONLY),
        Arguments.of(guarded(BoundaryGraphs.every("b", "t", "R/PT1H")),
            RunRefusal.CLOCK_ONLY));
  }

  @ParameterizedTest
  @MethodSource("raisedOnlyByTheirTrigger")
  void theOtherTriggersStayWithTheirOccurrence(Graph graph,
      RunRefusal refusal) {
    RunDriver run = RunDriver.started(graph);

    assertEquals(List.of(), offered(run));
    assertEquals(refusal, run.refuse(raise("t", "b")));
  }

  @Test
  void theSemanticsBeforeTheClocksDoesNotChange() {
    RunDriver escalated = startedWithoutClocks(guarded(onEscalation("alcada")));
    RunDriver generic = startedWithoutClocks(guarded(exception("b", "t")));

    assertEquals(List.of(), offered(escalated));
    assertEquals(RunRefusal.THROWN_ONLY, escalated.refuse(raise("t", "b")));
    assertEquals(List.of("b"), offered(generic));

    generic.apply(raiseWithReason());

    assertEquals(
        new RunEffect.ExceptionRaised("t", "t", "b", "b", true, REASON),
        generic.effect(RunEffect.ExceptionRaised.class));
  }

  @Test
  void aPersonRaisesTheErrorOfTheWholeSubprocess() {
    RunDriver run = RunDriver
        .started(ErrorGraphs.guarded(ErrorGraphs.failingSubprocess(),
            ErrorGraphs.catching("b", "sp", "estoque")));

    run.apply(raise("sp", "b"));

    assertEquals(List.of("r-b"), run.refs());
  }
}
