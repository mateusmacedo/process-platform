package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perCandidate;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perItem;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.CandidateLookup.Problem;
import dev.processplatform.process.graph.domain.model.StepCandidate.Kind;

class CandidateLookupsTest {

  private static final String STARTER = "execucao.iniciadaPor";
  private static final String BUYER = "etapas.pedido.campo_comprador";
  private static final String BOTH = "os dois";
  private static final String SUPPLIERS = "os fornecedores";
  private static final Node ORDER = withFields(task("pedido"),
      field("comprador", "text"));

  private final ScriptedExpressions expressions = new ScriptedExpressions();

  private static Candidate calculated(String kind, String expression) {
    return new Candidate(kind, null, expression, null);
  }

  private static RunDriver openedTo(Semantics semantics,
      Candidate... candidates) {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.CANDIDATES,
        List.of(candidates));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), ORDER, human, end("e")),
        List.of(link("s", "pedido"), link("pedido", "h"), link("h", "e")));
    return RunDriver
        .started(
            RunLevel.of(drawing, PublishedGraphs.none(), semantics))
        .apply(RunDriver.complete("pedido",
            Map.of("comprador", " ana@casa.com ")));
  }

  private List<CandidateLookup> lookups(RunDriver run, String startedBy) {
    return lookups(run, startedBy, 0);
  }

  private List<CandidateLookup> lookups(RunDriver run, String startedBy,
      int position) {
    return CandidateLookups.of(run.plan(), run.state(),
        RunOpenSteps.of(run.plan(), run.state(), expressions).get(position),
        startedBy, expressions);
  }

  private CandidateLookup only(Candidate candidate) {
    List<CandidateLookup> found = lookups(
        openedTo(Semantics.CURRENT, candidate), "p-1");
    assertEquals(1, found.size());
    return found.get(0);
  }

  @Test
  void theFixedCandidatesGoWithTheirIdsAndTheCardWithNone() {
    List<CandidateLookup> found = lookups(openedTo(Semantics.CURRENT,
        new Candidate("group", "g-1"), new Candidate("card-assignee", null)),
        "p-1");

    assertEquals(List.of(
        new CandidateLookup(new StepCandidate(Kind.GROUP, "g-1"),
            List.of("g-1"), null, null),
        new CandidateLookup(StepCandidate.CARD_ASSIGNEE, List.of(), null,
            null)),
        found);
  }

  @Test
  void theExpressionSaysOneOrManyWithoutSpacesNorRepetition() {
    expressions.returning(BOTH, List.of("Ana ", "Bia", "Ana"));

    assertEquals(List.of("ana@casa.com"),
        only(calculated("person", BUYER)).values());
    assertEquals(List.of("Ana", "Bia"),
        only(calculated("role", BOTH)).values());
  }

  @Test
  void theUnitOfWhoStartedTheRunGoesWithTheCandidate() {
    Candidate manager = new Candidate("position", "Gestor", null, STARTER);

    CandidateLookup found = only(manager);

    assertEquals(List.of("Gestor"), found.values());
    assertEquals("p-1", found.sameUnitAs());
    assertNull(found.problem());
  }

  @Test
  void theRunThatNobodyStartedHasNoStarter() {
    List<CandidateLookup> found = lookups(openedTo(Semantics.CURRENT,
        new Candidate("position", "Gestor", null, STARTER)), null);

    assertProblem(Problem.EXPRESSION_FAILED, found.get(0));
  }

  @Test
  void theOpenStepOutsideTheDrawingIsRefusedByName() {
    RunDriver run = openedTo(Semantics.CURRENT, new Candidate("group", "g-1"));
    RunState state = run.state();
    RunOpenStep open = RunOpenSteps.of(run.plan(), state, expressions).get(0);
    RunLevel otherDrawing = RunLevel.empty(Semantics.CURRENT);

    IllegalStateException refused = assertThrows(IllegalStateException.class,
        () -> CandidateLookups.of(otherDrawing, state, open, "p-1",
            expressions));

    assertTrue(refused.getMessage().endsWith(": h"));
  }

  static List<Object> resultsThatDoNotServe() {
    return List.of(3.0, " ", List.of(), List.of("Ana", " "),
        List.of("Ana", 2.0), "a".repeat(CandidateLookup.MAX_VALUE_LENGTH + 1));
  }

  @ParameterizedTest
  @MethodSource("resultsThatDoNotServe")
  void aResultThatIsNotAReferenceSaysNobody(Object result) {
    expressions.returning(BOTH, result);

    assertProblem(Problem.INVALID_RESULT, only(calculated("group", BOTH)));
    assertProblem(Problem.INVALID_RESULT,
        only(new Candidate("group", "g-1", null, BOTH)));
  }

  @Test
  void theUnitTakesOnePersonAndNotAList() {
    expressions.returning(BOTH, List.of("Ana"));

    assertProblem(Problem.INVALID_RESULT,
        only(new Candidate("group", "g-1", null, BOTH)));
  }

  @Test
  void theFirstTwentyValuesGoAndTheCutShows() {
    List<String> many = IntStream.rangeClosed(1, 21)
        .mapToObj(index -> "Grupo " + index).toList();
    expressions.returning(BOTH, many);

    CandidateLookup found = only(calculated("group", BOTH));

    assertEquals(many.subList(0, 20), found.values());
    assertEquals(Problem.OVER_LIMIT, found.problem());
  }

  @Test
  void theStepWithoutCandidatesAndTheEarlierVersionAskNothing() {
    RunDriver earlier = openedTo(new Semantics(3),
        calculated("person", BUYER));

    assertEquals(List.of(), lookups(earlier, "p-1"));
    assertEquals(List.of(), lookups(
        RunDriver.started(around(node("h", NodeKind.HUMAN_TASK))), "p-1"));
  }

  @Test
  void eachInstanceAsksAboutTheItemItReceived() {
    expressions.returning(SUPPLIERS, List.of("ana@casa.com", "bia@casa.com"));
    Node quote = repeated(
        node("h", NodeKind.HUMAN_TASK).with(NodeField.CANDIDATES,
            List.of(calculated("person", "repeticao.item"))),
        perItem(PARALLEL, SUPPLIERS));

    RunDriver run = RunDriver.started(around(quote), expressions);

    assertEquals(List.of("ana@casa.com"),
        lookups(run, "p-1", 0).get(0).values());
    assertEquals(List.of("bia@casa.com"),
        lookups(run, "p-1", 1).get(0).values());
  }

  @Test
  void theInstanceOfACandidateAsksOnlyAboutTheOneItOpensTo() {
    Node approval = repeated(
        node("h", NodeKind.APPROVAL).with(NodeField.CANDIDATES,
            List.of(new Candidate("person", "p-7"),
                new Candidate("person", "p-8"))),
        perCandidate(PARALLEL));

    List<CandidateLookup> second = lookups(
        RunDriver.started(around(approval), expressions), "p-1", 1);

    assertEquals(List.of(List.of("p-8")),
        second.stream().map(CandidateLookup::values).toList());
  }

  private static void assertProblem(Problem problem, CandidateLookup found) {
    assertEquals(problem, found.problem());
    assertEquals(List.of(), found.values());
    assertNull(found.sameUnitAs());
  }
}
