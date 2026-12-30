package dev.processplatform.process.adapters.out.persistence;

import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.ANA;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CLOCK;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CONFLICT;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.NONE;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.NOW;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.TABLE;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.WS;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.assertFails;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.canceled;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.page;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.StoredSampleSet;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;

class DynamoSampleSetsTest {

  private static final ProcessId PROCESS = new ProcessId("p-1");
  private static final String CONTENT = "{\"answers\":\"segredo\"}";
  private static final Instant EXPIRED = NOW.minus(SampleSet.LIFETIME);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoSampleSets sets = new DynamoSampleSets(dynamo.client,
      TABLE, new DynamoTransactions(dynamo.client,
          new DynamoReceipts(dynamo.client, TABLE, CLOCK)),
      CLOCK);

  private static SampleSet set(String id, String name, Instant updatedAt,
      long revision) {
    return new SampleSet(new SampleSetId(id), WS, PROCESS, name, ANA,
        updatedAt, revision);
  }

  private static StoredSampleSet stored(SampleSet set) {
    return new StoredSampleSet(set, CONTENT);
  }

  private static List<Map<String, AttributeValue>> rows(int total,
      Instant updatedAt) {
    return IntStream.range(0, total).mapToObj(index -> SampleSetItems
        .stored(stored(set("s-" + index, "N " + index, updatedAt, 1))))
        .toList();
  }

  private void existing(List<Map<String, AttributeValue>> rows,
      Map<String, AttributeValue> counter) {
    dynamo.reads(counter);
    dynamo.queryPages(page(rows));
    dynamo.acceptsWrites();
  }

  private List<TransactWriteItem> written() {
    return dynamo.transaction().transactItems();
  }

  private void add() {
    await(sets.add(stored(set("s-new", "Novo", NOW, 1)), CONTEXT));
  }

  @Test
  void writesTheSetTheNameTheCounterAndTheReceiptTogether() {
    existing(List.of(), null);

    add();

    List<TransactWriteItem> actions = written();
    assertEquals(4, actions.size());
    assertEquals(CONTENT, actions.get(0).put().item().get("content").s());
    assertEquals("attribute_not_exists(pk)",
        actions.get(2).update().conditionExpression());
    assertFalse(actions.get(3).put().item().toString().contains("segredo"));
  }

  @Test
  void requiresTheCounterItReadWhenTheProcessAlreadyHasOne() {
    existing(List.of(), Map.of("created", AttributeValue.fromN("3")));

    add();

    assertTrue(written().get(2).update().expressionAttributeValues().values()
        .contains(AttributeValue.fromN("3")));
    assertTrue(written().get(2).update().expressionAttributeValues().values()
        .contains(AttributeValue.fromN("4")));
  }

  @Test
  void refusesTheSetAboveTheMaximumWithoutWriting() {
    existing(rows(SampleSet.MAX_PER_PROCESS, NOW), null);

    ProcessError error = assertFails(
        sets.add(stored(set("s-new", "Novo", NOW, 1)), CONTEXT));

    assertEquals(ProcessError.sampleSetLimitReached("x").code(), error.code());
    verify(dynamo.client, never())
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @Test
  void doesNotCountTheExpiredSets() {
    existing(rows(SampleSet.MAX_PER_PROCESS, EXPIRED), null);

    add();

    assertEquals(4, written().size());
  }

  @Test
  void treatsAnExpiredSetAsAbsentInTheListAndTheLookup() {
    existing(rows(2, EXPIRED),
        SampleSetItems.stored(stored(set("s-1", "Um", EXPIRED, 1))));

    assertTrue(await(sets.list(WS, PROCESS)).isEmpty());
    assertNull(await(sets.find(WS, PROCESS, new SampleSetId("s-1"))));
  }

  @Test
  void listsAndFindsTheSetThatStillCounts() {
    Instant almost = EXPIRED.plus(Duration.ofSeconds(1));
    StoredSampleSet alive = stored(set("s-1", "Um", almost, 1));
    existing(List.of(SampleSetItems.stored(alive)),
        SampleSetItems.stored(alive));

    assertEquals(List.of(alive.set()), await(sets.list(WS, PROCESS)));
    assertEquals(alive, await(sets.find(WS, PROCESS, alive.set().id())));
  }

  @Test
  void namesTheDisputeOfTheNameAndOfTheCounter() {
    existing(List.of(), null);
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE, NONE));
    ProcessError name = assertFails(
        sets.add(stored(set("s-new", "Novo", NOW, 1)), CONTEXT));
    dynamo.queryPages(page(List.of()));
    dynamo.refusesWrites(canceled(NONE, NONE, CONDITION_FAILED, NONE));
    ProcessError counter = assertFails(
        sets.add(stored(set("s-new", "Novo", NOW, 1)), CONTEXT));

    assertEquals(ProcessError.sampleSetNameTaken("x").code(), name.code());
    assertEquals(ProcessError.conflict("x").code(), counter.code());
  }

  @Test
  void answersConflictWhenTheCreationOfTheSetIsDisputed() {
    existing(List.of(), null);
    dynamo.refusesWrites(canceled(NONE, NONE, CONFLICT, NONE));

    ProcessError error = assertFails(
        sets.add(stored(set("s-new", "Novo", NOW, 1)), CONTEXT));

    assertEquals(ProcessError.conflict("x").code(), error.code());
  }

  @Test
  void reportsADisputedReplacementAsAStaleRead() {
    dynamo.refusesWrites(canceled(CONFLICT, NONE, NONE));

    ProcessError error = assertFails(sets.replace(set("s-1", "Um", NOW, 1),
        stored(set("s-1", "Um", NOW, 2)), CONTEXT));

    assertEquals(ProcessError.preconditionFailed("x").code(), error.code());
  }

  @Test
  void letsTheSetWriteItsOwnNameReservationAgain() {
    dynamo.acceptsWrites();

    await(sets.replace(set("s-1", "Um", NOW, 1),
        stored(set("s-1", "Um", NOW, 2)), CONTEXT));

    var reservation = written().get(1).put();
    assertEquals(
        "attribute_not_exists(pk) OR #expiresAt <= :now OR #id = :id",
        reservation.conditionExpression());
    assertEquals("s-1", reservation.expressionAttributeValues().get(":id").s());
    assertEquals(SampleSetItems.ID,
        reservation.expressionAttributeNames().get("#id"));
  }

  @Test
  void releasesTheOldNameOnlyWhenTheNameChanges() {
    dynamo.acceptsWrites();
    SampleSet read = set("s-1", "Um", NOW, 1);

    await(sets.replace(read, stored(set("s-1", "Dois", NOW, 2)), CONTEXT));

    List<TransactWriteItem> actions = written();
    assertEquals(4, actions.size());
    assertEquals("1", actions.get(0).put().expressionAttributeValues()
        .get(":revision").n());
    assertNotNull(actions.get(2).delete());
  }

  @Test
  void keepsTheNameWhenOnlyTheContentChanges() {
    dynamo.acceptsWrites();

    await(sets.replace(set("s-1", "Um", NOW, 1),
        stored(set("s-1", "Um", NOW, 2)), CONTEXT));

    assertEquals(3, written().size());
  }

  @Test
  void refusesToReplaceASetThatChangedSinceItWasRead() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    ProcessError error = assertFails(sets.replace(set("s-1", "Um", NOW, 1),
        stored(set("s-1", "Um", NOW, 2)), CONTEXT));

    assertEquals(ProcessError.preconditionFailed("x").code(), error.code());
  }

  @Test
  void removesTheSetAtItsRevisionAndReleasesTheName() {
    dynamo.acceptsWrites();

    await(sets.remove(set("s-1", "Um", NOW, 7), CONTEXT));

    List<TransactWriteItem> actions = written();
    assertEquals("7", actions.get(0).delete().expressionAttributeValues()
        .get(":revision").n());
    assertNotNull(actions.get(1).delete());
  }
}
