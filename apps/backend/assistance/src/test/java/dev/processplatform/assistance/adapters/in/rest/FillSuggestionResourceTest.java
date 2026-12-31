package dev.processplatform.assistance.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.FillSource;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

/**
 * O pedido de ajuda para preencher, com os adaptadores HTTP do {@code task} e
 * do {@code board} contra {@link FakeOwners}: o que entra nas fontes e o que
 * fica de fora.
 */
@QuarkusTest
@TestProfile(ExplanationOwnersTestBase.RealOwners.class)
class FillSuggestionResourceTest extends ExplanationOwnersTestBase {

  private static final String FIELD = "campo-motivo";
  private static final String MOTIVE = "O notebook atual nao liga mais";
  private static final String INSTRUCTIONS = "Justifique a compra acima do limite";
  private static final String PREVIOUS = "texto anterior que nao sai";
  private static final String FILE = "contrato-reservado.pdf";

  private static final String TASK = """
      {"taskId":"t-1","runId":"r-1","cardId":"c-1","boardId":"b-1",
       "processId":"p-1","processVersion":3,"step":"n-pedido",
       "stepName":"Justificar compra","state":"open","nodeKind":"human-task",
       "eligible":true,"candidates":[{"kind":"role","id":"role-buyers"}],
       "claim":null,"dueAt":null,"priority":5,
       "instructions":"Justifique a compra acima do limite",
       "expectedResult":"Um motivo verificavel",
       "description":"Pedido de equipamento novo",
       "initialValues":{"campo-motivo":"texto anterior que nao sai"},
       "fields":[{"id":"campo-motivo","label":"Justificativa",
         "type":"long-text"}],
       "processData":{"inputs":[
          {"id":"f-valor","label":"Valor","type":"number","value":1000},
          {"id":"f-anexo","label":"Orcamento","type":"file",
           "value":{"name":"contrato-reservado.pdf","key":"chave-do-arquivo"}}],
         "steps":[],"omittedFields":0}}
      """;

  private static final String CARD = """
      {"id":"c-1","boardId":"b-1","columnId":"col-1","number":42,
       "code":"PED-42","title":"Compra de notebook",
       "description":"O notebook atual nao liga mais","typeId":null,
       "fields":{},"labelIds":[],"dueDate":null,"dueDone":false,
       "checklist":[{"id":"i-1","text":"item de checklist","done":false}],
       "assigneeId":"person-7","attachmentCount":0,"parentId":null,
       "blockedBy":[],"relatedCardIds":[]}
      """;

  @BeforeEach
  void scriptTheTaskAndTheCard() {
    answers(TASK_PATH, TASK);
    answers(CARD_PATH, CARD);
  }

  @Test
  void rebuildsTheContextWithTheTokenOfThePersonAndOnlyReads() {
    ask("fill-1").then().statusCode(202);

    assertEveryCallCarriesTheCaller();
    assertEquals(List.of(TASK_PATH, CARD_PATH),
        received().stream().map(call -> call.get("path")).toList());
  }

  @Test
  void keepsOnlyWhatTheDesignLetsGoToTheModel() {
    String id = ask("fill-1").then().statusCode(202).extract().path("id");

    Suggestion stored = store.data().stored(Scenario.WORKSPACE,
        new SuggestionId(id));
    String kept = stored.material().sources().stream()
        .map(source -> source.label() + " " + source.text())
        .collect(Collectors.joining(" | "));

    for (String wanted : List.of("Justificativa", INSTRUCTIONS,
        "Um motivo verificavel", "Pedido de equipamento novo", "Valor", "1000",
        "Compra de notebook", MOTIVE)) {
      assertTrue(kept.contains(wanted), wanted + " em " + kept);
    }
    for (String unwanted : List.of(PREVIOUS, FILE, "chave-do-arquivo",
        "role-buyers", "person-7", "item de checklist", "t-1", "c-1", "w-1")) {
      assertFalse(kept.contains(unwanted), unwanted + " em " + kept);
    }
  }

  @Test
  void logsNothingOfTheTaskNorOfTheCard() {
    try (CapturedLines lines = CapturedLines.of("")) {
      ask("fill-1").then().statusCode(202);

      for (String secret : List.of(MOTIVE, INSTRUCTIONS, PREVIOUS, FILE)) {
        assertEquals(List.of(), lines.containing(secret));
      }
    }
  }

  @Test
  void refusesTheTaskOfAnotherWorkspaceAsNotFound() {
    refuses(TASK_PATH, 404);

    ask("fill-1").then().statusCode(404).body("error.code",
        is("not_found"));

    assertEquals(0, store.data().count());
  }

  @Test
  void refusesTheTaskThatWasClosed() {
    answers(TASK_PATH, TASK.replace("\"state\":\"open\"",
        "\"state\":\"closed\""));

    ask("fill-1").then().statusCode(400).body("error.code",
        is("invalid_input"));

    assertEquals(0, store.data().count());
  }

  @Test
  void refusesTheTargetInARequestThatChangesTheDesign() {
    Map<String, Object> body = new HashMap<>(request(TEXT));
    body.put("target", Map.of("taskId", "t-1", "fieldId", FIELD));

    keyed("edit-1").header("Authorization", "Bearer " + token())
        .contentType(ContentType.JSON).body(body).post(SUGGESTIONS).then()
        .statusCode(400);
  }

  @Test
  void onlyReadsTheOwners() {
    ask("fill-1").then().statusCode(202);

    assertEquals(List.of("GET", "GET"),
        received().stream().map(call -> call.get("method")).toList());
  }

  @Test
  void writesOneLineAndTheTwoMeasuresWithoutAnyTextOfTheOwners() {
    answers(TASK_PATH,
        TASK.replace("\"omittedFields\":0", "\"omittedFields\":3"));

    try (CapturedLines lines = CapturedLines.of("dev.processplatform");
        CapturedLines measures = CapturedLines
            .of("dev.processplatform.metrics")) {
      String id = ask("fill-1").then().statusCode(202).extract().path("id");

      List<String> written = lines.containing("fill_context");
      assertEquals(1, written.size(), () -> lines.all().toString());
      assertTrue(written.get(0).contains("fill_context suggestionId=" + id
          + " intent=fillField sources=8 card_sources=2 omitted=3"),
          written.get(0));
      for (String measure : List.of("\"FillContextSources\":8",
          "\"FillContextOmittedData\":3")) {
        List<String> counted = measures.containing(measure);
        assertEquals(1, counted.size(), () -> measures.all().toString());
        assertTrue(counted.get(0).contains("\"fillField\""), counted.get(0));
      }
      for (String text : List.of(MOTIVE, INSTRUCTIONS, "Justificativa",
          "Justificar compra", "Compra de notebook", "Um motivo verificavel",
          "Pedido de equipamento novo", "Orcamento", FILE)) {
        assertEquals(List.of(), lines.containing(text), text);
        assertEquals(List.of(), measures.containing(text), text);
      }
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {403, 404})
  void goesOnWithoutTheCardThatThePersonCannotSee(int status) {
    refuses(CARD_PATH, status);

    try (CapturedLines lines = CapturedLines.of("dev.processplatform")) {
      String id = ask("fill-1").then().statusCode(202).extract().path("id");

      assertEquals(List.of(), kept(id, FillSource.Kind.CARD));
      assertEquals(5, kept(id, FillSource.Kind.TASK).size());
      assertEquals(List.of("Valor=1000"), kept(id, FillSource.Kind.PROCESS));
      assertEquals(1, lines.containing("card_sources=0").size(),
          () -> lines.all().toString());
      assertEquals(List.of(), lines.containing(SECRET));
    }
  }

  @ParameterizedTest
  @CsvSource({"500, 1", "503, 2"})
  void failsTheRequestWhenTheBoardFailsForAnotherReason(int status,
      int calls) {
    refuses(CARD_PATH, status);

    Response response = ask("fill-1");

    response.then().statusCode(503).body("error.code",
        is("context_unavailable"));
    assertFalse(response.asString().contains(SECRET), response.asString());
    assertEquals(calls, receivedAt(CARD_PATH).size());
    assertEquals(0, store.data().count());
  }

  @ParameterizedTest
  @ValueSource(ints = {500, 503})
  void failsTheRequestWhenTheTaskCannotBeRead(int status) {
    refuses(TASK_PATH, status);

    Response response = ask("fill-1");

    response.then().statusCode(503).body("error.code",
        is("context_unavailable"));
    assertFalse(response.asString().contains(SECRET), response.asString());
    assertEquals(0, store.data().count());
  }

  @Test
  void readsGroupListBooleanNumberAndFileOfTheProcessData() {
    answers(TASK_PATH, taskWith("""
        {"inputs":[
          {"label":"Urgente","type":"boolean","value":true},
          {"label":"Aprovado","type":"boolean","value":false},
          {"label":"Areas","type":"multiple-choice","value":["TI",null,"RH"]},
          {"label":"Sem escolha","type":"multiple-choice","value":[]},
          {"label":"Sem valor","type":"text","value":null},
          {"label":"Total","type":"number","value":12345678.5},
          {"label":"Itens","type":"group","value":[{"x":"item-do-grupo"}]},
          {"label":"Orcamento","type":"file",
           "value":[{"name":"contrato-reservado.pdf"}]},
          {"label":"Assinatura","type":"text",
           "value":{"key":"chave-do-arquivo"}}],
         "steps":[{"fields":[
          {"label":"Parecer","type":"text","value":"gestor concorda"}]}],
         "omittedFields":2}"""));

    String id = ask("fill-1").then().statusCode(202).extract().path("id");

    assertEquals(
        List.of("Urgente=sim", "Aprovado=não", "Areas=TI, RH",
            "Total=12345678.5", "Parecer=gestor concorda"),
        kept(id, FillSource.Kind.PROCESS));
    assertEquals(3, storedAs(id).material().omitted());
  }

  @Test
  void readsGroupListBooleanAndFileOfTheCardFields() {
    answers(CARD_PATH, CARD.replace("\"fields\":{}", """
        "fields":{"prioridade":["alta","urgente"],"faturado":true,
         "anexo":{"key":"chave-do-cartao"},"centro":"CC-42","vazio":null,
         "quantidade":3}"""));

    String id = ask("fill-1").then().statusCode(202).extract().path("id");

    assertEquals(
        List.of("Título do cartão=Compra de notebook",
            "Descrição do cartão=" + MOTIVE, "centro=CC-42", "faturado=sim",
            "prioridade=alta, urgente", "quantidade=3"),
        kept(id, FillSource.Kind.CARD));
  }

  @Test
  void keepsTheLongValueWholeAndLeavesOutTheOneThatDoesNotFit() {
    String fitting = "a".repeat(5_000);
    answers(TASK_PATH, taskWith("""
        {"inputs":[
          {"label":"Historico","type":"long-text","value":"%s"},
          {"label":"Anais","type":"long-text","value":"%s"}],
         "steps":[],"omittedFields":0}""".formatted(fitting,
        "b".repeat(70_000))));

    String id = ask("fill-1").then().statusCode(202).extract().path("id");

    assertEquals(List.of("Historico=" + fitting),
        kept(id, FillSource.Kind.PROCESS));
    assertEquals(2, kept(id, FillSource.Kind.CARD).size());
    assertEquals(1, storedAs(id).material().omitted());
  }

  private static String taskWith(String processData) {
    return TASK.substring(0, TASK.indexOf("\"processData\""))
        + "\"processData\":" + processData + "}";
  }

  private Suggestion storedAs(String id) {
    return store.data().stored(Scenario.WORKSPACE, new SuggestionId(id));
  }

  private List<String> kept(String id, FillSource.Kind kind) {
    return storedAs(id).material().sources().stream()
        .filter(source -> source.kind() == kind)
        .map(source -> source.label() + "=" + source.text()).toList();
  }

  private static Response ask(String key) {
    return given().header("Idempotency-Key", key)
        .header("Authorization", "Bearer " + token())
        .header("X-Request-Id", REQUEST_ID).contentType(ContentType.JSON)
        .body(Map.of("intent", "fillField", "text", "", "answers", List.of(),
            "base", Map.of("draftRevision", 0, "editorChange", 0, "levelPath",
                List.of()),
            "target", Map.of("taskId", "t-1", "fieldId", FIELD)))
        .post(SUGGESTIONS);
  }
}
