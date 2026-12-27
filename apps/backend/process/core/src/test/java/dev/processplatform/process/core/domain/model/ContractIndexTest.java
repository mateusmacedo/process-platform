package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ContractIndexTest {

  private static InvalidContract.Code refusalOf(int operations) {
    return assertThrows(InvalidContract.class,
        () -> ContractIndex.requireReadableCount(operations)).code();
  }

  @Test
  void acceptsFromOneToTheLargestNumberOfOperations() {
    assertDoesNotThrow(() -> ContractIndex.requireReadableCount(1));
    assertDoesNotThrow(() -> ContractIndex
        .requireReadableCount(ContractIndex.MAX_OPERATIONS));
  }

  @Test
  void refusesAFileWithoutOperationsOrWithTooMany() {
    assertEquals(InvalidContract.Code.WITHOUT_OPERATIONS, refusalOf(0));
    assertEquals(InvalidContract.Code.TOO_MANY_OPERATIONS,
        refusalOf(ContractIndex.MAX_OPERATIONS + 1));
  }

  @Test
  void acceptsTheOperationThatHasNoRefusal() {
    assertTrue(operation(null).isAccepted());
    assertFalse(operation("O corpo é binário.").isAccepted());
  }

  private static ContractOperation operation(String refusal) {
    return new ContractOperation("GET /produtos", "Listar produtos", "http",
        "GET /produtos", refusal);
  }
}
