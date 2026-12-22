package dev.processplatform.integration.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IntegrationErrorTest {

  @Test
  void theIdentityOutageHasAStableCodeAndAFixedMessage() {
    IntegrationError error = IntegrationError
        .identityProviderUnavailable(new IllegalStateException("cognito"));

    assertEquals(IntegrationError.Code.IDENTITY_PROVIDER_UNAVAILABLE,
        error.code());
    assertEquals("identity_provider_unavailable", error.code().value());
    assertEquals("O provedor de identidade não respondeu. Tente de novo em"
        + " instantes.", error.getMessage());
    assertTrue(error.fields().isEmpty());
  }

  @Test
  void theProviderDetailStaysInTheCauseAndOutOfTheMessage() {
    IllegalStateException cause = new IllegalStateException("detalhe interno");

    IntegrationError error = IntegrationError
        .identityProviderUnavailable(cause);

    assertSame(cause, error.getCause());
    assertTrue(!error.getMessage().contains("detalhe interno"));
  }
}
