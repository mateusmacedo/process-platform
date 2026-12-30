package dev.processplatform.integration.persistence;

import static dev.processplatform.integration.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;

class DynamoWorkspaceClosuresTest {

  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Map<String, AttributeValue> KEY = Map.of("pk",
      AttributeValue.fromS("WS#w-1"), "sk", AttributeValue.fromS("CLOSED"));

  private final DynamoDbAsyncClient dynamo = mock(DynamoDbAsyncClient.class);
  private final DynamoWorkspaceClosures closures = new DynamoWorkspaceClosures(
      dynamo, new TableName("closures-test"));

  private static WorkspaceClosure closure() {
    return new WorkspaceClosure(WORKSPACE, new PersonId("p-9"), "evt-1",
        Instant.parse("2026-12-17T12:00:00Z"));
  }

  private void putAnswers(CompletableFuture<PutItemResponse> answer) {
    when(dynamo.putItem(any(PutItemRequest.class))).thenReturn(answer);
  }

  private void getAnswers(GetItemResponse answer) {
    when(dynamo.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(answer));
  }

  @Test
  void writesTheMarkOnlyWhenTheWorkspaceHasNone() {
    putAnswers(CompletableFuture
        .completedFuture(PutItemResponse.builder().build()));

    closures.markClosed(closure()).await().atMost(PATIENCE);

    ArgumentCaptor<PutItemRequest> put = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo).putItem(put.capture());
    assertEquals("closures-test", put.getValue().tableName());
    assertEquals("WS#w-1", put.getValue().item().get("pk").s());
    assertEquals("CLOSED", put.getValue().item().get("sk").s());
    assertEquals("evt-1", put.getValue().item().get("eventId").s());
    assertEquals("attribute_not_exists(pk)",
        put.getValue().conditionExpression());
  }

  @Test
  void acceptsTheRepeatedMark() {
    putAnswers(CompletableFuture.failedFuture(
        ConditionalCheckFailedException.builder().message("já há").build()));

    closures.markClosed(closure()).await().atMost(PATIENCE);
  }

  @Test
  void failsWhenTheTableCannotBeWritten() {
    putAnswers(CompletableFuture
        .failedFuture(new IllegalStateException("sem resposta")));

    Uni<Void> writing = closures.markClosed(closure());

    assertThrows(IllegalStateException.class, () -> await(writing));
  }

  @Test
  void readsTheMarkOfTheWorkspaceStronglyConsistent() {
    getAnswers(GetItemResponse.builder().item(KEY).build());

    assertTrue(closures.isClosed(WORKSPACE).await().atMost(PATIENCE));

    ArgumentCaptor<GetItemRequest> get = ArgumentCaptor
        .forClass(GetItemRequest.class);
    verify(dynamo).getItem(get.capture());
    assertEquals(KEY, get.getValue().key());
    assertTrue(get.getValue().consistentRead());
  }

  @Test
  void answersOpenForAWorkspaceWithoutMark() {
    getAnswers(GetItemResponse.builder().build());

    assertFalse(closures.isClosed(WORKSPACE).await().atMost(PATIENCE));
  }
}
