package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.TaskSamples.TASK;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskFact.TaskAssigned;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClaimed;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoFormerCandidatesTest {

  private static final Instant REASSIGNED_AT = Instant
      .parse("2026-12-10T12:00:00Z");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoFormerCandidates formerCandidates = new DynamoFormerCandidates(
      dynamo.client, MockedDynamo.CONFIG);

  private TaskCandidates formerWith(TaskFact... recorded) {
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    for (TaskFact fact : recorded) {
      items.add(TaskActivityItem.of(WORKSPACE, TASK, fact, "e-1",
          TaskSamples.context(Actor.system(), "k-1")));
    }
    dynamo.queryPages(QueryResponse.builder().items(items).build());
    return await(
        formerCandidates.until(WORKSPACE, TASK, REASSIGNED_AT));
  }

  @Test
  void readsWhoAnsweredUntilTheReassignmentFromItsHistoryRecord() {
    TaskCandidates former = formerWith(
        new TaskAssigned(TaskSamples.occurrence("p-ana", "k-1"),
            List.of("PERSON#p-bruno"), List.of("ROLE#role-buyers")),
        new TaskClaimed(TaskSamples.occurrence("p-bruno", "k-2")));

    assertEquals(TaskCandidates.ofKeys(List.of("ROLE#role-buyers")), former);
    QueryRequest sent = dynamo.queries().get(0);
    assertTrue(sent.consistentRead());
    assertEquals("ACTIVITY#2026-12-10T12:00:00.000000000Z#",
        sent.expressionAttributeValues().get(":instant").s());
  }

  @Test
  void answersNobodyWhenTheRecordDoesNotSayIt() {
    TaskCandidates former = formerWith(
        new TaskAssigned(TaskSamples.occurrence("p-ana", "k-1"),
            List.of("PERSON#p-bruno"), List.of()));

    assertEquals(TaskCandidates.nobody(), former);
  }
}
