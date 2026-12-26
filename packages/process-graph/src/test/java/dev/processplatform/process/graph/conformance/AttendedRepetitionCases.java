package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.SEQUENTIAL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perCandidate;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perItem;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.until;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.RepetitionEnding;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunOpenSteps;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.StepCandidates;
import dev.processplatform.process.graph.domain.model.StepRepetition;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluation;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/** A tarefa humana e a aprovação que se repetem. */
final class AttendedRepetitionCases {

  private static final String QUOTE = "ct";
  private static final String VERDICT = "ap";
  private static final String AFTER = "after";
  private static final String PRICE = "preco";
  private static final String SUPPLIERS = "fornecedores";
  private static final String TWO_APPROVE = "dois aprovam";
  private static final String THREE = "3";
  private static final List<String> NAMES = List.of("a", "b", "c");

  private AttendedRepetitionCases() {
  }

  static void opensEveryInstanceInParallel() {
    RunDriver run = quoting(PARALLEL);

    assertEquals(List.of(1, 2, 3), openPositions(run));
    assertEquals(
        new RunEffect.RepetitionStarted(QUOTE, QUOTE,
            StepRepetition.Mode.PARALLEL, 3),
        run.effect(RunEffect.RepetitionStarted.class));
  }

  static void opensOneInstanceAtATimeInSequence() {
    RunDriver run = quoting(SEQUENTIAL);
    assertEquals(List.of(1), openPositions(run));

    run.apply(price(run, 0, "10"));
    assertEquals(List.of(2), openPositions(run));

    run.apply(price(run, 0, "20")).apply(price(run, 0, "30"));
    assertEquals(List.of(AFTER), run.refs());
    assertEquals(List.of("10", "20", "30"), run.values(QUOTE).get(PRICE));
  }

  static void writesEachAnswerInThePositionOfItsInstance() {
    RunDriver run = quoting(PARALLEL);

    run.apply(price(run, 2, "30")).apply(price(run, 0, "10"));
    assertEquals(List.of(QUOTE), run.refs());

    run.apply(price(run, 0, "20"));
    assertEquals(List.of(AFTER), run.refs());
    assertEquals(List.of("10", "20", "30"), run.values(QUOTE).get(PRICE));
  }

  static void opensOneInstancePerCandidateOnlyForThem() {
    Node approval = repeated(node(VERDICT, NodeKind.APPROVAL)
        .with(NodeField.CANDIDATES, List.of(new Candidate("person", "p-1"),
            new Candidate("person", "p-2"))),
        perCandidate(PARALLEL));

    List<StepCandidates> candidates = open(RunDriver.started(chain(approval)))
        .stream().map(RunOpenStep::candidates).toList();

    assertEquals(List.of(onlyThePerson("p-1"), onlyThePerson("p-2")),
        candidates);
  }

  static void theFirstAnswerIsEnough() {
    RunDriver run = approving(until(times(PARALLEL, THREE),
        "repeticao.concluidas"),
        new ScriptedExpressions()
            .returning(THREE, 3.0).returning("repeticao.concluidas", true));

    run.apply(verdict(run, 1, "approved"));

    assertEquals(List.of(AFTER), run.refs());
    assertEquals(Arrays.asList(null, "Aprovado", null),
        run.values(VERDICT).get("saida"));
    assertEquals(
        new RunEffect.RepetitionEnded(VERDICT, VERDICT,
            StepRepetition.Mode.PARALLEL, 3, 1, 2,
            RepetitionEnding.COMPLETION_CONDITION,
            List.of("token-1", "token-3")),
        run.effect(RunEffect.RepetitionEnded.class));
  }

  static void twoOutOfThreeApprove() {
    RunDriver run = approving(until(times(SEQUENTIAL, THREE), TWO_APPROVE),
        new ScriptedExpressions().returning(THREE, 3.0)
            .computing(TWO_APPROVE, AttendedRepetitionCases::twoApproved));

    run.apply(verdict(run, 0, "approved"));
    assertEquals(List.of(VERDICT), run.refs());

    run.apply(verdict(run, 0, "approved"));
    assertEquals(List.of(AFTER), run.refs());
    assertEquals(
        new RunEffect.RepetitionEnded(VERDICT, VERDICT,
            StepRepetition.Mode.SEQUENTIAL, 2, 2, 0,
            RepetitionEnding.COMPLETION_CONDITION, List.of()),
        run.effect(RunEffect.RepetitionEnded.class));
  }

  static void theEmptyListConcludesTheStepAtOnce() {
    RunDriver run = quoting(PARALLEL, List.of());

    assertEquals(List.of(AFTER), run.refs());
    assertEquals(Map.of(PRICE, List.of(), "parecer", List.of()),
        run.values(QUOTE));
    assertEquals(
        new RunEffect.RepetitionEnded(QUOTE, QUOTE,
            StepRepetition.Mode.PARALLEL, 0, 0, 0,
            RepetitionEnding.ALL_INSTANCES, List.of()),
        run.effect(RunEffect.RepetitionEnded.class));
  }

  static void theNumberOutOfTheRuleStopsTheStep() {
    for (Object wrong : List.of(2.5, -1.0, 101.0, "3")) {
      RunDriver run = approving(times(PARALLEL, THREE),
          new ScriptedExpressions().returning(THREE, wrong));

      assertEquals(RunToken.State.FAILED,
          run.state().tokens().get(0).state());
      assertEquals(
          new RunEffect.RepetitionStopped(VERDICT, VERDICT, "token-1",
              StepRepetition.Origin.COUNT,
              "A expressão precisa resultar em um número inteiro de 0 a "
                  + "100."),
          run.effect(RunEffect.RepetitionStopped.class));
    }
  }

  private static Evaluation twoApproved(Scope scope) {
    List<?> verdicts = (List<?>) scope.steps().get(VERDICT).get("saida");
    return new Evaluated(Collections.frequency(verdicts, "Aprovado") >= 2);
  }

  private static StepCandidates onlyThePerson(String id) {
    return StepCandidates.of(List.of(new Candidate("person", id)));
  }

  private static RunDriver quoting(String mode) {
    return quoting(mode, NAMES);
  }

  private static RunDriver quoting(String mode, List<String> suppliers) {
    Node quote = repeated(
        withFields(node(QUOTE, NodeKind.HUMAN_TASK),
            field(PRICE, "text").withKey(PRICE)),
        perItem(mode, SUPPLIERS));
    return RunDriver.started(chain(quote, task(AFTER)),
        new ScriptedExpressions().returning(SUPPLIERS, suppliers));
  }

  private static RunDriver approving(Repetition repetition,
      ScriptedExpressions rules) {
    Node approval = repeated(node(VERDICT, NodeKind.APPROVAL), repetition);
    return RunDriver.started(chain(approval, task(AFTER)), rules);
  }

  private static RunEvent price(RunDriver run, int open, String price) {
    RunToken token = run.state().tokens().get(open);
    return new RunEvent.Complete(token.ref(), token.id(),
        Map.of(PRICE, price), null);
  }

  private static RunEvent verdict(RunDriver run, int open, String exit) {
    RunToken token = run.state().tokens().get(open);
    return new RunEvent.Choose(token.ref(), token.id(), List.of(exit),
        Map.of(), null);
  }

  private static List<RunOpenStep> open(RunDriver run) {
    return RunOpenSteps.of(run.plan(), run.state(),
        new ScriptedExpressions());
  }

  private static List<Integer> openPositions(RunDriver run) {
    return open(run).stream().map(step -> step.repetition().loopCounter())
        .toList();
  }
}
