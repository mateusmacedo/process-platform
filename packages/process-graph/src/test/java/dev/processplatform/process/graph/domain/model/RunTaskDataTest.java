package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.ErrorGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.catching;
import static dev.processplatform.process.graph.domain.model.RunGraphs.plan;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

class RunTaskDataTest {

  private static final Node HUMAN = node("h", NodeKind.HUMAN_TASK);

  /** O nível da tarefa "h", com as outras etapas soltas ao lado dela. */
  private static RunLevel levelWith(Node... others) {
    List<Node> nodes = new ArrayList<>(List.of(others));
    nodes.add(node("s", NodeKind.START));
    nodes.add(HUMAN);
    return plan(graph(nodes, List.of())
        .withDeclarations(ErrorGraphs.declarations()));
  }

  private static RunState left(Map<String, RunStepData> data) {
    return new RunState(RunState.Status.RUNNING, List.of(), 1, List.of(),
        data, null, null);
  }

  private static RunStepData values(Map<String, Object> values) {
    return RunStepData.of(values, null, null);
  }

  private static Scope scopeOf(RunPlace place, RunState state) {
    return RunExpressions.scopeOf(place.level(), place.scope(),
        state.data());
  }

  private static TaskData dataOf(RunLevel level, String ref,
      RunState state) {
    RunPlace place = RunPlace.locate(level, ref);
    return RunTaskData.of(place, state, scopeOf(place, state));
  }

  private static List<TaskData.Field> fieldsOf(Node step,
      RunStepData left) {
    return dataOf(levelWith(step), "h", left(Map.of(step.id(), left)))
        .steps().get(0).fields();
  }

  @Test
  void namesEachFieldAsTheDrawingAndKeepsItsType() {
    Node order = withFields(task("p"),
        StepField.of("f1", "Valor", "number").withKey("valor"),
        StepField.of("f2", "Itens", "list").withItemType("date")
            .withKey("itens"),
        StepField.of("f3", "Urgente", "checkbox").withKey("urgente"));
    Map<String, Object> filled = new LinkedHashMap<>();
    filled.put("valor", 12.5);
    filled.put("itens", List.of("2026-12-25"));
    filled.put("urgente", true);

    assertEquals(List.of(
        TaskData.Field.plain("f1", "Valor", "number", 12.5),
        new TaskData.Field("f2", "Itens", "list", "date", List.of(),
            List.of("2026-12-25")),
        TaskData.Field.plain("f3", "Urgente", "checkbox", true)),
        fieldsOf(order, values(filled)));
  }

  @Test
  void showsTheExitAndTheNoteAsTheScreenOfTheRun() {
    RunStepData decided = RunStepData.of(Map.of(), "Aprovado", "De acordo");

    assertEquals(List.of(
        TaskData.Field.plain("saida", "Caminho seguido", "text", "Aprovado"),
        TaskData.Field.plain("parecer", "Parecer", "text", "De acordo")),
        fieldsOf(node("a", NodeKind.APPROVAL), decided));
    assertEquals("Observação",
        fieldsOf(task("t"), decided).get(1).label());
  }

  @Test
  void showsOnlyTheNameOfTheFile() {
    Node step = withFields(task("t"),
        StepField.of("f", "Contrato", StepField.FILE_TYPE)
            .withKey("contrato")
            .withFile(new FileRules(List.of("pdf"), 2000)));
    Map<String, Object> reference = new FileReference("f-1", "t-1",
        "contrato.pdf", "application/pdf", 1500).toValue();

    assertEquals(
        List.of(TaskData.Field.plain("f", "Contrato", "file",
            "contrato.pdf")),
        fieldsOf(step, values(Map.of("contrato", reference))));
  }

  @Test
  void theRowsOfTheGroupUseTheIdOfEachSubfield() {
    Node step = withFields(task("t"), GroupFields.partners());
    Map<String, Object> row = Map.of("nome", "Ana", "solto", 1.0);

    TaskData.Field group = fieldsOf(step,
        values(Map.of("socios", List.of(row)))).get(0);

    assertEquals("group", group.type());
    assertEquals(new TaskData.Subfield("s1", "Nome", "text"),
        group.fields().get(0));
    assertEquals(List.of(Map.of("s1", "Ana", "solto", 1.0)), group.value());
  }

  @Test
  void aGroupWithoutTheShapeOfRowsKeepsItsValue() {
    Node step = withFields(task("t"), GroupFields.partners());

    assertEquals("texto",
        fieldsOf(step, values(Map.of("socios", "texto"))).get(0).value());
    assertEquals(List.of("texto"),
        fieldsOf(step, values(Map.of("socios", List.of("texto")))).get(0)
            .value());
  }

  @Test
  void theResultOfAForEachKeepsTheItemWithoutValue() {
    Node each = withFields(node("fe", NodeKind.FOR_EACH),
        StepField.of("n", "Nota", "number").withKey("nota"));
    List<Object> results = Arrays.asList(10.0, null, 30.0);

    assertEquals(
        List.of(TaskData.Field.plain("n", "Nota", "number", results)),
        fieldsOf(each, values(Map.of("nota", results))));
  }

  @Test
  void keepsTheOrderInWhichTheStepsLeftTheData() {
    Map<String, RunStepData> data = new LinkedHashMap<>();
    data.put("b", values(Map.of("x", "1")));
    data.put("vazia", values(Map.of()));
    data.put("a", values(Map.of("x", "2")));

    TaskData shown = dataOf(levelWith(task("a"), task("vazia"), task("b")),
        "h", left(data));

    assertEquals(List.of("b", "a"),
        shown.steps().stream().map(TaskData.Step::step).toList());
  }

  @Test
  void showsTheCapturedPayloadWithTheTitlesOfItsStructure() {
    Node boundary = capturing(catching("b", "a", "estoque"), "falha");
    RunLevel level = levelWith(node("a", NodeKind.AUTOMATED_TASK), boundary);
    RunState state = left(Map.of("b",
        values(Map.of("falha.motivo", "sem saldo"))));

    assertEquals(List.of(new TaskData.Step("b", "b",
        List.of(TaskData.Field.plain("motivo", "Motivo", "text",
            "sem saldo")))),
        dataOf(level, "h", state).steps());
  }

  @Test
  void showsTheMessageThatATaskReceivedWithTheTitlesOfItsStructure() {
    Node receiving = MessageGraphs.receiving("r", "pedido", "pedido");
    RunLevel level = plan(MessageGraphs.sequence(receiving, HUMAN));
    RunState state = left(Map.of("r",
        values(Map.of("pedido.numero", 7.0))));

    TaskData.Step shown = dataOf(level, "h", state).steps().getFirst();

    assertEquals("r", shown.step());
    assertEquals(List.of("numero"),
        shown.fields().stream().map(TaskData.Field::id).toList());
    assertEquals("number", shown.fields().getFirst().type());
  }

  /** O que a tarefa mostra da mensagem recebida com a estrutura inteira. */
  private static List<TaskData.Field> receivedFields(ItemDeclaration item,
      Map<String, Object> received) {
    Node receiving = MessageGraphs.receiving("r", "pedido", "pedido");
    RunLevel level = plan(MessageGraphs.sequence(receiving, HUMAN)
        .withDeclarations(MessageGraphs.declaring(List.of(item),
            MessageGraphs.message("pedido", MessageGraphs.ORDER,
                item.id()))));
    Map<String, Object> left = new LinkedHashMap<>();
    received.forEach((name, value) -> left.put("pedido." + name, value));
    List<TaskData.Step> steps = dataOf(level, "h",
        left(Map.of("r", values(left)))).steps();
    return steps.isEmpty() ? List.of() : steps.getFirst().fields();
  }

  private static ItemDeclaration structured(ItemField... fields) {
    return new ItemDeclaration("item", ItemDeclaration.Kind.INFORMATION,
        false, new ItemDeclaration.Structure(List.of(fields)), List.of(),
        Map.of());
  }

  @Test
  void anObjectShowsAFieldForEachValueInsideIt() {
    assertEquals(List.of(
        TaskData.Field.plain("cliente.nome", "Cliente: Nome", "text", "Ana"),
        TaskData.Field.plain("cliente.endereco.cidade",
            "Cliente: Endereço: Cidade", "text", "Recife")),
        receivedFields(StructureGraphs.order(), Map.of("cliente",
            StructureGraphs.customerOf("Ana", "Recife"))));
    assertEquals(
        List.of(TaskData.Field.plain("cliente.nome", "Cliente: Nome", "text",
            "Ana")),
        receivedFields(StructureGraphs.order(),
            Map.of("cliente", Map.of("nome", "Ana"))));
  }

  @Test
  void aListOfObjectsShowsAsAGroupWithOneRowForEachItem() {
    TaskData.Field shown = receivedFields(StructureGraphs.order(),
        Map.of("itens", List.of(StructureGraphs.itemOf("caixa-c", 3.0),
            Map.of("sku", "caixa-d"))))
        .getFirst();

    assertEquals(new TaskData.Field("itens", "Itens", "group", null,
        List.of(new TaskData.Subfield("sku", "Código", "text"),
            new TaskData.Subfield("quantidade", "Quantidade", "number")),
        List.of(StructureGraphs.itemOf("caixa-c", 3.0),
            Map.of("sku", "caixa-d"))),
        shown);
  }

  @Test
  void aListInsideAnItemIsWrittenOutInItsCell() {
    ItemDeclaration item = structured(StructureGraphs.objects("lotes", "",
        StructureGraphs.object("origem", "Origem",
            StructureGraphs.text("cidade", "Cidade")),
        StructureGraphs.texts("etiquetas", "Etiquetas"),
        StructureGraphs.items()));

    TaskData.Field shown = receivedFields(item,
        Map.of("lotes", List.of(Map.of("origem", Map.of("cidade", "Recife"),
            "etiquetas", List.of("frágil", "urgente"), "itens",
            List.of(StructureGraphs.itemOf("caixa-c", 3.0),
                StructureGraphs.itemOf("caixa-d", 1.0))))))
        .getFirst();

    assertEquals("lotes", shown.label());
    assertEquals(
        List.of(new TaskData.Subfield("origem.cidade", "Origem: Cidade",
            "text"),
            new TaskData.Subfield("etiquetas", "Etiquetas", "text"),
            new TaskData.Subfield("itens", "Itens", "text")),
        shown.fields());
    assertEquals(List.of(Map.of("origem.cidade", "Recife", "etiquetas",
        "frágil, urgente", "itens", "Código: caixa-c, Quantidade: 3; "
            + "Código: caixa-d, Quantidade: 1")),
        shown.value());
  }

  @Test
  void aListOfSimpleValuesKeepsTheTypeATaskShows() {
    ItemDeclaration item = structured(
        listOf("precos", ActivityField.Type.NUMBER),
        listOf("prazos", ActivityField.Type.DATE),
        listOf("avisos", ActivityField.Type.BOOLEAN));
    Map<String, Object> received = new LinkedHashMap<>();
    received.put("precos", List.of(1.5));
    received.put("prazos", List.of("2026-12-26"));
    received.put("avisos", List.of(true, false));

    assertEquals(List.of(
        new TaskData.Field("precos", "precos", "list", "number", List.of(),
            List.of(1.5)),
        new TaskData.Field("prazos", "prazos", "list", "date", List.of(),
            List.of("2026-12-26")),
        new TaskData.Field("avisos", "avisos", "list", "text", List.of(),
            List.of("Sim", "Não"))),
        receivedFields(item, received));
  }

  private static ListField listOf(String name, ActivityField.Type type) {
    return new ListField(name, "", false,
        new ListField.SimpleItem(type, List.of()));
  }

  @Test
  void anObjectWithoutValuesAndAListWithoutColumnsShowNothing() {
    ItemDeclaration item = structured(StructureGraphs.customer(),
        StructureGraphs.objects("vazios", "Vazios"));

    assertEquals(List.of(), receivedFields(item, Map.of("cliente",
        Map.of(), "vazios", List.of(Map.of()))));
  }

  @Test
  void aBoundaryWithoutKeyGivesNothing() {
    Node boundary = catching("b", "a", "estoque");
    RunLevel level = levelWith(node("a", NodeKind.AUTOMATED_TASK), boundary);
    RunState state = left(Map.of("b", values(Map.of("motivo", "x"))));

    assertTrue(dataOf(level, "h", state).isEmpty());
  }

  @Test
  void insideASubprocessShowsItsInputsAndOnlyItsOwnSteps() {
    Node inner = subprocess("sp", around(HUMAN));
    RunLevel level = plan(around(inner));
    Map<String, Object> inputs = new LinkedHashMap<>();
    inputs.put("valor", 10.0);
    inputs.put("urgente", false);
    inputs.put("itens", List.of("a"));
    inputs.put("notas", List.of(1.0));
    inputs.put("cliente", "Ana");
    RunState state = left(Map.of("sp",
        new RunStepData(Map.of("fora", "x"), null, null, inputs)));

    TaskData shown = dataOf(level, "sp/h", state);

    assertEquals(List.of(), shown.steps());
    assertEquals(List.of(
        TaskData.Field.plain("valor", "valor", "number", 10.0),
        TaskData.Field.plain("urgente", "urgente", "checkbox", false),
        new TaskData.Field("itens", "itens", "list", "text", List.of(),
            List.of("a")),
        new TaskData.Field("notas", "notas", "list", "number", List.of(),
            List.of(1.0)),
        TaskData.Field.plain("cliente", "cliente", "text", "Ana")),
        shown.inputs());
    assertFalse(shown.isEmpty());
  }

  @Test
  void aSubprocessThatLeftNothingHasNoInputs() {
    RunLevel level = plan(around(subprocess("sp", around(HUMAN))));

    assertTrue(dataOf(level, "sp/h", left(Map.of())).isEmpty());
  }

  @Test
  void showsExactlyWhatTheScopeOfTheExpressionsOffers() {
    Node boundary = capturing(catching("b", "a", "estoque"), "falha");
    RunLevel level = levelWith(node("a", NodeKind.AUTOMATED_TASK), boundary,
        withFields(task("t"), StepField.of("f", "Valor", "number")
            .withKey("valor")),
        subprocess("sp", around(task("dentro"))));
    RunState state = left(Map.of(
        "t", RunStepData.of(Map.of("valor", 1.0), "Seguir", "ok"),
        "b", values(Map.of("falha.motivo", "m", "falha.valor", 2.0)),
        "sp", values(Map.of("total", 3.0)),
        "sp/dentro", values(Map.of("segredo", "não aparece"))));
    RunPlace place = RunPlace.locate(level, "h");

    Set<Object> offered = new HashSet<>();
    scopeOf(place, state).steps().values()
        .forEach(step -> offered.addAll(step.values()));
    Set<Object> shown = new HashSet<>();
    dataOf(level, "h", state).steps()
        .forEach(step -> step.fields()
            .forEach(field -> shown.add(field.value())));

    assertEquals(offered, shown);
  }

  @Test
  void aPartOfTheScopeWithoutAKnownStepGoesToTheEndByItsKey() {
    RunLevel level = levelWith(task("t"));
    RunPlace place = RunPlace.locate(level, "h");
    Scope scope = new Scope(Map.of("mensagem", Map.of("corpo", "olá")),
        Map.of());

    assertEquals(List.of(new TaskData.Step("mensagem", "mensagem",
        List.of(TaskData.Field.plain("corpo", "corpo", "text", "olá")))),
        RunTaskData.of(place, left(Map.of()), scope).steps());
  }

  @Test
  void theAnswerOfAnOperationShowsItsObjectsAndLists() {
    Declarations declared = ContractGraphs.withReserveOutput(
        ContractGraphs.declarations(), ContractGraphs.text("reserva", true),
        StructureGraphs.customer(), StructureGraphs.items());
    RunLevel level = RunLevel.of(
        MessageGraphs.sequence(ContractGraphs.reserving("r"), HUMAN)
            .withDeclarations(declared),
        PublishedGraphs.none(), Semantics.CURRENT, ContractGraphs.catalog());

    List<TaskData.Field> shown = dataOf(level, "h",
        left(Map.of("r", values(Map.of("reserva", "R-1", "cliente",
            Map.of("nome", "Ana"), "itens",
            List.of(StructureGraphs.itemOf("caixa-c", 3.0)))))))
        .steps().getFirst().fields();

    assertEquals(Map.of("reserva", "text", "cliente.nome", "text", "itens",
        "group"),
        shown.stream().collect(Collectors.toMap(TaskData.Field::id,
            TaskData.Field::type)));
  }
}
