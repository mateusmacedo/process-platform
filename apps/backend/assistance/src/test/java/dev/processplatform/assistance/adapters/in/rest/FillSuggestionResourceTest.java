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

import dev.processplatform.assistance.core.application.service.Scenario;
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
