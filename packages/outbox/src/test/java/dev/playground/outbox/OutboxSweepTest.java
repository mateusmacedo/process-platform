package dev.playground.outbox;

import static dev.playground.outbox.MockedClients.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.smallrye.mutiny.Uni;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequest;

class OutboxSweepTest {

  private static final Map<String, AttributeValue> NEXT = ItemAttributes
      .keyOf("WS#w-1#OUTBOX#e-9", "EVENT");

  private final MockedClients clients = new MockedClients();
  private final OutboxSweep sweep = new OutboxSweep(clients.dynamo,
      clients.publisher(), Samples.SETTINGS, Samples.CLOCK);

  @Test
  void readsTheOverdueEventsOfThePendingIndex() {
    pages(ScanResponse.builder().build());

    await(sweep.run());

    ScanRequest scan = clients.scans().get(0);
    assertEquals("board-test", scan.tableName());
    assertEquals("gsi3", scan.indexName());
    assertEquals("#pendingSort < :deadline", scan.filterExpression());
    assertEquals(Map.of("#pendingSort", "gsi3sk"),
        scan.expressionAttributeNames());
    assertEquals("2026-12-10T11:58:00.000000000Z",
        scan.expressionAttributeValues().get(":deadline").s());
    assertFalse(scan.hasExclusiveStartKey());
  }

  @Test
  void republishesEachOverdueEventAndCountsTheOutcomes() {
    clients.busAccepts();
    clients.tableAcceptsUpdates();
    pages(page(List.of(Samples.pending(Samples.start()),
        Samples.pending(Samples.start("{}")))));

    OutboxSweep.Report report = await(sweep.run());

    assertEquals(new OutboxSweep.Report(2, 1, 1), report);
    verify(clients.events).putEvents(any(PutEventsRequest.class));
    verify(clients.dynamo, times(2)).updateItem(any(UpdateItemRequest.class));
  }

  @Test
  void followsThePagesOfTheIndex() {
    clients.busAccepts();
    clients.tableAcceptsUpdates();
    pages(page(List.of(Samples.pending(Samples.start())), NEXT),
        page(List.of(Samples.pending(Samples.cancel()))));

    OutboxSweep.Report report = await(sweep.run());

    assertEquals(new OutboxSweep.Report(2, 2, 0), report);
    List<ScanRequest> scans = clients.scans();
    assertEquals(2, scans.size());
    assertEquals(NEXT, scans.get(1).exclusiveStartKey());
  }

  @Test
  void stopsAtTheLimitOfOneRun() {
    clients.busAccepts();
    clients.tableAcceptsUpdates();
    List<Map<String, AttributeValue>> many = new ArrayList<>();
    for (int count = 0; count < OutboxSweep.LIMIT + 5; count++) {
      many.add(Samples.pending(Samples.start()));
    }
    pages(page(many, NEXT));

    OutboxSweep.Report report = await(sweep.run());

    assertEquals(OutboxSweep.LIMIT, report.found());
    assertEquals(1, clients.scans().size());
  }

  @Test
  void stopsAtTheFirstFailureOfTheBus() {
    clients.busFails();
    pages(page(List.of(Samples.pending(Samples.start()),
        Samples.pending(Samples.start()))));
    Uni<OutboxSweep.Report> sweeping = sweep.run();

    assertThrows(IllegalStateException.class, () -> await(sweeping));
    verify(clients.events, times(1)).putEvents(any(PutEventsRequest.class));
  }

  @Test
  void endsWhenTheLastPageHasAnEmptyKey() {
    pages(page(List.of(), Map.of()));

    assertEquals(new OutboxSweep.Report(0, 0, 0), await(sweep.run()));
    assertEquals(1, clients.scans().size());
  }

  @Test
  void needsItsDependencies() {
    assertThrows(NullPointerException.class,
        () -> new OutboxSweep(clients.dynamo, null, Samples.SETTINGS,
            Samples.CLOCK));
  }

  private void pages(ScanResponse first, ScanResponse... rest) {
    List<CompletableFuture<ScanResponse>> following = new ArrayList<>();
    for (ScanResponse page : rest) {
      following.add(CompletableFuture.completedFuture(page));
    }
    when(clients.dynamo.scan(any(ScanRequest.class))).thenReturn(
        CompletableFuture.completedFuture(first),
        following.toArray(CompletableFuture[]::new));
  }

  private static ScanResponse page(List<Map<String, AttributeValue>> items) {
    return ScanResponse.builder().items(items).build();
  }

  private static ScanResponse page(List<Map<String, AttributeValue>> items,
      Map<String, AttributeValue> next) {
    return ScanResponse.builder().items(items).lastEvaluatedKey(next).build();
  }
}
