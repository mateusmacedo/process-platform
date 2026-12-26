package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.domain.model.RunGraphs.choice;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.required;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.CandidateLookup;
import dev.processplatform.process.graph.domain.model.CandidateLookups;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunOpenSteps;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepCandidates;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.TaskBrief;
import dev.processplatform.process.graph.domain.model.TaskBriefs;
import dev.processplatform.process.graph.domain.model.TaskData;

final class HumanTaskCases {

  private HumanTaskCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("07:07-140",
            "A tarefa humana especifica o responsável e os campos da tela",
            HumanTaskCases::describesTheAssigneeAndTheScreen),
        new ConformanceCase("07:07-239",
            "Ao ativar, a etapa leva o responsável: uma pessoa ou um papel",
            HumanTaskCases::handsTheOpenStepToTheAssignee),
        new ConformanceCase("09:09-101",
            "Ao abrir, a tarefa humana leva os dados do escopo dela",
            HumanTaskCases::carriesTheDataInScopeWhenItOpens),
        new ConformanceCase("07:07-154",
            "A prioridade da tarefa sai da expressão do desenho",
            HumanTaskCases::takesThePriorityFromTheDrawing),
        new ConformanceCase("09:09-101",
            "A tarefa da versão de semântica anterior abre sem os dados",
            HumanTaskCases::anEarlierVersionOpensWithoutTheData),
        new ConformanceCase("07:07-239",
            "Com dois candidatos, a etapa abre para a pessoa e para o grupo",
            HumanTaskCases::handsTheOpenStepToEveryCandidate),
        new ConformanceCase("07:07-239",
            "Sem candidato que sirva, a etapa abre para ninguém",
            HumanTaskCases::opensToNobodyWithoutACandidateThatServes),
        new ConformanceCase("07:07-239",
            "A versão de semântica anterior abre sem os candidatos",
            HumanTaskCases::anEarlierVersionOpensWithoutTheCandidates),
        new ConformanceCase("07:07-055",
            "A expressão do desenho diz quem recebe a tarefa",
            HumanTaskCases::theExpressionSaysWhoReceivesTheTask),
        new ConformanceCase("07:07-056",
            "O resultado que não diz ninguém deixa o candidato vazio",
            HumanTaskCases::aResultThatSaysNobodyIsAnEmptyCandidate),
        new ConformanceCase("07:07-049",
            "Duas expressões dão vários candidatos",
            HumanTaskCases::twoExpressionsGiveManyCandidates));
  }

  private static void handsTheOpenStepToEveryCandidate() {
    RunOpenStep open = openedStep(humanTaskOf(new Candidate("person", "p-1"),
        new Candidate("group", "g-1")));

    assertEquals(new StepCandidates(
        List.of(new StepCandidate(StepCandidate.Kind.PERSON, "p-1"),
            new StepCandidate(StepCandidate.Kind.GROUP, "g-1"))),
        open.candidates());
    assertNull(open.assignee());
  }

  private static void opensToNobodyWithoutACandidateThatServes() {
    StepCandidates nobody = new StepCandidates(List.of());

    assertEquals(nobody, openedStep(humanTaskOf()).candidates());
    assertEquals(nobody,
        openedStep(humanTaskOf(new Candidate("group", " "))).candidates());
    assertNull(openedStep(node("h", NodeKind.HUMAN_TASK)).candidates());
  }

  private static void anEarlierVersionOpensWithoutTheCandidates() {
    RunLevel plan = RunLevel.of(
        chain(humanTaskOf(new Candidate("group", "g-1"))
            .with(NodeField.ASSIGNEE, new Assignee("role", "r-1"))),
        PublishedGraphs.none(), new Semantics(3));

    RunOpenStep open = openedStep(RunDriver.started(plan));

    assertNull(open.candidates());
    assertEquals(new StepAssignee(StepAssignee.Kind.ROLE, "r-1"),
        open.assignee());
  }

  private static void theExpressionSaysWhoReceivesTheTask() {
    assertEquals(List.of(List.of("Compras")),
        valuesOf(calculated("Compras")));
  }

  private static void aResultThatSaysNobodyIsAnEmptyCandidate() {
    assertEquals(List.of(List.of()), valuesOf(calculated(12.0)));
  }

  private static void twoExpressionsGiveManyCandidates() {
    assertEquals(List.of(List.of("Compras"), List.of("Ana", "Bia")),
        valuesOf(calculated("Compras"), calculated(List.of("Ana", "Bia"))));
  }

  /** O que uma expressão de candidato dá, com o nome dela no desenho. */
  private record Calculated(Candidate candidate, Object result) {
  }

  private static Calculated calculated(Object result) {
    return new Calculated(new Candidate("group", null, "quem é " + result,
        null), result);
  }

  private static List<List<String>> valuesOf(Calculated... candidates) {
    ScriptedExpressions expressions = new ScriptedExpressions();
    for (Calculated one : candidates) {
      expressions.returning(one.candidate().expression(), one.result());
    }
    Node human = humanTaskOf(Stream.of(candidates)
        .map(Calculated::candidate).toArray(Candidate[]::new));
    RunDriver run = RunDriver.started(chain(human));
    return CandidateLookups
        .of(run.plan(), run.state(),
            RunOpenSteps.of(run.plan(), run.state(), expressions).get(0),
            "p-1", expressions)
        .stream()
        .map(CandidateLookup::values).toList();
  }

  private static Node humanTaskOf(Candidate... candidates) {
    return node("h", NodeKind.HUMAN_TASK).with(NodeField.CANDIDATES,
        List.of(candidates));
  }

  private static void describesTheAssigneeAndTheScreen() {
    Node human = withFields(humanTask(new Assignee("role", "r-finance")),
        choice("parecer", "aprovar", "devolver"), required("nota", "text"));

    RunOpenStep open = openedStep(human);

    assertEquals(new StepAssignee(StepAssignee.Kind.ROLE, "r-finance"),
        open.assignee());
    assertEquals(List.of("choice", "text"),
        open.fields().stream().map(StepField::type).toList());
    assertEquals(List.of(false, true),
        open.fields().stream().map(StepField::required).toList());
  }

  private static void handsTheOpenStepToTheAssignee() {
    RunOpenStep toPerson = openedStep(
        humanTask(new Assignee("person", "p-1")));
    RunOpenStep toRole = openedStep(humanTask(new Assignee("role", "r-1")));

    assertEquals(new StepAssignee(StepAssignee.Kind.PERSON, "p-1"),
        toPerson.assignee());
    assertEquals(new StepAssignee(StepAssignee.Kind.ROLE, "r-1"),
        toRole.assignee());
  }

  private static void carriesTheDataInScopeWhenItOpens() {
    TaskBrief brief = briefOf(afterTheOrder(Semantics.CURRENT))
        .orElseThrow();

    assertEquals(List.of(new TaskData.Step("pedido", "pedido",
        List.of(new TaskData.Field("valor", "Campo valor", "number", null,
            List.of(), 1500.0)))),
        brief.data().steps());
  }

  private static void takesThePriorityFromTheDrawing() {
    TaskBrief brief = briefOf(afterTheOrder(Semantics.CURRENT))
        .orElseThrow();

    assertEquals(1, brief.presentation().priority());
  }

  private static void anEarlierVersionOpensWithoutTheData() {
    assertEquals(Optional.empty(), briefOf(afterTheOrder(new Semantics(3))));
  }

  /** A tarefa humana aberta depois do pedido de 1.500. */
  private static RunDriver afterTheOrder(Semantics semantics) {
    Node order = withFields(task("pedido"), field("valor", "number"));
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.PRIORITY,
        "urgente");
    RunLevel plan = RunLevel.of(chain(order, human), PublishedGraphs.none(),
        semantics);
    return RunDriver.started(plan)
        .apply(RunDriver.complete("pedido", Map.of("valor", 1500)));
  }

  private static Optional<TaskBrief> briefOf(RunDriver run) {
    return TaskBriefs.of(run.plan(), run.state(), "h",
        new ScriptedExpressions().returning("urgente", 1.0));
  }

  private static Node humanTask(Assignee assignee) {
    return node("h", NodeKind.HUMAN_TASK).with(NodeField.ASSIGNEE, assignee);
  }

  private static RunOpenStep openedStep(Node human) {
    return openedStep(RunDriver.started(chain(human)));
  }

  private static RunOpenStep openedStep(RunDriver run) {
    return RunOpenSteps
        .of(run.plan(), run.state(), new ScriptedExpressions()).get(0);
  }
}
