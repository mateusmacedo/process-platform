package dev.processplatform.integration.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.application.service.ChangeWebhook;
import dev.processplatform.integration.core.application.service.CreateWebhook;
import dev.processplatform.integration.core.application.service.ListWebhooks;
import dev.processplatform.integration.core.application.service.RemoveWebhook;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException;

/**
 * Os adaptadores reais contra o Floci: a tabela do DynamoDB e o Secrets
 * Manager.
 * Cria uma inscrição num workspace de teste, altera e apaga; a limpeza remove
 * só as chaves que o próprio teste gravou (ADR 0048).
 */
@QuarkusTest
@Tag("floci")
@TestProfile(FlociProfile.class)
class FlociWebhooksTest {

  private static final String TABLE = "process-platform-local-integration";
  private static final String URL = "https://hooks.example.com/in";
  private static final String EVENT = "card.created.v1";

  @Inject
  CreateWebhook create;

  @Inject
  ChangeWebhook change;

  @Inject
  ListWebhooks list;

  @Inject
  RemoveWebhook remove;

  @Inject
  SecretsManagerAsyncClient secrets;

  @Inject
  DynamoDbAsyncClient dynamo;

  private final String run = UUID.randomUUID().toString();
  private final WorkspaceId workspace = new WorkspaceId("floci-" + run);
  private String webhookId;
  private String secretName;

  @Test
  void aSubscriptionRoundTripsThroughTheTableAndTheSecretsManager() {
    WebhookSubscription subscription = create.execute(new CreateWebhook.Command(
        workspace, new IdempotencyKey("create-" + run), "Teste Floci", URL,
        List.of(EVENT), true)).await().indefinitely().subscription();
    webhookId = subscription.id().value();
    secretName = subscription.secretRef();

    String stored = secrets.getSecretValue(GetSecretValueRequest.builder()
        .secretId(secretName).build())
        .thenApply(response -> response.secretString()).join();
    assertTrue(stored.startsWith("whsec_"));
    assertEquals(1, list.execute(workspace).await().indefinitely().size());
  }

  /** WHY: a alteração usa a condição de revisão e de marca no banco real. */
  @Test
  void aChangeAndAReplayHoldAgainstTheTable() {
    WebhookSubscription subscription = create.execute(new CreateWebhook.Command(
        workspace, new IdempotencyKey("create-" + run), "Teste Floci", URL,
        List.of(EVENT), true)).await().indefinitely().subscription();
    webhookId = subscription.id().value();
    secretName = subscription.secretRef();

    WebhookSubscription changed = change.execute(new ChangeWebhook.Command(
        workspace, subscription.id(), new IdempotencyKey("change-" + run),
        1, "Renomeado", URL, List.of(EVENT), true))
        .await().indefinitely();
    assertEquals(2, changed.revision());

    CreateWebhook.Created replay = create.execute(new CreateWebhook.Command(
        workspace, new IdempotencyKey("create-" + run), "Teste Floci", URL,
        List.of(EVENT), true)).await().indefinitely();
    assertNull(replay.secret());
  }

  @Test
  void removalDeletesTheSecretAndTheSubscription() {
    WebhookSubscription subscription = create.execute(new CreateWebhook.Command(
        workspace, new IdempotencyKey("create-" + run), "Teste Floci", URL,
        List.of(EVENT), true)).await().indefinitely().subscription();
    webhookId = subscription.id().value();
    secretName = subscription.secretRef();

    remove.execute(new RemoveWebhook.Command(workspace, subscription.id(),
        new IdempotencyKey("remove-" + run), 1)).await().indefinitely();

    assertTrue(list.execute(workspace).await().indefinitely().isEmpty());
    var pending = secrets.getSecretValue(GetSecretValueRequest.builder()
        .secretId(secretName).build());
    CompletionException gone = assertThrows(CompletionException.class,
        pending::join);
    assertTrue(gone.getCause() instanceof ResourceNotFoundException);
  }

  /**
   * WHY: a limpeza só toca as chaves que o teste gravou. O contador e os
   * recibos não têm TTL que os apague a tempo, então ficariam no Floci a cada
   * execução. A falha em apagar o segredo não mascara o resultado do teste: a
   * limpeza é o melhor esforço, e a asserção do teste já correu antes.
   */
  @AfterEach
  void cleanUp() {
    String partition = "WS#floci-" + run;
    List<String> sorts = new ArrayList<>(List.of(
        "COUNT#webhooks",
        "RCPT#p-1#create-" + run,
        "RCPT#p-1#change-" + run,
        "RCPT#p-1#remove-" + run));
    if (webhookId != null) {
      sorts.add("SUB#" + webhookId);
    }
    for (String sort : sorts) {
      dynamo.deleteItem(DeleteItemRequest.builder().tableName(TABLE)
          .key(Map.of("pk", text(partition), "sk", text(sort))).build())
          .join();
    }
    if (secretName != null) {
      secrets.deleteSecret(request -> request.secretId(secretName)
          .forceDeleteWithoutRecovery(true))
          .exceptionally(failure -> null).join();
    }
  }

  private static AttributeValue text(String value) {
    return AttributeValue.builder().s(value).build();
  }
}
