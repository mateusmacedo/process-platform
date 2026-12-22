package dev.processplatform.integration.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;

class RestHeadersTest {

  @Test
  void theRevisionReadsQuotedAndWeakHeaders() {
    assertEquals(7, RestHeaders.revision("\"7\""));
    assertEquals(3, RestHeaders.revision("W/\"3\""));
    assertEquals(12, RestHeaders.revision("12"));
  }

  @Test
  void aMissingRevisionIsRequiredAs428() {
    assertEquals(IntegrationError.Code.PRECONDITION_REQUIRED,
        refusal(() -> RestHeaders.revision(null)));
    assertEquals(IntegrationError.Code.PRECONDITION_REQUIRED,
        refusal(() -> RestHeaders.revision("  ")));
  }

  @Test
  void anEmptyOrNonNumericRevisionIsRefused() {
    assertEquals(IntegrationError.Code.INVALID_INPUT,
        refusal(() -> RestHeaders.revision("\"\"")));
    assertEquals(IntegrationError.Code.INVALID_INPUT,
        refusal(() -> RestHeaders.revision("\"abc\"")));
  }

  @Test
  void theEtagQuotesTheRevision() {
    assertEquals("\"4\"", RestHeaders.revisionEtag(4));
  }

  @Test
  void theIdempotencyKeyIsRequired() {
    assertEquals(IntegrationError.Code.INVALID_INPUT,
        refusal(() -> RestHeaders.idempotencyKey(null)));
    assertEquals("chave", RestHeaders.idempotencyKey("chave").value());
  }

  private static IntegrationError.Code refusal(Runnable action) {
    return assertThrows(IntegrationError.class, action::run).code();
  }
}
