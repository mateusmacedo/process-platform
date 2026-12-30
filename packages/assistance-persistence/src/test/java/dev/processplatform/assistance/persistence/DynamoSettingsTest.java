package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

class DynamoSettingsTest {

  private static final AssistanceSettings ENABLED = Scenario
      .enabled(Scenario.WORKSPACE);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoSettings settings = new DynamoSettings(dynamo.client,
      new TableName("assistance"));

  private static final ReceiptScope SCOPE = new ReceiptScope("w-1#p-1",
      new IdempotencyKey("put-1"));

  @Test
  void isOffForAWorkspaceThatNeverChangedIt() {
    dynamo.noItem();

    AssistanceSettings read = awaitResult(settings.of(Scenario.WORKSPACE));

    assertEquals(AssistanceSettings.untouched(Scenario.WORKSPACE), read);
  }

  @Test
  void readsBackWhatItSaved() {
    dynamo.writes();
    awaitResult(save(ENABLED));
    dynamo.item(dynamo.writtenFirst().item());

    assertEquals(ENABLED, awaitResult(settings.of(Scenario.WORKSPACE)));
    assertTrue(dynamo.read().consistentRead());
  }

  @Test
  void readsBackSettingsThatNeverHadAProvider() {
    AssistanceSettings off = AssistanceSettings.untouched(Scenario.WORKSPACE)
        .change(false, null, 0, ENABLED.changedBy(), Scenario.NOW);
    dynamo.writes();
    awaitResult(save(off));
    dynamo.item(dynamo.writtenFirst().item());

    assertEquals(off, awaitResult(settings.of(Scenario.WORKSPACE)));
  }

  @Test
  void savesTheFirstChangeOnlyWhenThereIsNone() {
    dynamo.writes();

    awaitResult(save(ENABLED));

    assertEquals("attribute_not_exists(pk)",
        dynamo.writtenFirst().condition());
  }

  @Test
  void savesTheNextChangesOnlyOverTheRevisionTheyWereMadeFrom() {
    dynamo.writes();

    awaitResult(save(Scenario.disabled(ENABLED, Scenario.NOW)));

    assertEquals("#revision = :previous", dynamo.writtenFirst().condition());
    assertEquals("1", dynamo.writtenFirst().values()
        .get(":previous").n());
  }

  @Test
  void refusesAChangeMadeFromAnOldRevision() {
    dynamo.refusesTheCondition();
    Uni<Void> saved = save(ENABLED);

    AssistanceError error = assertThrows(AssistanceError.class,
        () -> awaitResult(saved));

    assertEquals(AssistanceError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void writesTheReceiptWithTheChangeAndOnlyOnce() {
    dynamo.writes();

    awaitResult(save(ENABLED));

    MockedDynamo.Written receipt = dynamo.written();
    assertEquals("attribute_not_exists(pk)", receipt.condition());
    assertEquals("hash-1", receipt.item().get("requestHash").s());
    assertEquals(String.valueOf(ENABLED.changedAt()
        .plus(Receipts.DEFAULT_LIFETIME).getEpochSecond()),
        receipt.item().get(AssistanceTable.TTL).n());
    assertEquals(3, dynamo.transaction().transactItems().size());
  }

  @Test
  void readsBackTheReceiptItWrote() {
    dynamo.writes();
    awaitResult(save(ENABLED));
    dynamo.item(dynamo.written().item());

    Receipt receipt = awaitResult(
        settings.receiptOf(Scenario.WORKSPACE, SCOPE));

    assertEquals("hash-1", receipt.requestHash());
    assertEquals(ENABLED, receipt.result(AssistanceSettings.class));
    assertTrue(dynamo.read().consistentRead());
  }

  @Test
  void findsNoReceiptForAKeyNeverUsed() {
    dynamo.noItem();

    assertNull(awaitResult(settings.receiptOf(Scenario.WORKSPACE, SCOPE)));
  }

  private Uni<Void> save(AssistanceSettings changed) {
    return settings.save(changed, new NewReceipt(SCOPE, "hash-1", changed));
  }
}
