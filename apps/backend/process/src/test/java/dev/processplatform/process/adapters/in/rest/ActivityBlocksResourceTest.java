package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSettings;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.core.domain.model.RecipientDomains;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

/**
 * A publicação de um bloco que executa uma atividade do catálogo embutido
 * (ADR 0044): a validação lê a atividade e a conexão do workspace, e a
 * versão grava o índice de uso da conexão.
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class ActivityBlocksResourceTest extends ResourceTestBase {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");

  private static final String METHOD = """
      {"id":"m1","key":"method","expression":"\\"POST\\""}""";
  private static final String PATH = """
      {"id":"m2","key":"path","expression":"\\"/pedidos\\""}""";

  /**
   * Início, a requisição HTTP {@code registrar} com a conexão e as entradas
   * dadas, e o Fim.
   */
  private static String withRequest(String connectionId, String mappings) {
    return """
        {"version":2,"lanes":[],"graph":{"nodes":[\
        {"id":"start","type":"start","position":{"x":40,"y":0},\
        "data":{"label":"Início","trigger":"manual"}},\
        {"id":"registrar","type":"automated-task","position":{"x":0,"y":120},\
        "data":{"label":"Registrar pedido","activityType":"http.request.v1",\
        "connectionId":"%s","inputMappings":[%s]}},\
        {"id":"end","type":"end","position":{"x":40,"y":280},\
        "data":{"label":"Fim","outcome":"completed"}}],"edges":[\
        {"id":"start-registrar","source":"start","target":"registrar",\
        "sourceHandle":"out","targetHandle":"in"},\
        {"id":"registrar-end","source":"registrar","target":"end",\
        "sourceHandle":"out","targetHandle":"in"}]}}"""
        .formatted(connectionId, mappings);
  }

  private void addErpConnection() {
    ConnectionSettings settings = new ConnectionSettings("ERP",
        ConnectionType.HTTP, "https://erp.example.com",
        ConnectionSettings.DEFAULT_CAPACITY, null, null, 60,
        RecipientDomains.none());
    connections.add(Connection.create(new ConnectionId("c-erp"), WORKSPACE,
        settings, false, Instant.parse("2026-12-13T12:00:00Z")))
        .await().indefinitely();
  }

  private String createdWith(String document) {
    return create("Pedido", document).then().statusCode(201).extract()
        .path("id");
  }

  @Test
  void publishesTheBlockAndIndexesTheConnectionItUses() {
    addErpConnection();
    String id = createdWith(withRequest("c-erp", METHOD + "," + PATH));

    publish(id, draftRevisionOf(id), "k-1").then().statusCode(201)
        .body("number", equalTo(1)).body("semantics", equalTo(6));

    assertTrue(connections.isUsed(WORKSPACE, new ConnectionId("c-erp")));
    assertTrue(versions.publishedConnections()
        .contains(Set.of(new ConnectionId("c-erp"))));
  }

  @Test
  void refusesTheBlockWithAMissingConnectionAndARequiredInputWithoutExpression() {
    addErpConnection();
    String id = createdWith(withRequest("c-gone", METHOD));

    publish(id, draftRevisionOf(id), "k-1").then().statusCode(422)
        .body("error.code", equalTo("invalid_graph"))
        .body("error.issues.key", hasItems("connection-unknown:registrar",
            "activity-input-missing:registrar:path"))
        .body("error.issues.find { it.code == 'activity-input-missing' }"
            + ".itemId", equalTo("path"))
        .body("error.issues.find { it.code == 'activity-input-missing' }"
            + ".field", equalTo("inputMappings"))
        .body("error.issues.find { it.code == 'connection-unknown' }.field",
            equalTo("connectionId"));
    given().get(PROCESSES + "/" + id + "/versions").then()
        .body("items", hasSize(0));
  }
}
