package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.list;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestActivities.EMAIL_SEND;
import static dev.processplatform.process.graph.domain.model.TestActivities.HTTP_REQUEST;
import static dev.processplatform.process.graph.domain.model.TestActivities.block;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

class ActivityBlocksTest {

  private static final Semantics SECOND = new Semantics(2);

  @Test
  void aBlockRunsTheActivityFromTheThirdSemanticsOnWhenItHasOne() {
    Node blank = node("r", NodeKind.AUTOMATED_TASK)
        .with(NodeField.ACTIVITY_TYPE, " ");
    Node task = node("t", NodeKind.TASK).with(NodeField.ACTIVITY_TYPE,
        "http.request.v1");

    assertTrue(ActivityBlocks.runsActivity(request("r"), Semantics.CURRENT));
    assertTrue(ActivityBlocks.runsActivity(
        block("m", NodeKind.SEND_MESSAGE, EMAIL_SEND, "c"),
        Semantics.CURRENT));
    assertFalse(ActivityBlocks.runsActivity(request("r"), SECOND));
    assertFalse(ActivityBlocks.runsActivity(blank, Semantics.CURRENT));
    assertFalse(ActivityBlocks.runsActivity(task, Semantics.CURRENT));
  }

  @Test
  void readsTheActivityWrittenInTheBlock() {
    assertEquals(Optional.of(HTTP_REQUEST.ref()),
        ActivityBlocks.activityOf(request("r")));
    assertEquals(Optional.empty(), ActivityBlocks.activityOf(
        node("r", NodeKind.AUTOMATED_TASK)));
  }

  @Test
  void theResultOfTheBlockThatRunsTheActivityIsItsOutput() {
    Node stale = withFields(request("r"), field("protocolo", "text"));

    assertEquals(Optional.of(HTTP_REQUEST.resultFields()),
        ActivityBlocks.activityResult(stale, Semantics.CURRENT,
            Declarations.empty(), TestActivities.catalog()));
    assertEquals(Optional.of(List.of()), ActivityBlocks.activityResult(stale,
        Semantics.CURRENT, Declarations.empty(), ActivityTypes.none()));
    assertEquals(Optional.empty(), ActivityBlocks.activityResult(stale,
        SECOND, Declarations.empty(), TestActivities.catalog()));
  }

  @Test
  void theResultOfTheGuidedActivityIsTheOutputOfItsOperation() {
    Node guided = ContractGraphs.reserving("r");

    List<StepField> fields = ActivityBlocks.activityResult(guided,
        Semantics.CURRENT, ContractGraphs.declarations(),
        ContractGraphs.catalog()).orElseThrow();

    assertEquals(List.of("reserva", "validade"),
        fields.stream().map(StepField::key).toList());
    assertEquals(Optional.of(List.of()),
        ActivityBlocks.activityResult(guided, Semantics.CURRENT,
            Declarations.empty(), ContractGraphs.catalog()));
  }

  @Test
  void theFollowingStepsReadTheOutputOfTheActivityByItsNames() {
    Node stale = withFields(request("r"), field("protocolo", "text"))
        .with(NodeField.KEY, "registrar");
    Node message = block("m", NodeKind.SEND_MESSAGE, EMAIL_SEND, "c-mail");
    Graph drawing = graph(List.of(stale, message), List.of());

    List<OfferedStep> current = OfferedStep.of(drawing, Semantics.CURRENT,
        TestActivities.catalog());
    List<OfferedStep> drawn = OfferedStep.of(drawing);

    assertEquals(List.of("status", "body"), current.get(0).data());
    assertEquals("registrar", current.get(0).key());
    assertEquals(List.of("messageId"), current.get(1).data());
    assertEquals(List.of("campo_protocolo"), drawn.get(0).data());
    assertEquals(drawn, OfferedStep.of(drawing, SECOND,
        TestActivities.catalog()));
  }

  @Test
  void theOutputOfAnActivityHasNoListForTheForEach() {
    Node stale = withFields(request("r"), list("itens", "text"));

    assertEquals(List.of(),
        OfferedStep.listKeys(stale, Semantics.CURRENT, Declarations.empty(),
            TestActivities.catalog()));
    assertEquals(List.of("campo_itens"), OfferedStep.listKeys(stale, SECOND,
        Declarations.empty(), TestActivities.catalog()));
  }

  @Test
  void theFollowingStepsReadInsideTheAnswerOfTheOperation() {
    ListField flags = new ListField("avisos", "Avisos", false,
        new ListField.SimpleItem(ActivityField.Type.BOOLEAN, List.of()));
    Declarations declared = ContractGraphs.withReserveOutput(
        ContractGraphs.declarations(), ContractGraphs.text("reserva", true),
        StructureGraphs.customer(), StructureGraphs.items(),
        StructureGraphs.texts("etiquetas", "Etiquetas"), flags);
    Node guided = ContractGraphs.reserving("r");

    OfferedStep offered = OfferedStep
        .of(graph(List.of(guided), List.of()).withDeclarations(declared),
            Semantics.CURRENT, ContractGraphs.catalog())
        .getFirst();

    assertEquals(
        List.of("reserva", "cliente", "itens", "etiquetas", "avisos"),
        offered.data());
    assertEquals(List.of("reserva", "cliente", "itens", "etiquetas",
        "avisos"),
        offered.structure().stream().map(ItemField::name).toList());
    assertEquals(List.of("etiquetas"), OfferedStep.listKeys(guided,
        Semantics.CURRENT, declared, ContractGraphs.catalog()));
  }

  @Test
  void theCommonActivityOffersItsOutputWithoutAStructure() {
    OfferedStep offered = OfferedStep
        .of(graph(List.of(request("r")), List.of()), Semantics.CURRENT,
            TestActivities.catalog())
        .getFirst();

    assertEquals(List.of(), offered.structure());
  }

  @Test
  void theBlockKeepsTheExpressionOfEachInputField() {
    Node node = request("r");

    assertEquals(List.of(new DataMapping("in-0", "method", "\"POST\""),
        new DataMapping("in-2", "path", "\"/pedidos\"")),
        node.data().inputMappings());
    assertEquals(List.of(), node("x", NodeKind.AUTOMATED_TASK).data()
        .inputMappings());
  }
}
