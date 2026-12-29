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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.GraphHash;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerUse;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.Revision;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.VersionSummary;
import dev.processplatform.process.core.domain.model.VersionUses;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Semantics;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;

class DynamoVersionsTest {

  private static final ProcessId ID = new ProcessId("p-1");
  private static final DraftRevisionId SOURCE = new DraftRevisionId("r-1");
  private static final VersionUses NOTHING_USED = new VersionUses(Set.of(),
      Set.of());

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DraftDocuments documents = mock(DraftDocuments.class);
  private DynamoVersions versions;

  @BeforeEach
  void connect() {
    DynamoReceipts receipts = new DynamoReceipts(dynamo.client, TABLE, CLOCK);
    versions = new DynamoVersions(dynamo.client, TABLE,
        new DynamoTransactions(dynamo.client, receipts), documents, CLOCK);
  }

  private static ProcessSummary read(int latestVersion) {
    DraftRevision draft = new DraftRevision(SOURCE, 1, ANA, NOW,
        GraphHash.of(Graph.empty()));
    return new ProcessSummary(new ProcessDefinition(ID, WS, "Admissão", null,
        false, 1, latestVersion, new Revision(2)), draft, NOW);
  }

  private static ProcessDefinition.Published published(ProcessSummary read) {
    return read.definition().publish(read.draftRevision(), Graph.empty(),
        Optional.empty(), ANA, NOW);
  }

  private static ProcessError.Code codeOf(Runnable failing) {
    return assertThrows(ProcessError.class, failing::run).code();
  }

  @Test
  void findsAVersionWithTheGraphOfItsSourceRevision() {
    ProcessSummary read = read(0);
    var version = VersionItems.version(WS, ID, published(read).version(),
        SOURCE);
    dynamo.reads(version);
    when(documents.find(WS, ID, SOURCE)).thenReturn(Uni.createFrom()
        .item(new ProcessDocument(Graph.empty(), "{\"version\":2}")));

    StoredVersion found = await(versions.find(WS, ID, 1));

    assertEquals(1, found.version().number());
    assertEquals(SOURCE, found.sourceRevision());
    assertEquals("{\"version\":2}", found.document());
    assertEquals("VERSION#0000000001", dynamo.get().key().get("sk").s());
  }

  @Test
  void answersNullForAMissingVersion() {
    dynamo.reads(null);

    assertNull(await(versions.find(WS, ID, 7)));
  }

  @Test
  void listsTheVersionsNewestFirstWithoutReadingTheGraphs() {
    var item = VersionItems.version(WS, ID, published(read(0)).version(),
        SOURCE);
    dynamo.queryPages(page(List.of(item)));

    List<VersionSummary> listed = await(versions.list(WS, ID));

    assertEquals(1, listed.size());
    assertTrue(listed.get(0).isActive());
    assertFalse(dynamo.queries().get(0).scanIndexForward());
  }

  @Test
  void publishesTheVersionTheMarkAndThePointerTogether() {
    dynamo.acceptsWrites();
    ProcessSummary read = read(0);

    VersionSummary summary = await(versions.publish(read, published(read),
        SOURCE, NOTHING_USED, CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(4, actions.size());
    var pointer = actions.get(0).update();
    assertEquals("0", pointer.expressionAttributeValues()
        .get(":was_latestVersion").n());
    assertEquals("r-1", pointer.expressionAttributeValues()
        .get(":was_draftRevisionId").s());
    assertEquals("VERSION#0000000001",
        actions.get(1).put().item().get("sk").s());
    assertEquals("PUBLISHED#r-1", actions.get(2).put().item().get("sk").s());
    assertEquals("WS#w-1#IDEMPOTENCY#p-ana#key-1",
        actions.get(3).put().item().get("pk").s());
    assertEquals(1, summary.number());
    assertEquals(SOURCE, summary.sourceRevision());
  }

  @Test
  void writesTheUsageOfEachConnectionAndMarksItInTheSameTransaction() {
    dynamo.acceptsWrites();
    ProcessSummary read = read(0);

    await(versions.publish(read, published(read), SOURCE,
        new VersionUses(Set.of(new ConnectionId("c-2"),
            new ConnectionId("c-1")), Set.of()),
        CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(8, actions.size());
    var usage = actions.get(3).put().item();
    assertEquals("WS#w-1#CONNECTION#c-1", usage.get("pk").s());
    assertEquals("USAGE#p-1#0000000001", usage.get("sk").s());
    var mark = actions.get(4).update();
    assertEquals("WS#w-1#CONNECTION#c-1", mark.key().get("pk").s());
    assertEquals("CONNECTION", mark.key().get("sk").s());
    assertEquals("attribute_exists(pk)", mark.conditionExpression());
    assertTrue(mark.expressionAttributeValues().get(":inUse").bool());
    assertEquals("WS#w-1#CONNECTION#c-2",
        actions.get(5).put().item().get("pk").s());
    assertEquals("WS#w-1#IDEMPOTENCY#p-ana#key-1",
        actions.get(7).put().item().get("pk").s());
  }

  @Test
  void refusesThePublicationWhenAConnectionOfTheVersionIsGone() {
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, NONE, CONDITION_FAILED,
        NONE));
    ProcessSummary read = read(0);

    assertEquals(ProcessError.Code.CONFLICT, codeOf(
        () -> await(versions.publish(read, published(read), SOURCE,
            new VersionUses(Set.of(new ConnectionId("c-1")), Set.of()),
            CONTEXT))));
  }

  @Test
  void writesTheUsageOfEachPartnerAfterTheConnections() {
    dynamo.acceptsWrites();
    ProcessSummary read = read(0);

    await(versions.publish(read, published(read), SOURCE,
        new VersionUses(Set.of(new ConnectionId("c-1")),
            Set.of(new PartnerId("pe-2"), new PartnerId("pe-1"))),
        CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(10, actions.size());
    var usage = actions.get(5).put().item();
    assertEquals("WS#w-1#PARTNER#pe-1", usage.get("pk").s());
    assertEquals("USAGE#p-1#0000000001", usage.get("sk").s());
    assertEquals(new PartnerUse(ID, 1), PartnerUsageItems.use(usage));
    var mark = actions.get(6).update();
    assertEquals("WS#w-1#PARTNER#pe-1", mark.key().get("pk").s());
    assertEquals("PARTNER", mark.key().get("sk").s());
    assertEquals("attribute_exists(pk)", mark.conditionExpression());
    assertTrue(mark.expressionAttributeValues().get(":inUse").bool());
    assertEquals("WS#w-1#PARTNER#pe-2",
        actions.get(7).put().item().get("pk").s());
    assertEquals("WS#w-1#IDEMPOTENCY#p-ana#key-1",
        actions.get(9).put().item().get("pk").s());
  }

  @Test
  void refusesThePublicationWhenAPartnerOfTheVersionIsGone() {
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, NONE, NONE, NONE,
        CONDITION_FAILED, NONE));
    ProcessSummary read = read(0);
    VersionUses uses = new VersionUses(Set.of(new ConnectionId("c-1")),
        Set.of(new PartnerId("pe-1")));

    ProcessError refused = assertFails(
        versions.publish(read, published(read), SOURCE, uses, CONTEXT));

    assertEquals(ProcessError.Code.CONFLICT, refused.code());
    assertTrue(refused.getMessage().startsWith("Um parceiro citado"));
  }

  @Test
  void refusesBeforeWritingTheVersionThatDoesNotFitInATransaction() {
    dynamo.acceptsWrites();
    ProcessSummary read = read(0);

    ProcessError refused = assertFails(versions.publish(read, published(read),
        SOURCE, using(24, 25), CONTEXT));
    await(versions.publish(read, published(read), SOURCE, using(24, 24),
        CONTEXT));

    assertEquals(ProcessError.Code.INVALID_GRAPH, refused.code());
    assertEquals("version-uses-limit", refused.issues().get(0).code());
    assertEquals(100, dynamo.transaction().transactItems().size());
  }

  private static VersionUses using(int connections, int partners) {
    Set<ConnectionId> cited = new HashSet<>();
    for (int index = 0; index < connections; index++) {
      cited.add(new ConnectionId("c-" + index));
    }
    Set<PartnerId> citedPartners = new HashSet<>();
    for (int index = 0; index < partners; index++) {
      citedPartners.add(new PartnerId("pe-" + index));
    }
    return new VersionUses(cited, citedPartners);
  }

  @Test
  void refusesARevisionThatAlreadyBecameAVersion() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, CONDITION_FAILED,
        CONDITION_FAILED, NONE));
    ProcessSummary read = read(0);

    assertEquals(ProcessError.Code.REVISION_ALREADY_PUBLISHED, codeOf(
        () -> await(
            versions.publish(read, published(read), SOURCE, NOTHING_USED,
                CONTEXT))));
  }

  @Test
  void refusesAPublicationOverAChangedDefinition() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE, NONE));
    ProcessSummary read = read(0);

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, codeOf(
        () -> await(
            versions.publish(read, published(read), SOURCE, NOTHING_USED,
                CONTEXT))));
  }

  @Test
  void reportsADisputedPublicationAsAStaleRead() {
    dynamo.refusesWrites(canceled(CONFLICT, NONE, NONE, NONE));
    ProcessSummary read = read(0);

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, codeOf(
        () -> await(
            versions.publish(read, published(read), SOURCE, NOTHING_USED,
                CONTEXT))));
  }

  @Test
  void answersTheFirstVersionWhenAnotherRequestWithTheSameKeyWrote() {
    ProcessSummary read = read(0);
    var item = VersionItems.version(WS, ID, published(read).version(),
        SOURCE);
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, CONDITION_FAILED));
    dynamo.reads(ReceiptItems.write(TABLE.value(), WS, CONTEXT, item, NOW)
        .put().item());

    VersionSummary answered = await(versions.publish(read, published(read),
        SOURCE, NOTHING_USED, CONTEXT));

    assertEquals(VersionItems.summary(item), answered);
  }

  @Test
  void deactivatesTheVersionOnlyWhenItExists() {
    when(dynamo.client.updateItem(any(UpdateItemRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(UpdateItemResponse.builder().build()));

    await(versions.deactivate(WS, ID, 1));

    var captor = org.mockito.ArgumentCaptor.forClass(UpdateItemRequest.class);
    verify(dynamo.client).updateItem(captor.capture());
    assertEquals("attribute_exists(pk)",
        captor.getValue().conditionExpression());
    assertEquals("deactivated", captor.getValue().expressionAttributeValues()
        .get(":state").s());
  }

  @Test
  void refusesToDeactivateAMissingVersion() {
    when(dynamo.client.updateItem(any(UpdateItemRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            ConditionalCheckFailedException.builder().message("x").build()));

    assertEquals(ProcessError.Code.NOT_FOUND,
        codeOf(() -> await(versions.deactivate(WS, ID, 9))));
  }

  @Test
  void readsADeactivatedVersionAsInactive() {
    ProcessSummary read = read(0);
    var item = new java.util.HashMap<>(VersionItems.version(WS, ID,
        published(read).version().deactivate(), SOURCE));

    assertFalse(VersionItems.summary(item).isActive());
  }

  @Test
  void writesTheSemanticsTheVersionWasPublishedWith() {
    var item = VersionItems.version(WS, ID, published(read(0)).version(),
        SOURCE);

    assertEquals(String.valueOf(Semantics.CURRENT.number()),
        item.get("semantics").n());
    assertEquals(Semantics.CURRENT, VersionItems.summary(item).semantics());
  }

  @Test
  void readsAVersionWrittenBeforeTheSemanticsAsTheFirst() {
    ProcessSummary read = read(0);
    var item = new java.util.HashMap<>(VersionItems.version(WS, ID,
        published(read).version(), SOURCE));
    item.remove("semantics");

    assertEquals(Semantics.FIRST, VersionItems.summary(item).semantics());
    assertEquals(Semantics.FIRST,
        VersionItems.version(item, Graph.empty()).semantics());
  }
}
