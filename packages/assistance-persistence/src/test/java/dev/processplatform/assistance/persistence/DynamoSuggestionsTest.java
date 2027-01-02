package dev.processplatform.assistance.persistence;

import software.amazon.awssdk.services.dynamodb.model.Update;
import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.CatalogActivity;
import dev.processplatform.assistance.core.domain.model.GivenAnswer;
import dev.processplatform.assistance.core.domain.model.Proposal;
import dev.processplatform.assistance.core.domain.model.ProposalJson;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import dev.processplatform.assistance.core.domain.model.SuggestionActivity;
import dev.processplatform.assistance.core.domain.model.SuggestionBase;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.UnknownData;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionRequest;
import dev.processplatform.assistance.core.domain.model.SuggestionSelection;
import dev.processplatform.assistance.core.support.MovingClock;
import dev.processplatform.process.graph.domain.model.Graph;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

class DynamoSuggestionsTest {

  private static final Instant LEASE_END = Scenario.NOW.plusSeconds(55);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final MovingClock clock = new MovingClock(Scenario.NOW);
  private final DynamoSuggestions suggestions = new DynamoSuggestions(
      dynamo.client, new TableName("assistance"), clock);
  private final Suggestion pending = new Scenario().pending();

  @Test
  void findsNothingForAnUnknownId() {
    dynamo.noItem();

    assertNull(
        awaitResult(suggestions.find(Scenario.WORKSPACE, pending.id())));
    assertTrue(dynamo.read().consistentRead());
  }

  @Test
  void readsBackTheSuggestionThatWaits() {
    dynamo.writes();

    assertTrue(awaitResult(suggestions.create(pending)));

    dynamo.item(dynamo.written().item());
    assertEquals(pending,
        awaitResult(suggestions.find(Scenario.WORKSPACE, pending.id())));
  }

  @Test
  void readsBackADescriptionThatHasNoProcessYetAndItsAnswers() {
    SuggestionRequest request = new SuggestionRequest(
        SuggestionIntent.DESCRIBE_PROCESS, "Compra com aprovação",
        List.of(new GivenAnswer("Quem aprova?", "A diretoria")),
        new SuggestionBase(null, 0, 2, List.of()),
        SuggestionSelection.nothing());
    Suggestion described = Suggestion.requested(
        new Suggestion.Origin(pending.id(), Scenario.WORKSPACE,
            FakeGrants.ANA, "hash-2"),
        request, Graph.empty(), Scenario.LIMITS, Scenario.NOW);
    dynamo.writes();
    awaitResult(suggestions.create(described));
    dynamo.item(dynamo.written().item());

    assertEquals(described,
        awaitResult(suggestions.find(Scenario.WORKSPACE, pending.id())));
  }

  @Test
  void readsBackTheActivitiesOfAChangeOfTheProcess() {
    SuggestionRequest request = new SuggestionRequest(
        SuggestionIntent.CHANGE_PROCESS, "Avise quem pediu", List.of(),
        new SuggestionBase("p-1", 7, 2, List.of()),
        SuggestionSelection.nothing());
    CatalogActivity activity = new CatalogActivity("sala.reservar.v2",
        "Reservar sala", "Reserva uma sala", false,
        List.of(new CatalogActivity.Input("andar", "Andar", "", "choice",
            true, List.of("1", "2"))));
    Suggestion changing = Suggestion.requested(
        new Suggestion.Origin(pending.id(), Scenario.WORKSPACE,
            FakeGrants.ANA, "hash-3"),
        request, Graph.empty(), List.of(activity), Scenario.LIMITS,
        Scenario.NOW);
    dynamo.writes();
    awaitResult(suggestions.create(changing));
    dynamo.item(dynamo.written().item());

    assertEquals(changing,
        awaitResult(suggestions.find(Scenario.WORKSPACE, pending.id())));
  }

  @Test
  void readsBackTheAttemptThatHoldsIt() {
    Suggestion attempted = pending.attempted(LEASE_END);
    dynamo.writes();

    assertTrue(awaitResult(suggestions.claim(attempted)));

    dynamo.item(after(dynamo.update()));
    assertEquals(attempted,
        awaitResult(suggestions.find(Scenario.WORKSPACE, pending.id())));
  }

  @Test
  void announcesTheReadingWithTheFirstClaim() {
    dynamo.writes();

    awaitResult(suggestions.claim(pending.attempted(LEASE_END)));

    Map<String, AttributeValue> item = after(dynamo.update());
    assertEquals("reading", item.get("stage").s());
    assertEquals("2", item.get("revision").n());
    assertEquals(
        AssistanceTable.changeSort(Scenario.NOW, pending.id().value()),
        item.get("gsi1sk").s());
  }

  @Test
  void keepsTheStageOfTheSuggestionWhenItIsClaimedAgain() {
    dynamo.writes();

    awaitResult(suggestions
        .claim(pending.attempted(LEASE_END).attempted(LEASE_END)));

    UpdateItemRequest update = dynamo.update();
    assertFalse(update.expressionAttributeNames().containsValue("stage"),
        update.updateExpression());
    assertFalse(update.expressionAttributeNames().containsValue("revision"),
        update.updateExpression());
  }

  @Test
  void claimsOnlyThePendingSuggestionOfThePreviousAttempt() {
    dynamo.writes();

    awaitResult(suggestions
        .claim(pending.attempted(LEASE_END).attempted(LEASE_END)));

    UpdateItemRequest update = dynamo.update();
    assertEquals("#status = :pending AND #attempts = :before",
        update.conditionExpression());
    assertEquals("pending",
        update.expressionAttributeValues().get(":pending").s());
    assertEquals("1", update.expressionAttributeValues().get(":before").n());
  }

  @Test
  void saysThatAnotherRunChangedItFirst() {
    dynamo.refusesTheCondition();

    assertFalse(awaitResult(suggestions.create(pending)));
    assertFalse(
        awaitResult(suggestions.claim(pending.attempted(LEASE_END))));
    assertFalse(awaitResult(suggestions.conclude(pending.cancelled())));
  }

  @Test
  void concludesForTheRunOnlyWhileItsAttemptHoldsTheSuggestion() {
    dynamo.writes();

    awaitResult(
        suggestions.concludeAttempt(pending.attempted(LEASE_END).cancelled()));

    UpdateItemRequest update = dynamo.update();
    assertEquals("#status = :pending AND #attempts = :attempt",
        update.conditionExpression());
    assertEquals("1", update.expressionAttributeValues().get(":attempt").n());
  }

  @Test
  void concludesForTheCancellationWhateverTheAttempt() {
    dynamo.writes();

    awaitResult(suggestions.conclude(pending.cancelled()));

    assertEquals("#status = :pending", dynamo.update().conditionExpression());
  }

  @Test
  void readsOnlyWhatTellsWhetherToGoOn() {
    dynamo.noItem();

    awaitResult(suggestions.control(Scenario.WORKSPACE, pending.id()));

    assertEquals("#status, #stop, #ttl", dynamo.read().projectionExpression());
    assertEquals(Map.of("#status", "status", "#stop", "stopRequestedAt",
        "#ttl", "expiresAt"), dynamo.read().expressionAttributeNames());
  }

  @Test
  void readsBackHowManyReadingsTheSuggestionAlreadyMade() {
    Suggestion read = new Suggestion(pending.id(), pending.workspace(),
        pending.person(), pending.requestHash(), pending.intent(),
        pending.base(), pending.selection(), pending.material(),
        pending.status(), pending.failure(), pending.unknownData(),
        pending.proposal(),
        pending.attempts(), pending.leasedUntil(), pending.requestedAt(),
        pending.deadline(), pending.expiresAt(),
        new SuggestionActivity(SuggestionStage.CONSULTING, "read_step", 3, 7));
    dynamo.writes();
    awaitResult(suggestions.create(read));
    dynamo.item(dynamo.written().item());

    assertEquals(7,
        awaitResult(suggestions.find(Scenario.WORKSPACE, pending.id()))
            .activity().reads());
  }

  @Test
  void removesTheTextAndTheDesignWithTheOutcome() {
    Proposal proposal = Proposal
        .ofValues(new ProposalJson().explained("Compara o valor"));
    Suggestion ready = pending.attempted(LEASE_END).ready(proposal);
    dynamo.writes();

    assertTrue(awaitResult(suggestions.conclude(ready)));

    Map<String, AttributeValue> stored = after(dynamo.update());
    assertFalse(stored.containsKey("text"));
    assertFalse(stored.containsKey("answers"));
    assertFalse(stored.containsKey("design"));
    dynamo.item(stored);
    Suggestion read = awaitResult(
        suggestions.find(Scenario.WORKSPACE, pending.id()));
    assertEquals(proposal, read.proposal());
    assertNull(read.material());
    assertNull(read.failure());
  }

  @Test
  void readsBackWhyItFailed() {
    dynamo.writes();
    awaitResult(suggestions
        .conclude(pending.failed(SuggestionFailure.UNKNOWN_DATA)));
    dynamo.item(after(dynamo.update()));

    Suggestion read = awaitResult(
        suggestions.find(Scenario.WORKSPACE, pending.id()));

    assertEquals(SuggestionFailure.UNKNOWN_DATA, read.failure());
    assertNull(read.unknownData());
    assertNull(read.proposal());
  }

  @Test
  void readsBackTheDataThatDoesNotExist() {
    UnknownData cited = new UnknownData("frete");
    dynamo.writes();
    awaitResult(suggestions.conclude(
        pending.failed(SuggestionFailure.UNKNOWN_DATA, cited)));
    dynamo.item(after(dynamo.update()));

    Suggestion read = awaitResult(
        suggestions.find(Scenario.WORKSPACE, pending.id()));

    assertEquals(cited, read.unknownData());
  }

  @Test
  void forgetsTheSuggestionADayAfterItsValidity() {
    dynamo.writes();
    awaitResult(suggestions.create(pending));
    dynamo.item(dynamo.written().item());

    clock.advance(Duration.ofHours(25).minusSeconds(1));
    assertEquals(pending,
        awaitResult(suggestions.find(Scenario.WORKSPACE, pending.id())));

    clock.advance(Duration.ofSeconds(1));
    assertNull(
        awaitResult(suggestions.find(Scenario.WORKSPACE, pending.id())));
  }

  @Test
  void createsOverTheForgottenSuggestionThatTheTableStillKeeps() {
    dynamo.writes();

    awaitResult(suggestions.create(pending));

    assertEquals("attribute_not_exists(pk) OR #ttl <= :now",
        dynamo.written().condition());
    assertEquals(Long.toString(Scenario.NOW.getEpochSecond()),
        dynamo.written().values().get(":now").n());
  }

  @Test
  void entersTheIndexOfChangesWhenItIsCreated() {
    dynamo.writes();

    awaitResult(suggestions.create(pending));

    Map<String, AttributeValue> item = dynamo.written().item();
    assertEquals("1", item.get("revision").n());
    assertEquals("WS#w-1", item.get("gsi1pk").s());
    assertEquals(
        AssistanceTable.changeSort(Scenario.NOW, pending.id().value()),
        item.get("gsi1sk").s());
  }

  @Test
  void movesForwardInTheIndexWithTheOutcome() {
    dynamo.writes();
    clock.advance(Duration.ofSeconds(5));

    awaitResult(suggestions.conclude(pending.cancelled()));

    Map<String, AttributeValue> item = after(dynamo.update());
    assertEquals(Long.toString(clock.instant().toEpochMilli()),
        item.get("revision").n());
    assertEquals(
        AssistanceTable.changeSort(clock.instant(), pending.id().value()),
        item.get("gsi1sk").s());
  }

  /** O item da sugestão que aguarda, com a mudança aplicada como na tabela. */
  private Map<String, AttributeValue> after(UpdateItemRequest update) {
    Update same = Update.builder().tableName(update.tableName())
        .key(update.key()).updateExpression(update.updateExpression())
        .expressionAttributeNames(update.expressionAttributeNames())
        .expressionAttributeValues(update.expressionAttributeValues()).build();
    return TableExpressions.applied(same, SuggestionItems.of(pending));
  }
}
