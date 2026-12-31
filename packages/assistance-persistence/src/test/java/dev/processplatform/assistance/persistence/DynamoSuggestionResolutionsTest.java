package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.RecordedResolution;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionResolution;
import dev.processplatform.assistance.core.domain.model.ValidationTally;
import dev.processplatform.assistance.core.support.MovingClock;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

class DynamoSuggestionResolutionsTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoSuggestions suggestions = new DynamoSuggestions(
      dynamo.client, new TableName("assistance"),
      new MovingClock(Scenario.NOW));
  private final Suggestion pending = new Scenario().pending();

  @Test
  void writesTheOutcomeOnTheItemOfTheSuggestion() {
    dynamo.writes();

    assertTrue(resolve(new ValidationTally(1, 2)));

    UpdateItemRequest update = dynamo.update();
    assertEquals(AssistanceTable.suggestionKey(Scenario.WORKSPACE,
        pending.id()), update.key());
    String written = written(update);
    for (String attribute : new String[]{"resolution", "resolvedAt",
        "validationErrors", "validationWarnings"}) {
      assertTrue(written.contains(attribute), written);
    }
    assertTrue(update.expressionAttributeValues().values()
        .contains(AssistanceTable.text("applied")));
    assertTrue(update.expressionAttributeValues().values()
        .contains(AssistanceTable.number(1)));
    assertTrue(update.expressionAttributeValues().values()
        .contains(AssistanceTable.number(2)));
  }

  @Test
  void writesNoCountWhenNothingWasValidated() {
    dynamo.writes();

    resolve(null);

    String written = written(dynamo.update());
    assertFalse(written.contains("validationErrors"), written);
    assertFalse(written.contains("validationWarnings"), written);
  }

  @Test
  void writesOnlyWhereThereIsNoOutcomeYet() {
    dynamo.writes();

    resolve(null);

    String condition = dynamo.update().conditionExpression();
    assertTrue(condition.contains("attribute_not_exists"), condition);
  }

  /** Sem a sugestão, o UpdateItem criaria um item só com o desfecho. */
  @Test
  void neverCreatesTheItemOfASuggestionThatIsGone() {
    dynamo.writes();

    resolve(null);

    String condition = dynamo.update().conditionExpression();
    assertTrue(condition.matches(".*\\battribute_exists\\b.*"), condition);
  }

  @Test
  void saysThatTheOutcomeWasNotWritten() {
    dynamo.refusesTheCondition();

    assertFalse(resolve(null));
  }

  @Test
  void readsTheRecordedOutcomeAfterTheLastWrite() {
    Map<String, AttributeValue> item = new HashMap<>(
        SuggestionItems.of(pending));
    item.put("resolution", AssistanceTable.text("partial"));
    item.put("resolvedAt", AssistanceTable.instant(Scenario.NOW));
    item.put("validationErrors", AssistanceTable.number(3));
    item.put("validationWarnings", AssistanceTable.number(4));
    dynamo.item(item);

    assertEquals(new RecordedResolution(SuggestionResolution.PARTIAL,
        new ValidationTally(3, 4), Scenario.NOW), recorded());
    assertTrue(dynamo.read().consistentRead());
  }

  @Test
  void readsAnOutcomeThatValidatedNothing() {
    Map<String, AttributeValue> item = new HashMap<>(
        SuggestionItems.of(pending));
    item.put("resolution", AssistanceTable.text("obsolete"));
    item.put("resolvedAt", AssistanceTable.instant(Scenario.NOW));
    dynamo.item(item);

    assertNull(recorded().validation());
  }

  @Test
  void readsNothingFromASuggestionWithoutOutcome() {
    dynamo.item(SuggestionItems.of(pending));

    assertNull(recorded());
  }

  @Test
  void readsNothingFromASuggestionThatIsGone() {
    dynamo.noItem();

    assertNull(recorded());
  }

  private boolean resolve(ValidationTally validation) {
    return awaitResult(suggestions.resolve(Scenario.WORKSPACE, pending.id(),
        new RecordedResolution(SuggestionResolution.APPLIED, validation,
            Scenario.NOW)));
  }

  private RecordedResolution recorded() {
    return awaitResult(
        suggestions.resolutionOf(Scenario.WORKSPACE, pending.id()));
  }

  /** A expressão com os apelidos trocados pelos nomes dos atributos. */
  private static String written(UpdateItemRequest update) {
    String expression = update.updateExpression();
    for (Map.Entry<String, String> name : update.expressionAttributeNames()
        .entrySet()) {
      expression = expression.replace(name.getKey(), name.getValue());
    }
    return expression;
  }
}
