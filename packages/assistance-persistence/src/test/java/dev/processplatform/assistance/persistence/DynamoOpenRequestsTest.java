package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.OpenRequests;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.support.MovingClock;

class DynamoOpenRequestsTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoOpenRequests store = new DynamoOpenRequests(
      dynamo.client, new TableName("assistance"),
      new MovingClock(Scenario.NOW));

  @Test
  void findsNoRequestForWhoeverNeverAsked() {
    dynamo.noItem();

    assertEquals(OpenRequests.none(), read());
    assertTrue(dynamo.read().consistentRead());
    assertEquals("OPEN#p-ana", dynamo.read().key().get("sk").s());
  }

  @Test
  void readsBackTheRequestsItSaved() {
    dynamo.writes();
    OpenRequests open = new OpenRequests(
        Map.of(new SuggestionId("s-1"), Scenario.NOW.plusSeconds(120)), 1);

    assertTrue(save(open));
    dynamo.item(dynamo.put().item());

    assertEquals(open, read());
  }

  @Test
  void keepsTheRecordForADayAfterTheLastDeadline() {
    dynamo.writes();

    save(new OpenRequests(Map.of(new SuggestionId("s-1"),
        Scenario.NOW.plusSeconds(120), new SuggestionId("s-2"),
        Scenario.NOW.plusSeconds(60)), 1));

    assertEquals(
        Scenario.NOW.plusSeconds(120).plus(Duration.ofDays(1))
            .getEpochSecond(),
        Long.parseLong(dynamo.put().item().get("expiresAt").n()));
  }

  @Test
  void savesTheFirstRecordOnlyWhenThereIsNone() {
    dynamo.writes();

    save(new OpenRequests(Map.of(), 1));

    assertEquals("attribute_not_exists(pk)",
        dynamo.put().conditionExpression());
  }

  @Test
  void savesTheNextOnesOnlyOverThePreviousVersion() {
    dynamo.writes();

    save(new OpenRequests(Map.of(), 4));

    assertEquals("#version = :previous", dynamo.put().conditionExpression());
    assertEquals("3", dynamo.put().expressionAttributeValues()
        .get(":previous").n());
  }

  @Test
  void saysThatAnotherWriteCameFirst() {
    dynamo.refusesTheCondition();

    assertFalse(save(new OpenRequests(Map.of(), 2)));
  }

  private OpenRequests read() {
    return awaitResult(store.of(Scenario.WORKSPACE, FakeGrants.ANA));
  }

  private boolean save(OpenRequests requests) {
    return awaitResult(
        store.save(Scenario.WORKSPACE, FakeGrants.ANA, requests));
  }
}
