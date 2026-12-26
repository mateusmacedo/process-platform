package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.canceled;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardFact.RunSwapped;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class DynamoRunSwapAnswersTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final RunSwapped REFUSED = new RunSwapped(
      MockedDynamo.by(WORKSPACE).occurrence("k-1"), "mig-1", "k-1", "run-1",
      "run-2", RunSwapped.REFUSED, "card_not_found");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoRunSwapAnswers answers = new DynamoRunSwapAnswers(
      dynamo.records());

  private Uni<Void> answer() {
    return answers.answer(WORKSPACE, REFUSED, new Revision(1),
        Optional.of(new BoardId("b-1")), CONTEXT);
  }

  @Test
  void writesTheReceiptWithoutAResult() {
    dynamo.acceptsWrites();

    await(answer());

    Map<String, AttributeValue> receipt = dynamo.transaction().transactItems()
        .getFirst().put().item();
    assertTrue(receipt.get("pk").s().contains("#IDEMPOTENCY#"));
    assertFalse(receipt.containsKey("result"));
  }

  @Test
  void answersAgainWhenTheSameSwapWasAlreadyAnswered() {
    dynamo.acceptsWrites();
    await(answer());
    Map<String, AttributeValue> stored = dynamo.transaction().transactItems()
        .getFirst().put().item();
    dynamo.refusesWrites(canceled("ConditionalCheckFailed", "None", "None"));
    dynamo.reads(stored);

    Uni<Void> repeated = answer();

    assertDoesNotThrow(() -> await(repeated));
  }
}
