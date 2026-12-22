package dev.processplatform.process.cel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.cel.common.CelErrorCode;
import dev.cel.common.CelException;

class FailureMessagesTest {

  @Test
  void aMissingAttributeWithoutItsNameReadsAsNotComputed() {
    CelException failure = new CelException("erro sem o nome do dado", null,
        CelErrorCode.ATTRIBUTE_NOT_FOUND) {
      private static final long serialVersionUID = 1L;
    };

    assertEquals(FailureMessages.NOT_COMPUTED,
        FailureMessages.notComputed(failure));
  }
}
