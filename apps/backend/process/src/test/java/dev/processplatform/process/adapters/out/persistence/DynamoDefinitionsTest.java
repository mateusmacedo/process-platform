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
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.canceled;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.page;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.receiptImage;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.summary;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.GraphHash;
import dev.processplatform.process.core.domain.model.Page;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessNames;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.graph.domain.model.Graph;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import dev.processplatform.process.core.domain.model.ProcessId;

class DynamoDefinitionsTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private DynamoDefinitions definitions;

  @BeforeEach
  void connect() {
    DynamoReceipts receipts = new DynamoReceipts(dynamo.client, TABLE, CLOCK);
    definitions = new DynamoDefinitions(dynamo.client, TABLE,
        new DynamoTransactions(dynamo.client, receipts), CLOCK);
  }

  private static Map<String, AttributeValue> row(ProcessSummary summary) {
    return ProcessItems.definition(summary, summary.definition().revision());
  }

  private static ProcessError.Code codeOf(Runnable failing) {
    return assertThrows(ProcessError.class, failing::run).code();
  }

  @Test
  void findsTheDefinitionWithAStrongRead() {
    ProcessSummary stored = summary("p-1", "Admissão", 3, 1);
    dynamo.reads(row(stored));

    ProcessSummary found = await(definitions.find(WS, stored.id()));

    assertEquals(stored, found);
    assertTrue(dynamo.get().consistentRead());
    assertEquals("WS#w-1#PROCESS#p-1", dynamo.get().key().get("pk").s());
  }

  @Test
  void answersNullForAMissingDefinition() {
    dynamo.reads(null);

    assertNull(await(definitions.find(WS, summary("p-1", "A", 1, 0).id())));
  }

  @Test
  void keepsTheDescriptionAbsentWhenThereIsNone() {
    ProcessSummary stored = new ProcessSummary(
        new ProcessDefinition(summary("p-1", "A", 1, 0).id(), WS, "A", null,
            true, 2, 0, summary("p-1", "A", 1, 0).definition().revision()),
        summary("p-1", "A", 1, 0).draftRevision(), NOW);
    dynamo.reads(row(stored));

    ProcessSummary found = await(definitions.find(WS, stored.id()));

    assertNull(found.definition().description());
    assertTrue(found.definition().archived());
  }

  @Test
  void listsAPageFromTheNameIndexWithTheCursorOfTheLastKey() {
    ProcessSummary alfa = summary("p-1", "Alfa", 1, 0);
    dynamo.queryPages(QueryResponse.builder().items(List.of(row(alfa)))
        .lastEvaluatedKey(Map.of("pk", AttributeValue.fromS("a"), "sk",
            AttributeValue.fromS("b"), "gsi1pk",
            AttributeValue.fromS("WS#w-1#PROCESSES#ACTIVE"), "gsi1sk",
            AttributeValue.fromS("c")))
        .build());

    Page<ProcessSummary> first = await(definitions.list(WS, false, null));

    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi1", sent.indexName());
    assertEquals(50, sent.limit());
    assertEquals("WS#w-1#PROCESSES#ACTIVE",
        sent.expressionAttributeValues().get(":listing").s());
    assertEquals(List.of(alfa), first.items());
    assertNotNull(first.nextCursor());
  }

  @Test
  void continuesTheListFromTheCursor() {
    dynamo.queryPages(page(List.of()));

    Page<ProcessSummary> last = await(definitions.list(WS, true,
        ProcessCursorsTest.cursorFor("WS#w-1#PROCESSES#ARCHIVED")));

    assertNull(last.nextCursor());
    assertEquals("c", dynamo.queries().get(0).exclusiveStartKey()
        .get("gsi1sk").s());
  }

  @Test
  void refusesACursorOfAnotherList() {
    String cursor = ProcessCursorsTest.cursorFor("WS#w-1#PROCESSES#ACTIVE");

    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> await(definitions.list(WS, true, cursor))));
  }

  @Test
  void collectsTheNamesOfTheActiveAndTheArchivedProcesses() {
    ProcessSummary active = summary("p-1", "Alfa", 1, 0);
    ProcessSummary archived = new ProcessSummary(new ProcessDefinition(
        summary("p-2", "Beta", 1, 0).id(), WS, "Beta", null, true, 2, 0,
        active.definition().revision()), active.draftRevision(), NOW);
    dynamo.queryPages(page(List.of(row(active))), page(List.of(row(archived))));

    ProcessNames names = await(definitions.names(WS));

    assertEquals(2, names.names().size());
    assertEquals(2, dynamo.queries().size());
    assertTrue(names.names().stream()
        .anyMatch(taken -> taken.name().equals("Beta") && taken.archived()));
  }

  @Test
  void listsTheRevisionsNewestFirstOnAStrongRead() {
    DraftRevision second = new DraftRevision(new DraftRevisionId("r-2"), 2,
        ANA, NOW, GraphHash.of(Graph.empty()));
    dynamo.queryPages(page(List.of(ProcessItems.draftRevision(WS,
        summary("p-1", "A", 1, 0).id(), second))));

    List<DraftRevision> revisions = await(
        definitions.revisions(WS, summary("p-1", "A", 1, 0).id()));

    assertEquals(List.of(second), revisions);
    assertFalse(dynamo.queries().get(0).scanIndexForward());
    assertTrue(dynamo.queries().get(0).consistentRead());
  }

  private static Map<String, AttributeValue> revisionRow(long number) {
    return ProcessItems.draftRevision(WS, new ProcessId("p-1"),
        new DraftRevision(new DraftRevisionId("r-" + number), number, ANA,
            NOW, GraphHash.of(Graph.empty())));
  }

  private Page<DraftRevision> pageOfRevisions(String cursor) {
    return await(
        definitions.revisions(WS, new ProcessId("p-1"), 1, cursor));
  }

  @Test
  void pagesTheRevisionsAskingForOneMoreToKnowIfThereIsANextPage() {
    dynamo.queryPages(page(List.of(revisionRow(3), revisionRow(2))));

    Page<DraftRevision> found = pageOfRevisions(null);

    assertEquals(List.of(3L),
        found.items().stream().map(DraftRevision::number).toList());
    assertEquals("3", found.nextCursor());
    assertEquals(Integer.valueOf(2), dynamo.queries().get(0).limit());
    assertFalse(dynamo.queries().get(0).hasExclusiveStartKey());
  }

  @Test
  void continuesTheRevisionsFromTheCursorAndEndsWithoutOne() {
    dynamo.queryPages(page(List.of(revisionRow(2))));

    Page<DraftRevision> found = pageOfRevisions("3");

    assertNull(found.nextCursor());
    assertEquals(1, found.items().size());
    assertTrue(dynamo.queries().get(0).hasExclusiveStartKey());
  }

  @Test
  void refusesACursorThatIsNotARevisionNumber() {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> pageOfRevisions("abc")));
  }

  @Test
  void findsOneRevisionByItsNumberAndAnswersNullWithoutIt() {
    dynamo.reads(revisionRow(4));
    assertEquals(4,
        await(definitions.revision(WS, new ProcessId("p-1"), 4)).number());
    assertTrue(dynamo.get().consistentRead());

    dynamo.reads(null);

    assertNull(await(definitions.revision(WS, new ProcessId("p-1"), 9)));
  }

  @Test
  void createsTheDefinitionTheNameAndTheFirstRevisionTogether() {
    dynamo.acceptsWrites();
    ProcessSummary created = summary("p-1", "Admissão", 0, 0);

    ProcessSummary stored = await(
        definitions.create(created, MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(1, stored.definition().revision().value());
    assertEquals(4, actions.size());
    assertEquals(row(stored), receiptImage(actions, "definition"));
    assertEquals("WS#w-1#PROCESS#p-1",
        actions.get(0).put().item().get("pk").s());
    assertEquals("WS#w-1#PROCESSNAME#admissão",
        actions.get(1).put().item().get("pk").s());
    assertEquals("REVISION#0000000002",
        actions.get(2).put().item().get("sk").s());
    actions.subList(0, 3).forEach(action -> assertEquals(
        "attribute_not_exists(pk)", action.put().conditionExpression()));
  }

  @Test
  void refusesACreateWhoseNameAnotherProcessReserved() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));

    assertEquals(ProcessError.Code.NAME_TAKEN, codeOf(
        () -> await(definitions.create(summary("p-1", "Admissão", 0, 0),
            MockedDynamo.CONTEXT))));
  }

  @Test
  void refusesACreateWhoseIdAlreadyExists() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    assertEquals(ProcessError.Code.CONFLICT, codeOf(
        () -> await(definitions.create(summary("p-1", "Admissão", 0, 0),
            MockedDynamo.CONTEXT))));
  }

  @Test
  void answersConflictWhenTheCreationIsDisputed() {
    dynamo.refusesWrites(canceled(CONFLICT, NONE, NONE));

    assertEquals(ProcessError.Code.CONFLICT, codeOf(
        () -> await(definitions.create(summary("p-1", "Admissão", 0, 0),
            MockedDynamo.CONTEXT))));
  }

  @Test
  void answersConflictWhenTheCopyIsDisputed() {
    dynamo.refusesWrites(canceled(CONFLICT, NONE, NONE, NONE));

    assertEquals(ProcessError.Code.CONFLICT, codeOf(
        () -> await(definitions.duplicate(
            summary("p-2", "Admissão (cópia)", 0, 0), CONTEXT))));
  }

  @Test
  void savesADescriptionChangeWithoutTouchingTheName() {
    dynamo.acceptsWrites();
    ProcessSummary read = summary("p-1", "Admissão", 3, 0);
    ProcessDefinition changed = read.definition().describe(null);

    ProcessSummary saved = await(
        definitions.save(read, changed, NOW, MockedDynamo.CONTEXT));

    TransactWriteItemsRequest sent = dynamo.transaction();
    assertEquals(2, sent.transactItems().size());
    assertEquals(row(saved),
        receiptImage(sent.transactItems(), "definition"));
    var update = sent.transactItems().get(0).update();
    assertTrue(update.updateExpression().contains("REMOVE #description"));
    assertEquals("#revision = :was_revision", update.conditionExpression());
    assertEquals("3",
        update.expressionAttributeValues().get(":was_revision").n());
    assertEquals(4, saved.definition().revision().value());
    assertNull(saved.definition().description());
  }

  @Test
  void savesARenameSwappingTheNameReservation() {
    dynamo.acceptsWrites();
    ProcessSummary read = summary("p-1", "Admissão", 3, 0);
    ProcessDefinition changed = read.definition().rename("Contratação",
        ProcessNames.none());

    ProcessSummary saved = await(
        definitions.save(read, changed, NOW, MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(4, actions.size());
    assertEquals(row(saved), receiptImage(actions, "definition"));
    assertEquals("WS#w-1#PROCESSNAME#contratação",
        actions.get(1).put().item().get("pk").s());
    assertEquals("WS#w-1#PROCESSNAME#admissão",
        actions.get(2).delete().key().get("pk").s());
    assertTrue(actions.get(0).update().updateExpression()
        .contains("#description = :description"));
  }

  @Test
  void refusesARenameToAReservedName() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));
    ProcessSummary read = summary("p-1", "Admissão", 3, 0);

    assertEquals(ProcessError.Code.NAME_TAKEN,
        codeOf(() -> await(definitions.save(read, read.definition().rename(
            "Contratação", ProcessNames.none()), NOW, MockedDynamo.CONTEXT))));
  }

  @Test
  void refusesAnEditOverAStaleRevision() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED));
    ProcessSummary read = summary("p-1", "Admissão", 3, 0);

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, codeOf(
        () -> await(definitions.save(read, read.definition(), NOW,
            MockedDynamo.CONTEXT))));
  }

  @Test
  void movesTheDraftPointerOnlyFromTheReadRevision() {
    dynamo.acceptsWrites();
    ProcessSummary read = summary("p-1", "Admissão", 3, 0);
    ProcessDefinition.DraftSaved saved = read.definition().saveDraft(2,
        new DraftRevisionId("r-new"), Graph.empty(), ANA, NOW);

    ProcessSummary written = await(
        definitions.saveDraft(read, saved, MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(3, actions.size());
    assertEquals("r-p-1", actions.get(0).update().expressionAttributeValues()
        .get(":was_draftRevisionId").s());
    assertEquals("REVISION#0000000003",
        actions.get(1).put().item().get("sk").s());
    assertEquals(row(written), receiptImage(actions, "definition"));
    assertEquals(saved.revision(), written.draftRevision());
  }

  @Test
  void refusesADraftSavedOverAStalePointer() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE));
    ProcessSummary read = summary("p-1", "Admissão", 3, 0);
    ProcessDefinition.DraftSaved saved = read.definition().saveDraft(2,
        new DraftRevisionId("r-new"), Graph.empty(), ANA, NOW);

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> await(
            definitions.saveDraft(read, saved, MockedDynamo.CONTEXT))));
  }

  @Test
  void refusesADraftWhoseRevisionAlreadyExists() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED));
    ProcessSummary read = summary("p-1", "Admissão", 3, 0);
    ProcessDefinition.DraftSaved saved = read.definition().saveDraft(2,
        new DraftRevisionId("r-new"), Graph.empty(), ANA, NOW);

    assertEquals(ProcessError.Code.CONFLICT,
        codeOf(() -> await(
            definitions.saveDraft(read, saved, MockedDynamo.CONTEXT))));
  }

  @Test
  void answersConflictWhileTheSameChangeIsStillWritingItsReceipt() {
    dynamo.refusesWrites(canceled(NONE, NONE, CONFLICT));
    ProcessSummary read = summary("p-1", "Admissão", 3, 0);
    ProcessDefinition.DraftSaved saved = read.definition().saveDraft(2,
        new DraftRevisionId("r-new"), Graph.empty(), ANA, NOW);

    assertEquals(ProcessError.Code.CONFLICT,
        codeOf(() -> await(
            definitions.saveDraft(read, saved, MockedDynamo.CONTEXT))));
  }

  @Test
  void duplicatesWithTheReceiptOfTheKeyInTheSameTransaction() {
    dynamo.acceptsWrites();
    ProcessSummary copy = summary("p-2", "Admissão (cópia)", 0, 0);

    ProcessSummary stored = await(definitions.duplicate(copy, CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(4, actions.size());
    assertEquals(row(stored), receiptImage(actions, "definition"));
    assertEquals(1, stored.definition().revision().value());
  }

  @Test
  void answersConflictWhenTheSameRequestAlreadyWroteTheReceipt() {
    ProcessSummary first = summary("p-1", "Admissão", 1, 0);
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, CONDITION_FAILED));
    dynamo.reads(ReceiptItems.write(TABLE.value(), WS, CONTEXT, row(first),
        NOW).put().item());

    assertEquals(ProcessError.Code.CONFLICT, codeOf(
        () -> await(definitions.create(summary("p-1", "Admissão", 0, 0),
            CONTEXT))));
  }

  @Test
  void answersConflictWhileTheSameRequestIsStillWritingItsReceipt() {
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, CONFLICT));

    assertEquals(ProcessError.Code.CONFLICT, codeOf(
        () -> await(definitions.create(summary("p-1", "Admissão", 0, 0),
            CONTEXT))));
  }

  @Test
  void answersTheFirstCopyWhenAnotherRequestWithTheSameKeyWrote() {
    ProcessSummary first = summary("p-2", "Admissão (cópia)", 1, 0);
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, CONDITION_FAILED));
    dynamo.reads(ReceiptItems.write(TABLE.value(), WS, CONTEXT, row(first),
        NOW).put().item());

    ProcessSummary answered = await(definitions
        .duplicate(summary("p-3", "Admissão (cópia)", 0, 0), CONTEXT));

    assertEquals(first, answered);
  }

  @Test
  void refusesTheKeyOfAnotherRequest() {
    ProcessSummary first = summary("p-2", "Admissão (cópia)", 1, 0);
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, CONDITION_FAILED));
    dynamo.reads(ReceiptItems.write(TABLE.value(), WS,
        new dev.processplatform.process.core.domain.model.CommandContext(ANA,
            CONTEXT.key(), "other-hash", "other-path"),
        row(first), NOW).put().item());

    assertEquals(ProcessError.Code.IDEMPOTENCY_KEY_REUSED, codeOf(
        () -> await(definitions.duplicate(summary("p-3", "A", 0, 0),
            CONTEXT))));
  }

  @Test
  void failsWithTheTransactionWhenTheReceiptWasRefusedButIsGone() {
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, CONDITION_FAILED));
    dynamo.reads(null);

    assertThrows(
        software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException.class,
        () -> await(definitions.duplicate(summary("p-3", "A", 0, 0),
            CONTEXT)));
  }
}
