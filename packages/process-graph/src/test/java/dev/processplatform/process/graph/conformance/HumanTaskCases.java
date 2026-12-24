package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.domain.model.RunGraphs.choice;
import static dev.processplatform.process.graph.domain.model.RunGraphs.required;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunOpenSteps;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.process.graph.domain.model.StepField;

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
            HumanTaskCases::handsTheOpenStepToTheAssignee));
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

  private static Node humanTask(Assignee assignee) {
    return node("h", NodeKind.HUMAN_TASK).with(NodeField.ASSIGNEE, assignee);
  }

  private static RunOpenStep openedStep(Node human) {
    RunDriver run = RunDriver.started(chain(human));
    return RunOpenSteps
        .of(run.plan(), run.state(), new ScriptedExpressions()).get(0);
  }
}
