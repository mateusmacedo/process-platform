package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

class ActivityReviewTest {

  private static final CatalogActivity RESERVE = new CatalogActivity(
      "sala.reservar.v2", "Reservar sala", "Reserva uma sala de reunião",
      false,
      List.of(input("assunto", "text", true), input("pessoas", "number", true),
          input("dia", "date", false), input("video", "checkbox", false),
          new CatalogActivity.Input("andar", "Andar", "", "choice", false,
              List.of("1", "2")),
          input("convidados", CatalogActivity.STRUCTURED, true)));
  private static final CatalogActivity GUIDED = new CatalogActivity(
      "servico.chamar.v1", "Chamar serviço", "", true,
      List.of(input("corpo", "text", true)));
  private static final List<CatalogActivity> CATALOG = List.of(RESERVE,
      GUIDED);

  @Test
  void acceptsAnActivityOfTheCatalogWithTheRequiredInputs() {
    assertAccepted(describe(complete(drawn(RESERVE.ref()))));
  }

  @Test
  void refusesAnActivityThatTheCatalogDoesNotHave() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        describe(complete(drawn("sala.reservar.v3"))));
  }

  @Test
  void refusesAnAutomatedStepWithoutAnActivity() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT, describe(steps()));
  }

  @Test
  void refusesTheStepThatLeavesARequiredInputEmpty() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(fed(drawn(RESERVE.ref()), "assunto", "Entrevista")));
  }

  @Test
  void acceptsTheMissingInputWhenAQuestionNamesTheStep() {
    assertAccepted(
        describe(drawn(RESERVE.ref()).question("Para quantas pessoas?",
            "a")));
  }

  @Test
  void acceptsAGuidedActivityWithoutInputs() {
    assertAccepted(describe(drawn(GUIDED.ref())));
  }

  @Test
  void refusesAnInputOfAGuidedActivity() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(fed(drawn(GUIDED.ref()), "corpo", "texto")));
  }

  @ParameterizedTest
  @CsvSource({"dia,2027-03-01", "video,true", "andar,2",
      "dia,{{t.data}}", "andar,{{t.nome}}"})
  void acceptsAValueOfTheTypeOfTheInput(String key, String value) {
    assertAccepted(
        describe(fed(complete(drawn(RESERVE.ref())), key, value)));
  }

  @ParameterizedTest
  @CsvSource({"dia,amanhã,OUT_OF_CONTRACT", "video,talvez,OUT_OF_CONTRACT",
      "andar,9,UNKNOWN_DATA", "convidados,Ana,OUT_OF_CONTRACT",
      "dia,{{t.vagas}},OUT_OF_CONTRACT",
      "dia,em {{t.data}},OUT_OF_CONTRACT",
      "dia,{{t.nenhum}},UNKNOWN_DATA",
      "dia,{{nenhum.data}},UNKNOWN_DATA",
      "nenhuma,x,UNKNOWN_REFERENCE"})
  void refusesAValueThatTheInputNeverTakes(String key, String value,
      SuggestionFailure refusal) {
    assertRefused(refusal,
        describe(fed(complete(drawn(RESERVE.ref())), key, value)));
  }

  @Test
  void mixesTextWithTheDataOfPreviousSteps() {
    assertAccepted(describe(fed(fed(drawn(RESERVE.ref()), "assunto",
        "Entrevista de {{t.nome}}\n{{ t.vagas }} vagas"), "pessoas",
        "{{t.vagas}}")));
  }

  @Test
  void writesTheNumberInTheCanonicalForm() {
    ProposalVerdict verdict = describe(
        fed(fed(drawn(RESERVE.ref()), "assunto", "Aula"), "pessoas",
            "1.200"));

    assertAccepted(verdict);
    assertEquals("1200", verdict.proposal().operations().stream()
        .filter(operation -> operation.key().equals("pessoas")).findFirst()
        .orElseThrow().value());
  }

  @ParameterizedTest
  @ValueSource(strings = {"{{t.nome", "{{sem-chave}}", "{{}}", " "})
  void refusesACitationThatCannotBeRead(String value) {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(fed(fed(drawn(RESERVE.ref()), "pessoas", "2"), "assunto",
            value)));
  }

  @Test
  void refusesTheSameInputTwice() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT, describe(
        fed(complete(drawn(RESERVE.ref())), "assunto", "Outro")));
  }

  @Test
  void refusesAnActivityInAStepThatAPersonDoes() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(complete(drawn(RESERVE.ref())).operation("setActivity",
            "nodeId", "t", "value", RESERVE.ref())));
  }

  @Test
  void refusesAFieldInAnAutomatedStep() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(complete(drawn(RESERVE.ref())).operation("addField", "id",
            "c", "nodeId", "a", "label", "Nome", "fieldType", "text", "key",
            "nome")));
  }

  @Test
  void keepsTheInputsWhenTheActivityStaysTheSame() {
    assertAccepted(change(new ProposalJson().operation("setActivity",
        "nodeId", "a", "value", RESERVE.ref())));
  }

  @Test
  void asksForTheInputsAgainWhenTheActivityChanges() {
    CatalogActivity other = new CatalogActivity("sala.liberar.v1", "Liberar",
        "", false, List.of(input("assunto", "text", true)));

    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        change(List.of(RESERVE, other), new ProposalJson().operation(
            "setActivity", "nodeId", "a", "value", other.ref())));
  }

  @Test
  void leavesAloneTheAutomatedStepThatTheRequestDoesNotTouch() {
    assertAccepted(change(List.of(), new ProposalJson()
        .operation("renameStep", "nodeId", "a", "label", "Agendar")));
  }

  @Test
  void theModelSeesTheFilledInputsWithoutTheirValuesNorTheConnection() {
    Graph shared = SharedDesign.of(SuggestionIntent.CHANGE_PROCESS,
        SuggestionSelection.nothing(), automated());
    Map<String, Object> shown = ModelInput.stepOf(shared,
        shared.node("a").orElseThrow(), false);

    assertEquals(RESERVE.ref(), shown.get("activity"));
    assertEquals(List.of("assunto", "pessoas"), shown.get("filledInputs"));
    assertFalse(shown.toString().contains("segredo"));
    assertFalse(shown.toString().contains("conexao-1"));
  }

  @Test
  void readsBackTheActivityItWrote() {
    assertEquals(RESERVE, CatalogActivity.ofValues(RESERVE.toValues()));
  }

  @Test
  void separatesTheTextFromTheData() {
    TextWithData text = TextWithData.read("Olá, {{t.nome}}!");

    assertEquals(
        List.of(new TextWithData.Literal("Olá, "),
            new TextWithData.Citation("t", "nome"),
            new TextWithData.Literal("!")),
        text.pieces());
    assertThrows(RefusedProposal.class, () -> TextWithData.read("{{x"));
  }

  private static CatalogActivity.Input input(String key, String type,
      boolean required) {
    return new CatalogActivity.Input(key, key, "", type, required, List.of());
  }

  private static ProposalJson steps() {
    return new ProposalJson()
        .operation("addStep", "id", "i", "kind", "start", "label", "Início")
        .operation("addStep", "id", "t", "kind", "human-task", "label",
            "Abrir vaga")
        .operation("addField", "id", "c1", "nodeId", "t", "label", "Nome",
            "fieldType", "text", "key", "nome")
        .operation("addField", "id", "c2", "nodeId", "t", "label", "Vagas",
            "fieldType", "number", "key", "vagas")
        .operation("addField", "id", "c3", "nodeId", "t", "label", "Data",
            "fieldType", "date", "key", "data")
        .operation("addStep", "id", "a", "kind", "automated-task", "label",
            "Reservar")
        .operation("connect", "nodeId", "i", "port", "out", "targetId", "t")
        .operation("connect", "nodeId", "t", "port", "out", "targetId", "a");
  }

  private static ProposalJson drawn(String activity) {
    return steps().operation("setActivity", "nodeId", "a", "value", activity);
  }

  private static ProposalJson fed(ProposalJson proposal, String key,
      String value) {
    return proposal.operation("setActivityInput", "nodeId", "a", "key", key,
        "value", value);
  }

  private static ProposalJson complete(ProposalJson proposal) {
    return fed(fed(proposal, "assunto", "Entrevista"), "pessoas", "2");
  }

  private static Graph automated() {
    Node step = Node.of("a", NodeKind.AUTOMATED_TASK, "Reservar")
        .with(NodeField.ACTIVITY_TYPE, RESERVE.ref())
        .with(NodeField.CONNECTION_ID, "conexao-1")
        .with(NodeField.INPUT_MAPPINGS,
            List.of(new DataMapping("m1", "assunto", "\"segredo\""),
                new DataMapping("m2", "pessoas", "2")));
    return Graph.of(List.of(step), List.of());
  }

  private static ProposalVerdict describe(ProposalJson proposal) {
    return new ProposalReview(SuggestionIntent.DESCRIBE_PROCESS,
        SuggestionSelection.nothing(), Graph.empty(), null, CATALOG)
        .of(proposal.build());
  }

  private static ProposalVerdict change(ProposalJson proposal) {
    return change(CATALOG, proposal);
  }

  private static ProposalVerdict change(List<CatalogActivity> catalog,
      ProposalJson proposal) {
    SuggestionSelection nothing = SuggestionSelection.nothing();
    return new ProposalReview(SuggestionIntent.CHANGE_PROCESS, nothing,
        SharedDesign.of(SuggestionIntent.CHANGE_PROCESS, nothing,
            automated()),
        null, catalog).of(proposal.build());
  }

  private static void assertAccepted(ProposalVerdict verdict) {
    assertNull(verdict.refusal());
  }

  private static void assertRefused(SuggestionFailure expected,
      ProposalVerdict verdict) {
    assertEquals(expected, verdict.refusal());
  }
}
