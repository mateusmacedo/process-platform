package dev.processplatform.integration.floci;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.adapters.out.identity.CognitoMachineClients;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.MachineClient;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.persistence.DynamoInboundIntegrations;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;

/**
 * A rota de eventos com tokens de máquina reais do Cognito do Floci: o tenant
 * OIDC valida a assinatura, a checagem por pedido recusa a integração desligada
 * ou revogada, e a repetição com a mesma chave devolve o mesmo recibo.
 */
@QuarkusTest
@Tag("floci")
@TestProfile(FlociEventsProfile.class)
class FlociInboundEventsTest {

  private static final String SCOPE = "process-platform-services/integrations.ingest";
  private static final String TOKEN_URL = "http://localhost:4566/cognito-idp/oauth2/token";
  private static final String TABLE = "process-platform-local-integration";
  private static final Pattern ACCESS_TOKEN = Pattern
      .compile("\"access_token\"\\s*:\\s*\"([^\"]+)\"");
  private static final String VALID_CARD = "{\"title\":\"Pedido Floci\"}";
  private static final Duration POLL_TIMEOUT = Duration.ofSeconds(20);
  private static final Duration POLL_INTERVAL = Duration.ofMillis(500);

  @Inject
  CognitoMachineClients clients;

  @Inject
  DynamoInboundIntegrations integrations;

  @Inject
  DynamoDbAsyncClient dynamo;

  private final String run = UUID.randomUUID().toString();
  private final WorkspaceId workspace = new WorkspaceId(
      "floci-ev-" + run.substring(0, 8));
  private final PersonId actor = new PersonId("p-floci");
  private final Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
  private final List<MachineClient> createdClients = new ArrayList<>();

  @AfterEach
  void removeWhatThisRunWrote() {
    for (InboundIntegration left : integrations.listIn(workspace)
        .await().indefinitely()) {
      integrations.markRemoval(left, left.revision()).await().indefinitely();
      integrations.remove(left, receipt("cleanup-" + left.id().value()))
          .await().indefinitely();
    }
    for (MachineClient client : createdClients) {
      clients.delete(client.clientId()).await().indefinitely();
    }
    deleteWorkspaceItems();
  }

  @Test
  void aMachineTokenOfAnActiveIntegrationIsAcceptedAndReplayedWithTheSameReceipt()
      throws Exception {
    MachineClient client = newClient("card");
    InboundIntegration integration = seed("card", client);
    awaitActive(client.clientId());
    String token = machineToken(client);

    String messageId = given().header("Authorization", "Bearer " + token)
        .contentType(ContentType.JSON).header("Idempotency-Key", "evt-1")
        .body(VALID_CARD).post(eventsPath(integration))
        .then().statusCode(202).extract().path("messageId");
    assertNotNull(messageId);

    given().header("Authorization", "Bearer " + token)
        .contentType(ContentType.JSON).header("Idempotency-Key", "evt-1")
        .body(VALID_CARD).post(eventsPath(integration))
        .then().statusCode(202)
        .body("messageId", org.hamcrest.Matchers.equalTo(messageId));
  }

  @Test
  void theTokenOfAnotherClientIsRefusedOnThisIntegration() throws Exception {
    MachineClient owner = newClient("owner");
    InboundIntegration integration = seed("owner", owner);
    MachineClient stranger = newClient("stranger");
    awaitActive(owner.clientId());
    String strangerToken = machineToken(stranger);

    given().header("Authorization", "Bearer " + strangerToken)
        .contentType(ContentType.JSON).header("Idempotency-Key", "evt-x")
        .body(VALID_CARD).post(eventsPath(integration))
        .then().statusCode(403);
  }

  @Test
  void aRevokedIntegrationRefusesItsOldTokenBeforeItExpires() throws Exception {
    MachineClient client = newClient("revoked");
    InboundIntegration integration = seed("revoked", client);
    awaitActive(client.clientId());
    String token = machineToken(client);

    integrations.markRemoval(integration, integration.revision())
        .await().indefinitely();
    integrations.remove(integration, receipt("revoke-1"))
        .await().indefinitely();
    awaitGone(client.clientId());

    given().header("Authorization", "Bearer " + token)
        .contentType(ContentType.JSON).header("Idempotency-Key", "evt-revoked")
        .body(VALID_CARD).post(eventsPath(integration))
        .then().statusCode(403);
  }

  @Test
  void aRequestWithoutATokenOrWithAForgedOneIsRefused() {
    String path = "/v1/workspaces/" + workspace.value()
        + "/inbound-integrations/int-none/events";

    given().contentType(ContentType.JSON).header("Idempotency-Key", "evt-anon")
        .body(VALID_CARD).post(path).then().statusCode(401);
    given().header("Authorization", "Bearer eyJhbGciOiJSUzI1NiJ9.e30.falsa")
        .contentType(ContentType.JSON).header("Idempotency-Key", "evt-forged")
        .body(VALID_CARD).post(path).then().statusCode(401);
  }

  private MachineClient newClient(String label) {
    MachineClient client = clients.create(
        "floci-ev-" + label + "-" + run.substring(0, 8), SCOPE)
        .await().indefinitely();
    createdClients.add(client);
    return client;
  }

  private InboundIntegration seed(String label, MachineClient client) {
    InboundIntegration integration = InboundIntegration.create(
        new IntegrationId("int-" + label + "-" + run.substring(0, 6)),
        workspace, InboundDefinition.of("Cadastro " + label,
            InboundKind.CREATE_CARD, "board-1", "column-1", true),
        client.clientId(), actor, now);
    integrations.add(integration, receipt("add-" + label))
        .await().indefinitely();
    return integration;
  }

  private IdempotencyReceipt receipt(String key) {
    return IdempotencyReceipt.of(workspace, actor,
        new IdempotencyKey(key + "-" + run.substring(0, 8)), "fingerprint",
        key, now);
  }

  private String eventsPath(InboundIntegration integration) {
    return "/v1/workspaces/" + workspace.value() + "/inbound-integrations/"
        + integration.id().value() + "/events";
  }

  /**
   * NOTE: o índice do client é eventualmente consistente; a espera é limitada.
   */
  private void awaitActive(String clientId) {
    Awaitility.await("a integração do client " + clientId
        + " não apareceu no índice")
        .atMost(POLL_TIMEOUT).pollInterval(POLL_INTERVAL)
        .until(() -> integrations.findByClientId(clientId).await()
            .indefinitely() != null);
  }

  private void awaitGone(String clientId) {
    Awaitility.await("a integração revogada continuou no índice do client")
        .atMost(POLL_TIMEOUT).pollInterval(POLL_INTERVAL)
        .until(() -> integrations.findByClientId(clientId).await()
            .indefinitely() == null);
  }

  private static String machineToken(MachineClient client) throws Exception {
    String basic = Base64.getEncoder().encodeToString(
        (client.clientId() + ":" + client.clientSecret())
            .getBytes(StandardCharsets.UTF_8));
    HttpRequest request = HttpRequest.newBuilder(URI.create(TOKEN_URL))
        .header("Authorization", "Basic " + basic)
        .header("Content-Type", "application/x-www-form-urlencoded")
        .POST(HttpRequest.BodyPublishers.ofString(
            "grant_type=client_credentials&scope=" + SCOPE))
        .build();
    HttpResponse<String> response = HttpClient.newHttpClient()
        .send(request, HttpResponse.BodyHandlers.ofString());
    Matcher matcher = ACCESS_TOKEN.matcher(response.body());
    assertTrue(matcher.find(),
        "o Cognito não emitiu o token: " + response.body());
    return matcher.group(1);
  }

  /**
   * WHY: o filtro só vale para a página lida; sem ler todas, sobrariam itens do
   * workspace do teste.
   */
  private void deleteWorkspaceItems() {
    Map<String, AttributeValue> prefix = Map.of(":prefix",
        AttributeValue.builder().s("WS#" + workspace.value()).build());
    ScanRequest request = ScanRequest.builder().tableName(TABLE)
        .consistentRead(true).filterExpression("begins_with(pk, :prefix)")
        .expressionAttributeValues(prefix).build();
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    dynamo.scanPaginator(request)
        .subscribe(page -> items.addAll(page.items())).join();
    for (Map<String, AttributeValue> item : items) {
      dynamo.deleteItem(DeleteItemRequest.builder().tableName(TABLE)
          .key(Map.of("pk", item.get("pk"), "sk", item.get("sk"))).build())
          .join();
    }
  }
}
