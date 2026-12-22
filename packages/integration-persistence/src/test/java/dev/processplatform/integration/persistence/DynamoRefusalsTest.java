package dev.processplatform.integration.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoRefusalsTest {

  private static TransactionCanceledException canceled(String... codes) {
    List<CancellationReason> reasons = Arrays.stream(codes)
        .map(code -> CancellationReason.builder().code(code).build()).toList();
    return (TransactionCanceledException) TransactionCanceledException.builder()
        .message("cancelada")
        .cancellationReasons(reasons)
        .build();
  }

  @Test
  void theConditionThatFailedDecidesTheRefusal() {
    Throwable refusal = DynamoRefusals.refusal(
        canceled("None", "ConditionalCheckFailed"),
        Map.of(1, IntegrationError::preconditionFailed));

    assertEquals(IntegrationError.Code.PRECONDITION_FAILED,
        assertInstanceOf(IntegrationError.class, refusal).code());
  }

  @Test
  void aFailureWithoutAMappedPositionStaysAsTheCancellation() {
    TransactionCanceledException cancellation = canceled(
        "ConditionalCheckFailed");

    Throwable refusal = DynamoRefusals.refusal(cancellation, Map.of());

    assertEquals(cancellation, refusal);
  }

  @Test
  void aPositionWhoseConditionHoldsIsNotARefusal() {
    TransactionCanceledException cancellation = canceled("None",
        "ConditionalCheckFailed");

    Throwable refusal = DynamoRefusals.refusal(cancellation,
        Map.of(0, IntegrationError::notFound));

    assertEquals(cancellation, refusal);
  }
}
