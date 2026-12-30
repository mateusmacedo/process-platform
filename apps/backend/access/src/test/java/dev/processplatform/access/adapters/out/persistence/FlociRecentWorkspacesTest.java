package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.ReceiptScope;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * A lista dos últimos espaços contra a tabela
 * {@code process-platform-local-access} do Floci: duas gravações da mesma
 * pessoa ao mesmo tempo guardam os dois espaços e não passam de cinco.
 */
@Tag("floci")
class FlociRecentWorkspacesTest {

  private static final String TABLE = "process-platform-local-access";
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final Duration PATIENCE = Duration.ofSeconds(30);
  private static final StaticCredentialsProvider FAKE = StaticCredentialsProvider
      .create(AwsBasicCredentials.create("test", "test"));

  private final DynamoDbAsyncClient dynamo = DynamoDbAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(FAKE)
      .overrideConfiguration(ClientOverrideConfiguration.builder()
          .apiCallAttemptTimeout(Duration.ofSeconds(10))
          .apiCallTimeout(PATIENCE).build())
      .build();
  private final PersonId person = new PersonId("p-floci-" + UUID.randomUUID());
  private final DynamoRecentWorkspaces recents = new DynamoRecentWorkspaces(
      DynamoDbEnhancedAsyncClient.builder().dynamoDbClient(dynamo).build(),
      MockedDynamo.onTable(TABLE));

  @AfterEach
  void removeThePerson() {
    removePartition(AccessTable.person(person));
    removePartition(AccessTable.RECEIPT_PREFIX + person.value());
  }

  @Test
  void keepsBothWorkspacesOfTwoTabsAndAtMostFive() {
    IntStream.rangeClosed(1, 4)
        .forEach(number -> await(open(workspace("old-" + number))));

    await(Uni.join().all(open(workspace("tab-a")), open(workspace("tab-b")))
        .andFailFast());

    List<WorkspaceId> kept = await(recents.of(person)).ids();
    assertEquals(5, kept.size());
    assertTrue(kept.contains(workspace("tab-a")), kept.toString());
    assertTrue(kept.contains(workspace("tab-b")), kept.toString());
  }

  private Uni<Void> open(WorkspaceId workspace) {
    ReceiptScope scope = new ReceiptScope(person.value(),
        new IdempotencyKey("key-" + UUID.randomUUID()));
    return recents.open(person, workspace,
        new NewReceipt(scope, "hash-floci", null));
  }

  private static WorkspaceId workspace(String name) {
    return new WorkspaceId("w-floci-" + name);
  }

  private void removePartition(String partition) {
    QueryRequest mine = QueryRequest.builder().tableName(TABLE)
        .keyConditionExpression("pk = :pk")
        .expressionAttributeValues(
            Map.of(":pk", AttributeValue.fromS(partition)))
        .build();
    dynamo.query(mine).join().items()
        .forEach(item -> dynamo.deleteItem(request -> request.tableName(TABLE)
            .key(Map.of("pk", item.get("pk"), "sk", item.get("sk")))).join());
  }
}
