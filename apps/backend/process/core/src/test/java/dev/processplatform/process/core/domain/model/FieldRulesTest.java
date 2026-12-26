package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Schedule;
import dev.processplatform.process.graph.domain.model.StartGraphs;
import dev.processplatform.process.graph.domain.model.StepField;

class FieldRulesTest {

  @ParameterizedTest
  @CsvSource({"DUE_IN,dueIn,prazo de atendimento",
      "DEADLINE,deadline,prazo", "DURATION,duration,duração",
      "TIMEOUT,timeout,tempo limite"})
  void flagsADurationOutOfTheRule(NodeField field, String code,
      String label) {
    Node node = node("n", NodeKind.TASK).with(field, new Duration(0, "hours"));

    List<ValidationIssue> issues = FieldRules.formatIssues(node);

    ValidationIssue invalid = issue(issues, "invalid-" + code + ":n");
    assertEquals("n: " + label + " inválido.", invalid.message());
    assertEquals(code, invalid.field());
  }

  @ParameterizedTest
  @CsvSource({"group,g-1", "role,", "role,' '", "person,''",
      "card-assignee,p-1"})
  void flagsAnAssigneeOutOfTheThreeShapes(String kind, String id) {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.ASSIGNEE,
        new Assignee(kind, id));

    ValidationIssue invalid = issue(FieldRules.formatIssues(human),
        "invalid-assignee:h");

    assertEquals("h: responsável inválido.", invalid.message());
    assertEquals("assignee", invalid.field());
    assertEquals(Severity.ERROR, invalid.severity());
  }

  @ParameterizedTest
  @CsvSource({"HUMAN_TASK", "APPROVAL"})
  void asksTheReassignmentForItsAssignee(NodeKind kind) {
    Node reassigns = node("h", kind).with(NodeField.ON_EXPIRY, "reassign");

    ValidationIssue missing = issue(FieldRules.formatIssues(reassigns),
        "missing-expiry-assignee:h");

    assertEquals("h: indique o responsável da reatribuição.",
        missing.message());
    assertEquals("expiryAssignee", missing.field());
    assertEquals(Severity.ERROR, missing.severity());
    assertEquals(List.of(), FieldRules.formatIssues(reassigns.with(
        NodeField.EXPIRY_ASSIGNEE, new Assignee("card-assignee", null))));
  }

  @Test
  void flagsAnUnknownPolicyAndAnAssigneeOfTheReassignmentOutOfTheShapes() {
    Node human = node("h", NodeKind.HUMAN_TASK)
        .with(NodeField.ON_EXPIRY, "wait")
        .with(NodeField.EXPIRY_ASSIGNEE, new Assignee("role", " "));

    List<ValidationIssue> issues = FieldRules.formatIssues(human);

    assertEquals(List.of("invalid-on-expiry:h", "invalid-expiry-assignee:h"),
        keys(issues));
    assertEquals("h: política de vencimento inválida.",
        issues.get(0).message());
    assertEquals("onExpiry", issues.get(0).field());
    assertEquals("h: responsável na reatribuição inválido.",
        issues.get(1).message());
  }

  @Test
  void flagsAnUnknownCancelPropagationOfASubprocessOnly() {
    Node subprocess = node("sp", NodeKind.SUBPROCESS)
        .with(NodeField.CANCEL_PROPAGATION, "wait");
    Node task = node("t", NodeKind.TASK)
        .with(NodeField.CANCEL_PROPAGATION, "wait");

    List<ValidationIssue> issues = FieldRules.formatIssues(subprocess);

    assertEquals(List.of("invalid-cancel-propagation:sp"), keys(issues));
    assertEquals("sp: propagação do cancelamento inválida.",
        issues.get(0).message());
    assertEquals("cancelPropagation", issues.get(0).field());
    assertEquals(List.of(), FieldRules.formatIssues(task));
    assertEquals(List.of(), FieldRules.formatIssues(subprocess
        .with(NodeField.CANCEL_PROPAGATION, "let-finish")));
  }

  @ParameterizedTest
  @CsvSource({"HUMAN_TASK", "APPROVAL", "AUTOMATED_TASK", "SEND_MESSAGE"})
  void flagsAnUndoTooLongAndAnUndoerOutOfTheShapes(NodeKind kind) {
    Node step = node("h", kind)
        .with(NodeField.COMPENSATION, "a".repeat(501))
        .with(NodeField.COMPENSATION_ASSIGNEE, new Assignee("team", "t-1"));

    List<ValidationIssue> issues = FieldRules.formatIssues(step);

    assertEquals(List.of("compensation-too-long:h",
        "invalid-compensation-assignee:h"), keys(issues));
    assertEquals("h: o que desfazer passa de 500 caracteres.",
        issues.get(0).message());
    assertEquals("compensation", issues.get(0).field());
    assertEquals("h: responsável da compensação inválido.",
        issues.get(1).message());
    assertEquals("compensationAssignee", issues.get(1).field());
  }

  @Test
  void acceptsAnUndoUpToTheLimitAnUndoerWithoutTextAndIgnoresOtherKinds() {
    Node human = node("h", NodeKind.HUMAN_TASK)
        .with(NodeField.COMPENSATION, " " + "a".repeat(500) + " ")
        .with(NodeField.COMPENSATION_ASSIGNEE,
            new Assignee("card-assignee", null));
    Node undoerOnly = node("h", NodeKind.APPROVAL)
        .with(NodeField.COMPENSATION_ASSIGNEE, new Assignee("role", "r-1"));
    Node task = node("t", NodeKind.TASK)
        .with(NodeField.COMPENSATION, "a".repeat(501))
        .with(NodeField.COMPENSATION_ASSIGNEE, new Assignee("team", "t-1"));

    assertEquals(List.of(), FieldRules.formatIssues(human));
    assertEquals(List.of(), FieldRules.formatIssues(undoerOnly));
    assertEquals(List.of(), FieldRules.formatIssues(task));
  }

  @Test
  void acceptsThePoliciesThatDoNotReassignWithoutAssigneeAndIgnoresOtherKinds() {
    Node opens = node("h", NodeKind.APPROVAL).with(NodeField.ON_EXPIRY,
        "open-incident");
    Node task = node("t", NodeKind.TASK).with(NodeField.ON_EXPIRY, "wait");

    assertEquals(List.of(), FieldRules.formatIssues(opens));
    assertEquals(List.of(), FieldRules.formatIssues(opens
        .with(NodeField.ON_EXPIRY, "expired-path")));
    assertEquals(List.of(), FieldRules.formatIssues(task));
  }

  @Test
  void acceptsARoleAPersonAndTheCardAssignee() {
    Node human = node("h", NodeKind.HUMAN_TASK);

    assertEquals(List.of(), FieldRules.formatIssues(human));
    assertEquals(List.of(), FieldRules.formatIssues(human
        .with(NodeField.ASSIGNEE, new Assignee("role", "r-1"))));
    assertEquals(List.of(), FieldRules.formatIssues(human
        .with(NodeField.ASSIGNEE, new Assignee("person", "p-1"))));
    assertEquals(List.of(), FieldRules.formatIssues(human
        .with(NodeField.ASSIGNEE, new Assignee("card-assignee", null))));
  }

  @Test
  void asksAScheduledStartForACompleteSchedule() {
    Node start = node("s", NodeKind.START).with(NodeField.TRIGGER,
        "schedule");
    Node weekly = start.with(NodeField.SCHEDULE,
        new Schedule("weekly", "09:00", null, null, null, false));
    Node daily = start.with(NodeField.SCHEDULE,
        new Schedule("daily", "09:00", null, null, null, false));

    assertEquals(List.of("missing-schedule:s"),
        keys(FieldRules.formatIssues(start)));
    assertEquals("s: o agendamento está incompleto.",
        FieldRules.formatIssues(weekly).get(0).message());
    assertEquals(List.of(), FieldRules.formatIssues(daily));
  }

  @Test
  void asksAStartByMessageForTheMessage() {
    Node start = node("s", NodeKind.START).with(NodeField.TRIGGER, "message");

    assertEquals("s: indique a mensagem que inicia o processo.",
        FieldRules.formatIssues(start).get(0).message());
    assertEquals(List.of(), FieldRules.formatIssues(
        start.with(NodeField.TRIGGER_MESSAGE, "Pedido recebido")));
    assertEquals(List.of(), FieldRules.formatIssues(
        node("s", NodeKind.START).with(NodeField.TRIGGER, "manual")));
  }

  @Test
  void theOldTriggerAsksForNothingWhenTheStartWaitsForAnEvent() {
    Node start = StartGraphs.byMessage("s", "pedido")
        .with(NodeField.TRIGGER, "message");

    assertEquals(List.of(), FieldRules.formatIssues(start));
  }

  @Test
  void asksATimerUntilForARealDateAndTime() {
    Node timer = node("t", NodeKind.TIMER).with(NodeField.TIMER_MODE,
        "until");

    assertEquals("t: indique a data e o horário.",
        FieldRules.formatIssues(timer.with(NodeField.UNTIL,
            "2026-02-31T10:00")).get(0).message());
    assertEquals("t: indique a data e o horário.",
        FieldRules.formatIssues(timer.with(NodeField.UNTIL,
            "2026-12-08T10:00+19:00")).get(0).message());
    assertEquals(List.of(), FieldRules.formatIssues(
        timer.with(NodeField.UNTIL, "2026-12-08T10:00-03:00")));
  }

  @Test
  void warnsThatATimerDateWithoutTheOffsetCountsAsUtc() {
    Node timer = node("t", NodeKind.TIMER).with(NodeField.TIMER_MODE, "until")
        .with(NodeField.UNTIL, "2026-12-08T10:00");

    List<ValidationIssue> issues = FieldRules.formatIssues(timer);

    assertEquals(1, issues.size());
    ValidationIssue warning = issues.get(0);
    assertEquals("until-without-offset:t", warning.key());
    assertEquals(Severity.WARNING, warning.severity());
    assertEquals("until", warning.field());
    assertEquals("t: a data não tem o fuso e vale como horário UTC; abra o"
        + " rascunho e salve de novo para gravar o fuso.", warning.message());
  }

  @Test
  void asksATimerByDurationForTheDuration() {
    Node timer = node("t", NodeKind.TIMER);

    assertEquals("t: indique a duração da espera.",
        FieldRules.formatIssues(timer).get(0).message());
    assertEquals(List.of(), FieldRules.formatIssues(
        timer.with(NodeField.DURATION, new Duration(1, "hours"))));
  }

  @Test
  void asksAnExceptionByTimeoutForTheTimeLimit() {
    Node exception = node("x", NodeKind.EXCEPTION)
        .with(NodeField.EXCEPTION_TRIGGER, "timeout");

    assertEquals("x: indique o tempo limite.",
        FieldRules.formatIssues(exception).get(0).message());
    assertEquals(List.of(), FieldRules.formatIssues(
        exception.with(NodeField.TIMEOUT, new Duration(2, "days"))));
    assertEquals(List.of(), FieldRules.formatIssues(
        node("x", NodeKind.EXCEPTION)));
  }

  @Test
  void asksAnOtherOutcomeForItsName() {
    Node end = node("e", NodeKind.END).with(NodeField.OUTCOME, "other");

    assertEquals("e: dê um nome ao desfecho.",
        FieldRules.formatIssues(end).get(0).message());
    assertEquals(List.of(), FieldRules.formatIssues(
        end.with(NodeField.OUTCOME_LABEL, "Devolvido")));
  }

  @Test
  void asksBranchesForDistinctNames() {
    Node decision = node("d", NodeKind.DECISION).with(NodeField.BRANCHES,
        List.of(Branch.named("a", " "), Branch.named("b", "Sim"),
            Branch.named("c", " sim ")));

    List<ValidationIssue> issues = FieldRules.branchNameIssues(decision);

    assertEquals("d: há um ramo sem nome.",
        issue(issues, "unnamed-branch:d:a").message());
    assertEquals("d: há mais de um ramo chamado \"sim\".",
        issue(issues, "duplicate-branch:d:c").message());
    assertEquals(2, issues.size());
  }

  @Test
  void refusesAConditionOnTheDefaultBranch() {
    Node decision = node("d", NodeKind.DECISION)
        .with(NodeField.BRANCHES, List.of(Branch.named("a", "Alto")
            .withCondition("x"),
            Branch.named("b", "Baixo")
                .withCondition(" ")))
        .with(NodeField.DEFAULT_BRANCH_ID, "a");

    List<ValidationIssue> issues = FieldRules.branchNameIssues(decision);

    assertEquals(List.of("default-with-condition:d:a"), keys(issues));
    assertEquals("d: o caminho padrão \"Alto\" não pode ter condição.",
        issues.get(0).message());
    assertEquals(List.of(), FieldRules.branchNameIssues(
        decision.with(NodeField.DEFAULT_BRANCH_ID, "b")));
  }

  @Test
  void asksStepFieldsForDistinctNamesAndListOptions() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "", "text"),
            StepField.of("f2", "Nome", "text"),
            StepField.of("f3", " nome ", StepField.CHOICE)));

    List<ValidationIssue> issues = StepFieldRules.of(human);

    assertEquals("h: o campo 1 de \"Campos a preencher\" está sem nome.",
        issue(issues, "unnamed-field:f1:h").message());
    assertEquals("h: há mais de um campo chamado \"nome\".",
        issue(issues, "duplicate-field:f3:h").message());
    assertEquals("h: a lista \"nome\" não tem opções.",
        issue(issues, "field-without-options:f3:h").message());
    assertEquals("fields", issues.get(0).field());
  }

  @Test
  void asksAListForTheTypeOfItsItems() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "Itens", StepField.LIST),
            StepField.of("f2", "Datas", StepField.LIST)
                .withItemType("color"),
            StepField.of("f3", "Valores", StepField.LIST)
                .withItemType("number"),
            StepField.of("f4", "Nota", "text")));

    List<ValidationIssue> issues = StepFieldRules.of(human);

    assertEquals(List.of("invalid-list-item-type:f1:h",
        "invalid-list-item-type:f2:h"), keys(issues));
    assertEquals("h: a lista \"Itens\" precisa do tipo dos itens: texto,"
        + " número ou data.", issues.get(0).message());
    assertEquals("fields", issues.get(0).field());
  }

  @ParameterizedTest
  @CsvSource({"0", "101", "2.5", "-1"})
  void asksALoopForAWholeMaximumFromOneToAHundred(double maxPasses) {
    Node loop = node("l", NodeKind.LOOP).with(NodeField.MAX_PASSES,
        maxPasses);

    List<ValidationIssue> issues = FieldRules.formatIssues(loop);

    assertEquals(List.of("invalid-max-passes:l"), keys(issues));
    assertEquals("l: o máximo de passagens precisa ser um número inteiro de"
        + " 1 a 100.", issues.get(0).message());
    assertEquals("maxPasses", issues.get(0).field());
  }

  @ParameterizedTest
  @CsvSource({"0", "101", "1.5"})
  void asksAForEachForAWholeLimitFromOneToAHundred(double maxConcurrency) {
    Node each = node("fe", NodeKind.FOR_EACH)
        .with(NodeField.MAX_CONCURRENCY, maxConcurrency);

    List<ValidationIssue> issues = FieldRules.formatIssues(each);

    assertEquals(List.of("invalid-max-concurrency:fe"), keys(issues));
    assertEquals("fe: o número de itens ao mesmo tempo precisa ser um número"
        + " inteiro de 1 a 100.", issues.get(0).message());
    assertEquals("maxConcurrency", issues.get(0).field());
    assertEquals(List.of(), FieldRules.formatIssues(
        each.with(NodeField.MAX_CONCURRENCY, 100.0)));
  }

  @Test
  void asksALoopForTheMaximumItLacksAndAcceptsTheLimits() {
    Node loop = node("l", NodeKind.LOOP);

    assertEquals(List.of("invalid-max-passes:l"),
        keys(FieldRules.formatIssues(loop)));
    assertEquals(List.of(), FieldRules
        .formatIssues(loop.with(NodeField.MAX_PASSES, 1.0)));
    assertEquals(List.of(), FieldRules
        .formatIssues(loop.with(NodeField.MAX_PASSES, 100.0)));
  }

  @Test
  void refusesAListFieldInTheResultOfAForEach() {
    Node each = node("fe", NodeKind.FOR_EACH).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "Tags", StepField.LIST)
            .withItemType("text"), StepField.of("f2", "Nota", "number")));
    Node task = node("t", NodeKind.TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "Tags", StepField.LIST)
            .withItemType("text")));

    List<ValidationIssue> issues = StepFieldRules.of(each);

    assertEquals(List.of("for-each-list-field:f1:fe"), keys(issues));
    assertEquals("fe: o resultado de cada item não pode ser uma lista"
        + " (\"Tags\").", issues.get(0).message());
    assertEquals("fields", issues.get(0).field());
    assertEquals("f1", issues.get(0).itemId());
    assertEquals(List.of(), StepFieldRules.of(task));
  }

  @Test
  void ignoresStepFieldsOnKindsWithoutThem() {
    Node timer = node("t", NodeKind.TIMER).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "", "text")));

    assertEquals(List.of(), StepFieldRules.of(timer));
  }

  @Test
  void validatesTheFieldsOfEveryNodeInTheFlow() {
    Node timer = node("t", NodeKind.TIMER);
    Graph graph = graph(around(timer).nodes(), List.of(link("s", "t"),
        link("t", "e")));

    List<ValidationIssue> issues = new GraphValidator(new FakeExpressions())
        .validate(graph);

    assertEquals(List.of("missing-duration:t"), keys(issues));
  }
}
