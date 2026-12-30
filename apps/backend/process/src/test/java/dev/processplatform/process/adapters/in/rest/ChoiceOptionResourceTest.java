package dev.processplatform.process.adapters.in.rest;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.outbox.MetricLines;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.response.Response;

/**
 * A publicação recusa a condição que cita uma opção inexistente, com a
 * linguagem de expressão de verdade.
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
class ChoiceOptionResourceTest extends ResourceTestBase {

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":40,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"order","type":"task","position":{"x":0,"y":120},\
      "data":{"label":"Pedido","key":"pedido","fields":[\
      {"id":"f1","label":"Motivo","type":"choice","required":false,\
      "key":"motivo","options":["Atraso","Defeito"]},\
      {"id":"g","label":"Itens","type":"group","required":false,\
      "key":"itens","fields":[{"id":"s1","label":"Causa","type":"choice",\
      "required":false,"key":"causa","options":["Atraso","Defeito"]}]}]}},\
      {"id":"decide","type":"decision","position":{"x":0,"y":240},\
      "data":{"label":"Decidir","automatic":true,"defaultBranchId":"no",\
      "branches":[{"id":"yes","label":"Sim","condition":"CONDITION"},\
      {"id":"no","label":"Não"}]}},\
      {"id":"end","type":"end","position":{"x":40,"y":400},\
      "data":{"label":"Fim","outcome":"completed"}},\
      {"id":"other-end","type":"end","position":{"x":160,"y":400},\
      "data":{"label":"Outro fim","outcome":"completed"}}],"edges":[\
      {"id":"e1","source":"start","target":"order",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"e2","source":"order","target":"decide",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"e3","source":"decide","target":"end",\
      "sourceHandle":"yes","targetHandle":"in"},\
      {"id":"e4","source":"decide","target":"other-end",\
      "sourceHandle":"no","targetHandle":"in"}]}}""";

  private static final String ERRORS = "error.issues"
      + ".findAll { it.severity == 'error' }";

  private String processId;

  private static String citing(String condition) {
    return DOCUMENT.replace("CONDITION",
        condition.replace("\"", "\\\""));
  }

  private Response publishCiting(String condition) {
    processId = create("Pedido", citing(condition)).then().statusCode(201)
        .extract().path("id");
    return publish(processId, draftRevisionOf(processId), "k-1");
  }

  @ParameterizedTest
  @ValueSource(strings = {"etapas.pedido.motivo == \"Troca\"",
      "etapas.pedido.motivo != \"Troca\"",
      "etapas.pedido.motivo in [\"Atraso\", \"Troca\"]",
      "etapas.pedido.motivo.startsWith(\"Troca\")",
      "etapas.pedido.motivo.matches(\"^Troca$\")"})
  void refusesTheConditionThatCitesAMissingOption(String condition) {
    publishCiting(condition).then().statusCode(422)
        .body("error.code", equalTo("invalid_graph"))
        .body(ERRORS, hasSize(1))
        .body(ERRORS + "[0].code", equalTo("choice-option"))
        .body(ERRORS + "[0].severity", equalTo("error"))
        .body(ERRORS + "[0].nodeId", equalTo("decide"))
        .body(ERRORS + "[0].itemId", equalTo("yes"))
        .body(ERRORS + "[0].message", containsString("Motivo"));
  }

  @Test
  void refusesTheMissingOptionOfASubfieldReadRowByRow() {
    publishCiting("etapas.pedido.itens.exists(i, i.causa == \"Troca\")")
        .then().statusCode(422)
        .body(ERRORS, hasSize(1))
        .body(ERRORS + "[0].code", equalTo("choice-option"))
        .body(ERRORS + "[0].message", containsString("Causa"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"etapas.pedido.motivo == \"Atraso\"",
      "etapas.pedido.motivo.matches(\"^Atra\")",
      "etapas.pedido.itens.exists(i, i.causa == \"Defeito\")"})
  void publishesTheConditionThatCitesAnExistingOption(String condition) {
    publishCiting(condition).then().statusCode(201);
  }

  @Test
  void logsTheRefusalByItsCodeWithoutTheExpressionNorTheValue() {
    CapturedLog log = CapturedLog.start();
    try {
      publishCiting("etapas.pedido.motivo == \"ValorSigiloso\"").then()
          .statusCode(422);
      log.mark("capture-on");

      String logged = log.text();
      assertTrue(logged.contains("capture-on"), logged);
      assertTrue(logged.contains("choice-option"), logged);
      assertFalse(logged.contains("ValorSigiloso"), logged);
      assertFalse(logged.contains("etapas.pedido.motivo"), logged);
    } finally {
      log.stop();
    }
  }

  @Test
  void countsTheRefusalByItsCodeWithoutTheValue() {
    CapturedLog measures = CapturedLog.startOf(MetricLines.CATEGORY);
    try {
      publishCiting("etapas.pedido.motivo == \"ValorSigiloso\"").then()
          .statusCode(422);

      String measured = measures.text();
      assertTrue(measured.contains("\"PublicationRefusals\":1"), measured);
      assertTrue(measured.contains("\"code\":\"choice-option\""), measured);
      assertFalse(measured.contains("ValorSigiloso"), measured);
    } finally {
      measures.stop();
    }
  }
}
