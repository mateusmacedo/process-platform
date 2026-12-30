package dev.processplatform.process.adapters.out.persistence;

import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CLOCK;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CONFLICT;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.NONE;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.NOW;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.TABLE;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.WS;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.assertFails;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.canceled;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.page;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.receiptImage;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerChanges;
import dev.processplatform.process.core.domain.model.PartnerExtensions;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerType;
import dev.processplatform.process.core.domain.model.PartnerUse;
import dev.processplatform.process.core.domain.model.ProcessId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ReturnValuesOnConditionCheckFailure;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoPartnersTest {

  private static final PartnerId ID = new PartnerId("p-1");
  private static final Instant LATER = Instant.parse("2026-12-08T13:00:00Z");
  private static final String ACME_NAME = "WS#w-1#PARTNERNAME#entity#acme";

  private final MockedDynamo dynamo = new MockedDynamo();
  private DynamoPartners partners;

  @BeforeEach
  void connect() {
    DynamoReceipts receipts = new DynamoReceipts(dynamo.client, TABLE, CLOCK);
    partners = new DynamoPartners(dynamo.client, TABLE,
        new DynamoTransactions(dynamo.client, receipts));
  }

  private static PartnerExtensions freeForm() {
    Map<String, Object> address = new LinkedHashMap<>();
    address.put("cidade", "Recife");
    address.put("complemento", null);
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("cnpj", "00.000.000/0001-00");
    values.put("filiais", 3);
    values.put("limite", 1.5);
    values.put("ativo", true);
    values.put("contatos", Arrays.asList("ana@example.com", null));
    values.put("endereco", address);
    return PartnerExtensions.of(values);
  }

  private static Partner acme() {
    return Partner.create(ID, WS, PartnerType.ENTITY, "Acme",
        "Fornecedora de papel", freeForm(), NOW);
  }

  private static ProcessError.Code codeOf(Runnable failing) {
    return assertThrows(ProcessError.class, failing::run).code();
  }

  private static Partner renamed(Partner read) {
    return read.change(new PartnerChanges("Zeta", null, null), LATER);
  }

  private static String partitionOf(Map<String, AttributeValue> keys) {
    return keys.get("pk").s();
  }

  @Test
  void addsThePartnerAndReservesItsNameForTheType() {
    dynamo.acceptsWrites();

    await(partners.add(acme(), MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(3, actions.size());
    assertEquals(PartnerItems.partner(acme()),
        receiptImage(actions, "partner"));
    var item = actions.get(0).put().item();
    assertEquals("WS#w-1#PARTNER#p-1", partitionOf(item));
    assertEquals("PARTNER", item.get("sk").s());
    assertEquals("WS#w-1#PARTNERS", item.get("gsi1pk").s());
    assertEquals("TYPE#entity#NAME#acme#p-1", item.get("gsi1sk").s());
    assertEquals("attribute_not_exists(pk)",
        actions.get(0).put().conditionExpression());
    var reservation = actions.get(1).put();
    assertEquals(ACME_NAME, partitionOf(reservation.item()));
    assertEquals("NAME", reservation.item().get("sk").s());
    assertEquals("p-1", reservation.item().get("partnerId").s());
    assertEquals("attribute_not_exists(pk)",
        reservation.conditionExpression());
  }

  @Test
  void refusesANameAnotherPartnerOfTheTypeReserved() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED));

    ProcessError refused = assertFails(
        partners.add(acme(), MockedDynamo.CONTEXT));

    assertEquals(ProcessError.Code.CONFLICT, refused.code());
    assertTrue(refused.getMessage().contains("já tem esse nome"));
  }

  @Test
  void refusesAPartnerThatAlreadyExists() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE));

    ProcessError refused = assertFails(
        partners.add(acme(), MockedDynamo.CONTEXT));

    assertEquals(ProcessError.Code.CONFLICT, refused.code());
    assertEquals("O parceiro já existe.", refused.getMessage());
  }

  @Test
  void answersConflictWhenTheCreationOfThePartnerIsDisputed() {
    dynamo.refusesWrites(canceled(NONE, CONFLICT));

    ProcessError refused = assertFails(
        partners.add(acme(), MockedDynamo.CONTEXT));

    assertEquals(ProcessError.Code.CONFLICT, refused.code());
  }

  @Test
  void readsBackTheIdTheDescriptionAndTheExtensions() {
    Partner stored = acme();
    dynamo.reads(PartnerItems.partner(stored));

    Partner found = await(partners.find(WS, ID));

    assertEquals(stored, found);
    assertEquals(freeForm(), found.extensions());
    assertEquals(List.copyOf(freeForm().values().keySet()),
        List.copyOf(found.extensions().values().keySet()));
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void readsBackAPartnerWithoutDescriptionOrExtensions() {
    Partner stored = Partner.create(ID, WS, PartnerType.ROLE, "Banco", null,
        PartnerExtensions.none(), NOW);
    var item = PartnerItems.partner(stored);
    dynamo.reads(item);

    assertFalse(item.containsKey("description"));
    assertEquals(stored, await(partners.find(WS, ID)));
  }

  @Test
  void refusesAnItemItCannotRead() {
    var unknownType = new HashMap<>(PartnerItems.partner(acme()));
    unknownType.put("type", AttributeValue.fromS("empresa"));
    var brokenExtensions = new HashMap<>(PartnerItems.partner(acme()));
    brokenExtensions.put("extensionElements", AttributeValue.fromS("{"));

    assertThrows(IllegalStateException.class,
        () -> PartnerItems.partner(unknownType));
    assertThrows(IllegalStateException.class,
        () -> PartnerItems.partner(brokenExtensions));
  }

  @Test
  void answersNullForAMissingPartner() {
    dynamo.reads(null);

    assertNull(await(partners.find(WS, ID)));
  }

  @Test
  void listsThePartnersOfTheWorkspaceByTheNameIndex() {
    dynamo.queryPages(page(List.of(PartnerItems.partner(acme()))));

    List<Partner> listed = await(partners.list(WS));

    assertEquals(List.of(acme()), listed);
    var query = dynamo.queries().get(0);
    assertEquals("gsi1", query.indexName());
    assertEquals("gsi1pk = :listing", query.keyConditionExpression());
    assertEquals("WS#w-1#PARTNERS",
        query.expressionAttributeValues().get(":listing").s());
  }

  @Test
  void listsOnlyThePartnersOfTheAskedType() {
    dynamo.queryPages(page(List.of()));

    List<Partner> listed = await(partners.list(WS, PartnerType.ROLE));

    assertEquals(List.of(), listed);
    var query = dynamo.queries().get(0);
    assertEquals("gsi1pk = :listing AND begins_with(gsi1sk, :type)",
        query.keyConditionExpression());
    assertEquals("TYPE#role#",
        query.expressionAttributeValues().get(":type").s());
  }

  @Test
  void replacesThePartnerOverTheReadRevisionAndDropsTheDescription() {
    dynamo.acceptsWrites();
    Partner read = acme();
    Partner changed = read.change(new PartnerChanges(null, "", null), LATER);

    await(partners.replace(read, changed, MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(2, actions.size());
    assertEquals(PartnerItems.partner(changed),
        receiptImage(actions, "partner"));
    var update = actions.get(0).update();
    assertEquals("WS#w-1#PARTNER#p-1", partitionOf(update.key()));
    assertEquals("1",
        update.expressionAttributeValues().get(":was_revision").n());
    assertEquals("2", update.expressionAttributeValues().get(":revision").n());
    assertTrue(update.updateExpression().endsWith("REMOVE #description"));
  }

  @Test
  void movesTheNameReservationOnRename() {
    dynamo.acceptsWrites();
    Partner read = acme();

    await(partners.replace(read, renamed(read), MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(4, actions.size());
    assertEquals(PartnerItems.partner(renamed(read)),
        receiptImage(actions, "partner"));
    assertFalse(actions.get(0).update().updateExpression()
        .contains("REMOVE"));
    assertEquals("WS#w-1#PARTNERNAME#entity#zeta",
        partitionOf(actions.get(1).put().item()));
    assertEquals(ACME_NAME, partitionOf(actions.get(2).delete().key()));
  }

  @Test
  void refusesARenameToATakenNameAndAChangeOverAnOldRevision() {
    Partner read = acme();
    Partner renamed = renamed(read);
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));

    assertEquals(ProcessError.Code.CONFLICT,
        codeOf(() -> await(
            partners.replace(read, renamed, MockedDynamo.CONTEXT))));

    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> await(
            partners.replace(read, renamed, MockedDynamo.CONTEXT))));
  }

  @Test
  void removesThePartnerAndItsNameOverTheReadRevision() {
    dynamo.acceptsWrites();

    await(partners.remove(acme(), MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(3, actions.size());
    assertEquals(Map.of(), receiptImage(actions, "empty"));
    var delete = actions.get(0).delete();
    assertEquals("WS#w-1#PARTNER#p-1", partitionOf(delete.key()));
    assertEquals("#revision = :revision AND attribute_not_exists(#inUse)",
        delete.conditionExpression());
    assertEquals(Map.of("#revision", "revision", "#inUse", "inUse"),
        delete.expressionAttributeNames());
    assertEquals("1", delete.expressionAttributeValues().get(":revision").n());
    assertEquals(ACME_NAME, partitionOf(actions.get(1).delete().key()));
  }

  @Test
  void refusesARemovalOverAnOldRevisionOrInDispute() {
    dynamo.refusesWrites(canceledOver(inUse(renamed(acme()))));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> await(partners.remove(acme(), MockedDynamo.CONTEXT))));

    dynamo.refusesWrites(canceledOver(PartnerItems.partner(acme())));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> await(partners.remove(acme(), MockedDynamo.CONTEXT))));

    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> await(partners.remove(acme(), MockedDynamo.CONTEXT))));

    dynamo.refusesWrites(canceled(CONFLICT, NONE));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> await(partners.remove(acme(), MockedDynamo.CONTEXT))));
  }

  private static Map<String, AttributeValue> inUse(Partner partner) {
    Map<String, AttributeValue> item = new HashMap<>(
        PartnerItems.partner(partner));
    item.put("inUse", AttributeValue.fromBool(true));
    return item;
  }

  /** A recusa da transação, com o parceiro que ela viu gravado. */
  private static TransactionCanceledException canceledOver(
      Map<String, AttributeValue> stored) {
    return TransactionCanceledException.builder().message("canceled")
        .cancellationReasons(
            CancellationReason.builder().code(CONDITION_FAILED).item(stored)
                .build(),
            CancellationReason.builder().code(NONE).build())
        .build();
  }

  /**
   * A disputa: o parceiro foi lido livre, e uma publicação o marcou antes da
   * remoção. A marca não muda a revisão, e a recusa sai do item que a transação
   * devolveu, sem outra leitura.
   */
  @Test
  void refusesThePartnerThatCameIntoUseBetweenTheReadAndTheRemoval() {
    Partner readWhileFree = acme();
    dynamo.refusesWrites(canceledOver(inUse(readWhileFree)));

    assertEquals(ProcessError.Code.PARTNER_IN_USE,
        codeOf(
            () -> await(partners.remove(readWhileFree, MockedDynamo.CONTEXT))));

    assertEquals(ReturnValuesOnConditionCheckFailure.ALL_OLD,
        dynamo.transaction().transactItems().get(0).delete()
            .returnValuesOnConditionCheckFailure());
    verify(dynamo.client, never()).getItem(any(GetItemRequest.class));
  }

  @Test
  void readsBackThePartnerThatIsInUse() {
    dynamo.reads(inUse(acme()));

    assertEquals(acme(), await(partners.find(WS, ID)));
  }

  @Test
  void listsTheVersionsThatCiteThePartner() {
    ProcessId buying = new ProcessId("process-2");
    dynamo.queryPages(page(List.of(
        PartnerUsageItems.usage(WS, ID, buying, 1),
        PartnerUsageItems.usage(WS, ID, buying, 3))));

    List<PartnerUse> uses = await(partners.uses(WS, ID));

    assertEquals(List.of(new PartnerUse(buying, 1),
        new PartnerUse(buying, 3)), uses);
    var query = dynamo.queries().get(0);
    assertEquals("pk = :pk AND begins_with(sk, :prefix)",
        query.keyConditionExpression());
    assertEquals("WS#w-1#PARTNER#p-1",
        query.expressionAttributeValues().get(":pk").s());
    assertEquals("USAGE#",
        query.expressionAttributeValues().get(":prefix").s());
    assertTrue(query.consistentRead());
  }

  /** A versão publicada antes do índice não gravou uso nenhum. */
  @Test
  void aPartnerWithoutUsageItemsIsUsedByNone() {
    dynamo.queryPages(page(List.of()));

    assertEquals(List.of(), await(partners.uses(WS, ID)));
  }
}
