package dev.processplatform.idempotency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ConcealedRequestTest {

  private static final IdempotencyKey KEY = new IdempotencyKey(
      "3f2504e0-4f89-41d3-9a0c-0305e82c3301");
  private static final IdempotencyKey OTHER_KEY = new IdempotencyKey(
      "9b2e1c7a-0d5f-4c43-8f6e-5a1d2b3c4d5e");
  private static final String HASH = hashOf("{\"value\":\"12345678909\"}");

  @Test
  void theSameRequestWithTheSameKeyIsRecognized() {
    assertEquals(ConcealedRequest.of(KEY, HASH),
        ConcealedRequest.of(KEY, HASH));
  }

  @Test
  void anotherBodyWithTheSameKeyIsAnotherRequest() {
    ConcealedRequest first = ConcealedRequest.of(KEY, HASH);
    ConcealedRequest second = ConcealedRequest.of(KEY,
        hashOf("{\"value\":\"98765432100\"}"));

    assertEquals(first.key(), second.key());
    assertNotEquals(first.requestHash(), second.requestHash());
  }

  @Test
  void neitherTheKeyNorTheHashOfTheBodyIsKept() {
    ConcealedRequest concealed = ConcealedRequest.of(KEY, HASH);

    assertFalse(concealed.toString().contains(KEY.value()));
    assertFalse(concealed.toString().contains(HASH));
  }

  @Test
  void whatIsKeptDoesNotLetAGuessedBodyBeConfirmed() {
    ConcealedRequest concealed = ConcealedRequest.of(KEY, HASH);

    assertNotEquals(concealed.requestHash(),
        ConcealedRequest.of(concealed.key(), HASH).requestHash());
    assertNotEquals(concealed.requestHash(),
        ConcealedRequest.of(OTHER_KEY, HASH).requestHash());
  }

  private static String hashOf(String body) {
    return RequestHash.of("POST", "/v1/check",
        body.getBytes(StandardCharsets.UTF_8));
  }
}
