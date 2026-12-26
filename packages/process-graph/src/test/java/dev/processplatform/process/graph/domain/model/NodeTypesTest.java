package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class NodeTypesTest {

  @Test
  void listsTheTwentyFiveKindsInTheOrderOfTheEditorLibrary() {
    List<String> order = new ArrayList<>();
    for (NodeType type : NodeTypes.all()) {
      order.add(type.kind().value());
    }

    assertEquals(List.of("start", "wait-event", "throw-event", "timer",
        "exception", "end", "task", "human-task", "approval",
        "automated-task", "script-task", "send-message", "receive-task",
        "subprocess", "decision", "event-gateway", "merge", "inclusive-split",
        "inclusive-join", "parallel-split", "parallel-join", "loop",
        "for-each", "annotation", "data-object"), order);
  }

  @Test
  void theStartAndTheEventGatewayLeaveByEveryLinkOfTheirSingleOutput() {
    assertEquals(List.of(NodeKind.START, NodeKind.EVENT_GATEWAY),
        NodeTypes.all().stream().filter(NodeType::leavesByEveryLink)
            .map(NodeType::kind).toList());
  }

  @Test
  void theEventOfTheStartIsOptional() {
    for (NodeField field : List.of(NodeField.EVENT_DEFINITIONS,
        NodeField.EVENT_DEFINITION_REFS, NodeField.EVENT_OUTPUTS)) {
      assertEquals(Requirement.OPTIONAL, requirementOf(NodeKind.START, field),
          field.jsonName());
    }
    assertEquals(
        List.of(EventDefinition.Type.SIGNAL, EventDefinition.Type.MESSAGE,
            EventDefinition.Type.TIMER),
        NodeTypes.of(NodeKind.START).eventDefinitionTypes());
  }

  @Test
  void describesInputLimitAndOutputModeAsTheEditor() {
    assertType(NodeKind.START, InputLimit.NONE, OutputMode.SINGLE);
    assertType(NodeKind.APPROVAL, InputLimit.ONE, OutputMode.VERDICTS);
    assertType(NodeKind.WAIT_EVENT, InputLimit.ONE, OutputMode.EVENTS);
    assertType(NodeKind.DECISION, InputLimit.ONE, OutputMode.BRANCHES);
    assertType(NodeKind.EVENT_GATEWAY, InputLimit.MANY, OutputMode.SINGLE);
    assertType(NodeKind.MERGE, InputLimit.MANY, OutputMode.SINGLE);
    assertType(NodeKind.LOOP, InputLimit.MANY, OutputMode.PASSES);
    assertType(NodeKind.FOR_EACH, InputLimit.ONE, OutputMode.SINGLE);
    assertType(NodeKind.EXCEPTION, InputLimit.NONE, OutputMode.SINGLE);
    assertType(NodeKind.END, InputLimit.MANY, OutputMode.NONE);
    assertType(NodeKind.ANNOTATION, InputLimit.NONE, OutputMode.NONE);
    assertType(NodeKind.DATA_OBJECT, InputLimit.NONE, OutputMode.NONE);
  }

  @Test
  void listsTheConfigurationFieldsOfEachKindInThePanelOrder() {
    NodeType approval = NodeTypes.of(NodeKind.APPROVAL);

    assertEquals(List.of(NodeField.DESCRIPTION, NodeField.KEY,
        NodeField.ROLE, NodeField.ASSIGNEE, NodeField.INSTRUCTIONS,
        NodeField.DUE_IN, NodeField.ON_EXPIRY, NodeField.EXPIRY_ASSIGNEE,
        NodeField.MILESTONE, NodeField.FIELDS, NodeField.COMPENSATION,
        NodeField.COMPENSATION_ASSIGNEE, NodeField.SUBJECT,
        NodeField.PRIORITY, NodeField.CANDIDATES, NodeField.REPETITION),
        fieldsOf(approval));
    assertEquals(Requirement.CONDITIONAL, requirementOf(NodeKind.HUMAN_TASK,
        NodeField.EXPIRY_ASSIGNEE));
    assertEquals(List.of("expired-path", "open-incident", "reassign"),
        NodeField.ON_EXPIRY.options());
    assertEquals(Requirement.EXPECTED, approval.fields().get(2)
        .requirement());
    assertEquals(Requirement.OPTIONAL, requirementOf(NodeKind.HUMAN_TASK,
        NodeField.ASSIGNEE));
    assertEquals(List.of(), fieldsOf(NodeTypes.of(NodeKind.ANNOTATION)));
    assertEquals(
        List.of(NodeField.DESCRIPTION, NodeField.COLLECTION,
            NodeField.ITEM_REF),
        fieldsOf(NodeTypes.of(NodeKind.DATA_OBJECT)));
  }

  @Test
  void onlyTheAttendedKindsTakeTheSubjectThePriorityAndTheCandidates() {
    List<NodeKind> kinds = NodeTypes.all().stream()
        .filter(type -> fieldsOf(type).contains(NodeField.SUBJECT))
        .map(NodeType::kind).toList();
    List<NodeField> human = fieldsOf(NodeTypes.of(NodeKind.HUMAN_TASK));

    assertEquals(List.of(NodeKind.HUMAN_TASK, NodeKind.APPROVAL), kinds);
    assertEquals(kinds, NodeTypes.all().stream()
        .filter(type -> type.uses(NodeField.CANDIDATES)).map(NodeType::kind)
        .toList());
    assertEquals(
        List.of(NodeField.SUBJECT, NodeField.PRIORITY, NodeField.CANDIDATES,
            NodeField.REPETITION),
        human.subList(human.size() - 4, human.size()));
    assertEquals(Requirement.OPTIONAL, requirementOf(NodeKind.HUMAN_TASK,
        NodeField.PRIORITY));
    assertEquals(Requirement.OPTIONAL, requirementOf(NodeKind.HUMAN_TASK,
        NodeField.CANDIDATES));
  }

  @Test
  void onlyTheAttendedKindsRepeat() {
    List<NodeKind> kinds = NodeTypes.all().stream()
        .filter(type -> type.uses(NodeField.REPETITION)).map(NodeType::kind)
        .toList();

    assertEquals(List.of(NodeKind.HUMAN_TASK, NodeKind.APPROVAL), kinds);
    assertEquals(Requirement.OPTIONAL, requirementOf(NodeKind.APPROVAL,
        NodeField.REPETITION));
  }

  @Test
  void activityBlocksKeepTheActivityTheConnectionAndTheInput() {
    assertEquals(List.of(NodeField.DESCRIPTION, NodeField.KEY,
        NodeField.OPERATION_REF, NodeField.ACTIVITY_TYPE,
        NodeField.CONNECTION_ID, NodeField.INPUT_MAPPINGS, NodeField.SYSTEM,
        NodeField.OPERATION, NodeField.INPUTS, NodeField.OUTPUTS,
        NodeField.MILESTONE, NodeField.FIELDS, NodeField.COMPENSATION,
        NodeField.COMPENSATION_ASSIGNEE),
        fieldsOf(NodeTypes.of(NodeKind.AUTOMATED_TASK)));
    assertEquals(List.of(NodeField.DESCRIPTION, NodeField.KEY,
        NodeField.MESSAGE_REF, NodeField.OPERATION_REF,
        NodeField.ACTIVITY_TYPE, NodeField.CONNECTION_ID,
        NodeField.INPUT_MAPPINGS, NodeField.RECIPIENT, NodeField.CHANNEL,
        NodeField.CONTENT, NodeField.MILESTONE, NodeField.FIELDS,
        NodeField.COMPENSATION, NodeField.COMPENSATION_ASSIGNEE),
        fieldsOf(NodeTypes.of(NodeKind.SEND_MESSAGE)));
    for (NodeField field : List.of(NodeField.ACTIVITY_TYPE,
        NodeField.CONNECTION_ID)) {
      assertEquals(Requirement.REQUIRED,
          requirementOf(NodeKind.AUTOMATED_TASK, field));
      assertEquals(Requirement.CONDITIONAL,
          requirementOf(NodeKind.SEND_MESSAGE, field));
    }
    for (NodeKind kind : List.of(NodeKind.AUTOMATED_TASK,
        NodeKind.SEND_MESSAGE)) {
      assertEquals(Requirement.CONDITIONAL,
          requirementOf(kind, NodeField.INPUT_MAPPINGS));
    }
    assertFalse(NodeTypes.of(NodeKind.TASK).uses(NodeField.ACTIVITY_TYPE));
  }

  @Test
  void theScriptAsksForTheFormatTheScriptAndTheResults() {
    NodeType script = NodeTypes.of(NodeKind.SCRIPT_TASK);

    assertEquals(List.of(NodeField.DESCRIPTION, NodeField.KEY,
        NodeField.SCRIPT_FORMAT, NodeField.SCRIPT, NodeField.FIELDS,
        NodeField.MILESTONE), fieldsOf(script));
    assertType(NodeKind.SCRIPT_TASK, InputLimit.ONE, OutputMode.SINGLE);
    for (NodeField field : List.of(NodeField.SCRIPT_FORMAT,
        NodeField.SCRIPT, NodeField.FIELDS)) {
      assertEquals(Requirement.REQUIRED,
          requirementOf(NodeKind.SCRIPT_TASK, field));
    }
    assertTrue(script.acceptsExceptions());
  }

  @Test
  void theMessageTasksReferTheMessageAndTheReceivedDataMayStayOut() {
    NodeType receive = NodeTypes.of(NodeKind.RECEIVE_TASK);

    assertEquals(List.of(NodeField.DESCRIPTION, NodeField.MESSAGE_REF,
        NodeField.OPERATION_REF, NodeField.OUTPUT_KEY, NodeField.MILESTONE),
        fieldsOf(receive));
    assertType(NodeKind.RECEIVE_TASK, InputLimit.ONE, OutputMode.SINGLE);
    assertEquals(Requirement.REQUIRED,
        requirementOf(NodeKind.RECEIVE_TASK, NodeField.MESSAGE_REF));
    assertEquals(Requirement.OPTIONAL,
        requirementOf(NodeKind.RECEIVE_TASK, NodeField.OUTPUT_KEY));
    assertEquals(Requirement.CONDITIONAL,
        requirementOf(NodeKind.SEND_MESSAGE, NodeField.MESSAGE_REF));
    assertFalse(receive.hasDataKey());
  }

  @Test
  void everyActivityAndOnlyAnActivityAcceptsBoundaryEvents() {
    for (NodeType type : NodeTypes.all()) {
      assertEquals(type.category() == NodeCategory.ACTIVITIES,
          type.acceptsExceptions(), type.kind().value());
    }
  }

  @Test
  void onlyWhatWaitsAcceptsTheTimerDefinition() {
    assertEquals(
        List.of(NodeKind.START, NodeKind.WAIT_EVENT, NodeKind.TIMER,
            NodeKind.EXCEPTION),
        kindsWith(EventDefinition.Type.TIMER));
    assertEquals(List.of(EventDefinition.Type.ERROR,
        EventDefinition.Type.ESCALATION, EventDefinition.Type.SIGNAL,
        EventDefinition.Type.MESSAGE, EventDefinition.Type.TIMER),
        NodeTypes.of(NodeKind.EXCEPTION).eventDefinitionTypes());
    assertEquals(List.of(EventDefinition.Type.TIMER),
        NodeTypes.of(NodeKind.TIMER).eventDefinitionTypes());
  }

  @Test
  void onlyTheEndAcceptsTheTerminateDefinition() {
    assertEquals(List.of(NodeKind.END),
        kindsWith(EventDefinition.Type.TERMINATE));
  }

  @Test
  void theTimeOfTheTimerBlockComesFromItOrFromADefinition() {
    for (NodeField field : List.of(NodeField.EVENT_DEFINITIONS,
        NodeField.EVENT_DEFINITION_REFS)) {
      assertEquals(Requirement.OPTIONAL,
          requirementOf(NodeKind.TIMER, field));
    }
    assertEquals(Requirement.CONDITIONAL,
        requirementOf(NodeKind.TIMER, NodeField.DURATION));
  }

  private static List<NodeKind> kindsWith(EventDefinition.Type definition) {
    return NodeTypes.all().stream().filter(
        type -> type.eventDefinitionTypes().contains(definition))
        .map(NodeType::kind).toList();
  }

  @Test
  void theOperationIsOptionalWhereverItMayBeChosen() {
    for (NodeKind kind : List.of(NodeKind.AUTOMATED_TASK,
        NodeKind.SEND_MESSAGE, NodeKind.RECEIVE_TASK)) {
      assertEquals(Requirement.OPTIONAL,
          requirementOf(kind, NodeField.OPERATION_REF), kind.value());
    }
    assertEquals(FieldType.OPERATION_REFERENCE,
        NodeField.OPERATION_REF.type());
    assertFalse(NodeTypes.of(NodeKind.TASK).uses(NodeField.OPERATION_REF));
  }

  @Test
  void theEventsAcceptMessageDefinitionsInEachPosition() {
    for (NodeKind kind : List.of(NodeKind.START, NodeKind.END,
        NodeKind.THROW_EVENT, NodeKind.WAIT_EVENT, NodeKind.EXCEPTION)) {
      assertTrue(NodeTypes.of(kind).eventDefinitionTypes()
          .contains(EventDefinition.Type.MESSAGE), kind.value());
    }
    assertEquals(List.of(),
        NodeTypes.of(NodeKind.RECEIVE_TASK).eventDefinitionTypes());
  }

  @Test
  void activityBlocksDoNotAskForTheSystemTheRecipientOrTheChannel() {
    assertEquals(Requirement.OPTIONAL,
        requirementOf(NodeKind.AUTOMATED_TASK, NodeField.SYSTEM));
    assertEquals(Requirement.OPTIONAL,
        requirementOf(NodeKind.SEND_MESSAGE, NodeField.RECIPIENT));
    assertEquals(Requirement.OPTIONAL,
        requirementOf(NodeKind.SEND_MESSAGE, NodeField.CHANNEL));
  }

  @Test
  void marksRequiredAndConditionalFields() {
    assertEquals(Requirement.REQUIRED, requirementOf(NodeKind.DECISION,
        NodeField.BRANCHES));
    assertEquals(Requirement.REQUIRED, requirementOf(NodeKind.PARALLEL_JOIN,
        NodeField.PAIR_ID));
    assertEquals(Requirement.CONDITIONAL, requirementOf(NodeKind.TIMER,
        NodeField.UNTIL));
    assertEquals(Requirement.CONDITIONAL, requirementOf(NodeKind.END,
        NodeField.OUTCOME_LABEL));
    assertEquals(Requirement.OPTIONAL, requirementOf(NodeKind.SUBPROCESS,
        NodeField.CALLED));
    assertEquals(Requirement.OPTIONAL, requirementOf(NodeKind.SUBPROCESS,
        NodeField.CANCEL_PROPAGATION));
    assertEquals(Requirement.REQUIRED, requirementOf(NodeKind.LOOP,
        NodeField.MAX_PASSES));
    assertEquals(Requirement.REQUIRED, requirementOf(NodeKind.FOR_EACH,
        NodeField.SOURCE));
    assertEquals(Requirement.REQUIRED, requirementOf(NodeKind.FOR_EACH,
        NodeField.MAX_CONCURRENCY));
    assertEquals(Requirement.OPTIONAL, requirementOf(NodeKind.FOR_EACH,
        NodeField.FIELDS));
  }

  @Test
  void tellsWhichKindsHaveKeysStepFieldsAndBranches() {
    assertTrue(NodeTypes.of(NodeKind.WAIT_EVENT).hasDataKey());
    assertFalse(NodeTypes.of(NodeKind.TIMER).hasDataKey());
    assertTrue(NodeTypes.of(NodeKind.SEND_MESSAGE).hasStepFields());
    assertFalse(NodeTypes.of(NodeKind.SUBPROCESS).hasStepFields());
    assertTrue(NodeTypes.of(NodeKind.INCLUSIVE_SPLIT).hasBranches());
    assertTrue(NodeTypes.of(NodeKind.INCLUSIVE_JOIN).gathers());
    assertFalse(NodeTypes.of(NodeKind.END).gathers());
  }

  @Test
  void pairsEachJoinWithItsSplit() {
    assertEquals(Optional.of(NodeKind.PARALLEL_SPLIT),
        NodeTypes.of(NodeKind.PARALLEL_JOIN).pairedSplit());
    assertEquals(Optional.of(NodeKind.INCLUSIVE_SPLIT),
        NodeTypes.of(NodeKind.INCLUSIVE_JOIN).pairedSplit());
    assertEquals(Optional.empty(), NodeTypes.of(NodeKind.MERGE)
        .pairedSplit());
  }

  @Test
  void catalogsTheFixedOutputPorts() {
    NodeType wait = NodeTypes.of(NodeKind.WAIT_EVENT);

    assertEquals(List.of(Ports.RECEIVED, Ports.EXPIRED),
        wait.outputPorts().stream().map(PortSpec::id).toList());
    assertEquals(NodeField.DEADLINE, wait.outputPorts().get(1).presentWith());
    assertNull(wait.outputPorts().get(0).presentWith());
    assertEquals(List.of(), NodeTypes.of(NodeKind.DECISION).outputPorts());
    assertEquals(PortMeaning.EXCEPTION, NodeTypes.of(NodeKind.EXCEPTION)
        .outputPorts().get(0).meaning());
    assertEquals(3, NodeTypes.of(NodeKind.APPROVAL).outputPorts().size());
    assertEquals(List.of(Ports.NEXT, Ports.EXHAUSTED), NodeTypes
        .of(NodeKind.LOOP).outputPorts().stream().map(PortSpec::id).toList());
    assertEquals(13, NodeTypes.VERSION);
  }

  @Test
  void catalogsTheSideOfAMessageFlowOfEachKind() {
    assertEquals(List.of("task", "human-task", "approval", "automated-task",
        "script-task", "send-message", "receive-task", "subprocess",
        "for-each"),
        kindsOn(MessageFlowSide.BOTH));
    assertEquals(List.of("start", "wait-event", "exception"),
        kindsOn(MessageFlowSide.TARGET));
    assertEquals(List.of("throw-event", "end"),
        kindsOn(MessageFlowSide.SOURCE));
    assertEquals(List.of("timer", "decision", "event-gateway", "merge",
        "inclusive-split", "inclusive-join", "parallel-split", "parallel-join",
        "loop", "annotation", "data-object"), kindsOn(MessageFlowSide.NONE));
  }

  @Test
  void tellsTheSidesAMessageFlowMayUse() {
    assertTrue(MessageFlowSide.BOTH.allowsSource());
    assertTrue(MessageFlowSide.BOTH.allowsTarget());
    assertTrue(MessageFlowSide.SOURCE.allowsSource());
    assertFalse(MessageFlowSide.SOURCE.allowsTarget());
    assertFalse(MessageFlowSide.TARGET.allowsSource());
    assertTrue(MessageFlowSide.TARGET.allowsTarget());
    assertFalse(MessageFlowSide.NONE.allowsSource());
    assertFalse(MessageFlowSide.NONE.allowsTarget());
    assertEquals(List.of("none", "source", "target", "both"),
        Arrays.stream(MessageFlowSide.values()).map(MessageFlowSide::value)
            .toList());
  }

  /** Um artefato ou um gateway novo entra na recusa sem mudar a regra. */
  @Test
  void noArtifactOrGatewayMayBeOnAMessageFlow() {
    NodeType artifact = NodeTypes.of(NodeKind.ANNOTATION);
    NodeType gateway = NodeTypes.of(NodeKind.DECISION);

    assertThrows(IllegalArgumentException.class,
        () -> artifact.onMessageFlow(MessageFlowSide.TARGET));
    assertThrows(IllegalArgumentException.class,
        () -> gateway.onMessageFlow(MessageFlowSide.SOURCE));
    assertEquals(artifact, artifact.onMessageFlow(MessageFlowSide.NONE));
  }

  private static List<String> kindsOn(MessageFlowSide side) {
    return NodeTypes.all().stream()
        .filter(type -> type.messageFlowSide() == side)
        .map(type -> type.kind().value()).toList();
  }

  @Test
  void catalogsTheExpiredOutputOfTheAttendedKindsWithTheDueIn() {
    NodeType human = NodeTypes.of(NodeKind.HUMAN_TASK);
    NodeType approval = NodeTypes.of(NodeKind.APPROVAL);

    assertEquals(List.of(Ports.SINGLE_OUTPUT, Ports.EXPIRED),
        human.outputPorts().stream().map(PortSpec::id).toList());
    assertEquals(new PortSpec(Ports.EXPIRED, PortMeaning.EXPIRED,
        "Prazo expirado", NodeField.DUE_IN), human.outputPorts().get(1));
    assertEquals(List.of(Ports.APPROVED, Ports.REJECTED, Ports.EXPIRED),
        approval.outputPorts().stream().map(PortSpec::id).toList());
    assertEquals(NodeField.DUE_IN, approval.outputPorts().get(2)
        .presentWith());
  }

  @Test
  void givesTheRealOutputsOfEachNodeInTheScreenOrder() {
    Node decision = node("d", NodeKind.DECISION).with(NodeField.BRANCHES,
        TestGraphs.branches("a", "b"));
    Node parallel = node("p", NodeKind.PARALLEL_SPLIT)
        .with(NodeField.BRANCHES, TestGraphs.branches("x"));

    assertEquals(List.of(new OutputPort("a", PortMeaning.CONDITION, "Ramo a"),
        new OutputPort("b", PortMeaning.CONDITION, "Ramo b")),
        Ports.outputsOf(decision));
    assertEquals(PortMeaning.PARALLEL, Ports.outputsOf(parallel).get(0)
        .meaning());
    assertEquals(List.of(Ports.APPROVED, Ports.REJECTED),
        Ports.outputIdsOf(node("ap", NodeKind.APPROVAL)));
    assertEquals(List.of(), Ports.outputsOf(node("e", NodeKind.END)));
    assertEquals(List.of(new OutputPort("out", PortMeaning.NEXT, null)),
        Ports.outputsOf(node("t", NodeKind.TASK)));
    assertEquals(List.of(new OutputPort(Ports.NEXT, PortMeaning.NEXT,
        "Repetir"),
        new OutputPort(Ports.EXHAUSTED, PortMeaning.EXHAUSTED,
            "Limite atingido")),
        Ports.outputsOf(node("l", NodeKind.LOOP)));
  }

  @Test
  void waitOffersTheExpiredOutputOnlyWithADeadline() {
    Node wait = node("w", NodeKind.WAIT_EVENT);

    assertEquals(List.of(Ports.RECEIVED), Ports.outputIdsOf(wait));
    assertEquals(List.of(Ports.RECEIVED, Ports.EXPIRED), Ports.outputIdsOf(
        wait.with(NodeField.DEADLINE, new Duration(1, "hours"))));
  }

  @Test
  void attendedStepsOfferTheExpiredOutputOnlyWithADueIn() {
    Node human = node("h", NodeKind.HUMAN_TASK);
    Node approval = node("ap", NodeKind.APPROVAL);
    Duration dueIn = new Duration(8, "hours");

    assertEquals(List.of(Ports.SINGLE_OUTPUT), Ports.outputIdsOf(human));
    assertEquals(List.of(new OutputPort("out", PortMeaning.NEXT, null),
        new OutputPort(Ports.EXPIRED, PortMeaning.EXPIRED, "Prazo expirado")),
        Ports.outputsOf(human.with(NodeField.DUE_IN, dueIn)));
    assertEquals(List.of(Ports.APPROVED, Ports.REJECTED, Ports.EXPIRED),
        Ports.outputIdsOf(approval.with(NodeField.DUE_IN, dueIn)));
    assertEquals(List.of(Ports.SINGLE_OUTPUT), Ports.outputIdsOf(
        node("t", NodeKind.TASK).with(NodeField.DUE_IN, dueIn)));
  }

  @Test
  void namesTheExceptionOutputByItsTrigger() {
    Node exception = node("x", NodeKind.EXCEPTION);

    assertEquals("Erro técnico", Ports.outputsOf(exception).get(0).label());
    assertEquals("Tempo esgotado", Ports.outputsOf(exception
        .with(NodeField.EXCEPTION_TRIGGER, "timeout")).get(0).label());
    assertNull(Ports.outputsOf(exception
        .with(NodeField.EXCEPTION_TRIGGER, "other")).get(0).label());
  }

  private static void assertType(NodeKind kind, InputLimit input,
      OutputMode output) {
    NodeType type = NodeTypes.of(kind);
    assertEquals(input, type.input(), kind.value());
    assertEquals(output, type.output(), kind.value());
  }

  private static List<NodeField> fieldsOf(NodeType type) {
    return type.fields().stream().map(FieldSpec::field).toList();
  }

  private static Requirement requirementOf(NodeKind kind, NodeField field) {
    for (FieldSpec spec : NodeTypes.of(kind).fields()) {
      if (spec.field() == field) {
        return spec.requirement();
      }
    }
    return null;
  }
}
