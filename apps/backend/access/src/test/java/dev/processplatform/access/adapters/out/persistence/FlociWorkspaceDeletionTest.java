package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.FreshReceipts.receipt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * A exclusão do workspace contra a tabela {@code process-platform-local-access}
 * do Floci, sem implantar nada: o workspace marcado e o item de outbox do
 * {@code workspace.deleted.v1} saem juntos, na mesma transação, e a exclusão
 * sobre uma leitura velha volta {@code conflict} sem gravar nenhum dos dois.
 * Cada teste usa um workspace novo, apagado no fim.
 *
 * <p>
 * WHY: um JUnit sem {@code @QuarkusTest}, como o {@code FlociPublisherTest}
 * do {@code board-consumer}, porque o que se prova é a transação do
 * adaptador; a rota e a autorização já têm os testes do recurso.
 */
@Tag("floci")
class FlociWorkspaceDeletionTest {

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
  private final String eventId = UUID.randomUUID().toString();
  private final WorkspaceId workspace = new WorkspaceId(
      "w-floci-" + UUID.randomUUID());
  private final RoleId administrator = new RoleId(
      "r-floci-" + UUID.randomUUID());
  private final DynamoWorkspaces workspaces = new DynamoWorkspaces(
      DynamoDbEnhancedAsyncClient.builder().dynamoDbClient(dynamo).build(),
      MockedDynamo.onTable(TABLE),
      new WorkspaceOutbox(Clock.systemUTC(), () -> eventId));

  @AfterEach
  void removeTheWorkspace() {
    remove(AccessTable.workspace(workspace), AccessTable.META);
    remove(AccessTable.workspace(workspace),
        AccessTable.ROLE_PREFIX + administrator.value());
    remove(outboxPartition(), "EVENT");
  }

  @Test
  void writesTheMarkedWorkspaceAndThePendingEventTogether() {
    Workspace read = created();

    Workspace deleted = await(workspaces.delete(read.markedDeleted(),
        fact(), receipt()));

    assertEquals(read.version() + 1, deleted.version());
    Map<String, AttributeValue> meta = item(AccessTable.workspace(workspace),
        AccessTable.META);
    assertTrue(meta.get("deleted").bool());
    assertFalse(meta.containsKey("gsi1pk"));
    assertNull(await(workspaces.find(workspace)));
    Map<String, AttributeValue> event = item(outboxPartition(), "EVENT");
    assertEquals("workspace.deleted.v1", event.get("type").s());
    assertEquals("WS#" + workspace.value() + "#OUTBOX",
        event.get("gsi3pk").s());
    assertEquals(Long.toString(deleted.version()),
        event.get("aggregateVersion").n());
    assertEquals("p-floci-ana", event.get("actor").s());
  }

  @Test
  void refusesAStaleDeletionWithoutWritingTheEvent() {
    Workspace read = created();
    await(workspaces.save(read.renamedTo("Renomeado no Floci"), receipt()));

    Uni<?> pending = workspaces.delete(read.markedDeleted(), fact(), receipt());
    AccessError refused = assertThrows(AccessError.class, () -> await(pending));

    assertEquals(AccessError.Code.CONFLICT, refused.code());
    assertTrue(item(outboxPartition(), "EVENT").isEmpty());
    assertFalse(item(AccessTable.workspace(workspace), AccessTable.META)
        .containsKey("deleted"));
  }

  private Workspace created() {
    await(workspaces.create(new Workspace(workspace, "Floci " + eventId),
        Role.administrator(administrator), receipt()));
    return await(workspaces.find(workspace));
  }

  private WorkspaceDeleted fact() {
    return new WorkspaceDeleted(workspace, new PersonId("p-floci-ana"),
        Instant.now(), "floci-" + eventId);
  }

  private String outboxPartition() {
    return "WS#" + workspace.value() + "#OUTBOX#" + eventId;
  }

  private Map<String, AttributeValue> item(String partition, String sort) {
    return awaited(dynamo.getItem(request -> request.tableName(TABLE)
        .consistentRead(true).key(key(partition, sort)))).item();
  }

  private void remove(String partition, String sort) {
    awaited(dynamo.deleteItem(
        request -> request.tableName(TABLE).key(key(partition, sort))));
  }

  private static Map<String, AttributeValue> key(String partition,
      String sort) {
    return Map.of(AccessTable.PARTITION_KEY, AttributeValue.fromS(partition),
        AccessTable.SORT_KEY, AttributeValue.fromS(sort));
  }

  private static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  private static <T> T awaited(CompletableFuture<T> pending) {
    return Uni.createFrom().completionStage(pending).await().atMost(PATIENCE);
  }
}
