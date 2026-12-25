package dev.processplatform.process.adapters.out.persistence;

import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CLOCK;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CONFLICT;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.NONE;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.NOW;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.TABLE;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.WS;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.canceled;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.page;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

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

    await(partners.add(acme()));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(2, actions.size());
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

    ProcessError refused = assertThrows(ProcessError.class,
        () -> await(partners.add(acme())));

    assertEquals(ProcessError.Code.CONFLICT, refused.code());
    assertTrue(refused.getMessage().contains("já tem esse nome"));
  }

  @Test
  void refusesAPartnerThatAlreadyExists() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE));

    ProcessError refused = assertThrows(ProcessError.class,
        () -> await(partners.add(acme())));

    assertEquals(ProcessError.Code.CONFLICT, refused.code());
    assertEquals("O parceiro já existe.", refused.getMessage());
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

    await(partners.replace(read, changed));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(1, actions.size());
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

    await(partners.replace(read, renamed(read)));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(3, actions.size());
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
        codeOf(() -> await(partners.replace(read, renamed))));

    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> await(partners.replace(read, renamed))));
  }

  @Test
  void removesThePartnerAndItsNameOverTheReadRevision() {
    dynamo.acceptsWrites();

    await(partners.remove(acme()));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(2, actions.size());
    var delete = actions.get(0).delete();
    assertEquals("WS#w-1#PARTNER#p-1", partitionOf(delete.key()));
    assertEquals("#revision = :revision", delete.conditionExpression());
    assertEquals("revision",
        delete.expressionAttributeNames().get("#revision"));
    assertEquals("1", delete.expressionAttributeValues().get(":revision").n());
    assertEquals(ACME_NAME, partitionOf(actions.get(1).delete().key()));
  }

  @Test
  void refusesARemovalOverAnOldRevisionOrInDispute() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> await(partners.remove(acme()))));

    dynamo.refusesWrites(canceled(CONFLICT, NONE));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> await(partners.remove(acme()))));
  }
}
