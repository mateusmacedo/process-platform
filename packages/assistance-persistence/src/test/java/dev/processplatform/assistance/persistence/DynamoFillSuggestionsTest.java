package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.FillSamples;
import dev.processplatform.assistance.core.domain.model.Proposal;
import dev.processplatform.assistance.core.domain.model.ProposalJson;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.support.MovingClock;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Update;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

class DynamoFillSuggestionsTest {

  private static final Instant LEASE_END = Scenario.NOW.plusSeconds(55);
  private static final int OMITTED = 2;
  private static final List<String> FILL_ATTRIBUTES = List.of("sources",
      "targetTaskId", "targetFieldId", "omitted");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoSuggestions suggestions = new DynamoSuggestions(
      dynamo.client, new TableName("assistance"),
      new MovingClock(Scenario.NOW));
  private final Suggestion fill = fillSuggestion();

  @Test
  void readsBackTheSourcesTheTargetAndTheOmittedDataOfTheFill() {
    dynamo.writes();

    assertTrue(awaitResult(suggestions.create(fill)));

    Map<String, AttributeValue> written = dynamo.written().item();
    for (String attribute : FILL_ATTRIBUTES) {
      assertTrue(written.containsKey(attribute), attribute);
    }
    dynamo.item(written);
    Suggestion read = awaitResult(
        suggestions.find(Scenario.WORKSPACE, fill.id()));
    assertEquals(FillSamples.sources(), read.material().sources());
    assertEquals(FillSamples.request("").target(), read.material().target());
    assertEquals(OMITTED, read.material().omitted());
    assertEquals(fill, read);
  }

  @Test
  void removesWhatTheFillGatheredWithTheAnswer() {
    Proposal proposal = Proposal
        .ofValues(new ProposalJson().explained("Valor tirado das fontes"));
    dynamo.writes();

    awaitResult(
        suggestions.conclude(fill.attempted(LEASE_END).ready(proposal)));

    assertNothingOfTheFillIsKept(dynamo.update());
  }

  @Test
  void removesWhatTheFillGatheredWithTheCancellation() {
    dynamo.writes();

    awaitResult(suggestions.conclude(fill.cancelled()));

    assertNothingOfTheFillIsKept(dynamo.update());
  }

  @Test
  void removesWhatTheFillGatheredWhenThePermissionIsGone() {
    dynamo.writes();

    awaitResult(suggestions.concludeAttempt(fill.attempted(LEASE_END)
        .failed(SuggestionFailure.PERMISSION_REVOKED)));

    assertNothingOfTheFillIsKept(dynamo.update());
  }

  @Test
  void writesNoFillAttributeInTheOtherIntentions() {
    dynamo.writes();

    awaitResult(suggestions.create(new Scenario().pending()));

    Map<String, AttributeValue> written = dynamo.written().item();
    for (String attribute : FILL_ATTRIBUTES) {
      assertFalse(written.containsKey(attribute), attribute);
    }
  }

  private void assertNothingOfTheFillIsKept(UpdateItemRequest update) {
    Update same = Update.builder().tableName(update.tableName())
        .key(update.key()).updateExpression(update.updateExpression())
        .expressionAttributeNames(update.expressionAttributeNames())
        .expressionAttributeValues(update.expressionAttributeValues()).build();
    Map<String, AttributeValue> stored = TableExpressions.applied(same,
        SuggestionItems.of(fill));
    for (String attribute : FILL_ATTRIBUTES) {
      assertFalse(stored.containsKey(attribute), attribute);
    }
    dynamo.item(stored);
    assertNull(awaitResult(suggestions.find(Scenario.WORKSPACE, fill.id()))
        .material());
  }

  private static Suggestion fillSuggestion() {
    Suggestion.Origin origin = new Suggestion.Origin(
        new Scenario().pending().id(), Scenario.WORKSPACE,
        new Scenario().pending().person(), "hash-fill");
    return Suggestion.requestedFill(origin, FillSamples.request(""),
        FillSamples.sources(), OMITTED, Scenario.LIMITS, Scenario.NOW);
  }
}
