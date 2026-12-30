package dev.processplatform.idempotency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class RequestHashTest {

  @Test
  void isTheSameForTheSameRequest() {
    assertEquals(hash("POST", "/workspaces", "{\"name\":\"a\"}"),
        hash("POST", "/workspaces", "{\"name\":\"a\"}"));
  }

  @Test
  void changesWithTheBody() {
    assertNotEquals(hash("POST", "/workspaces", "{\"name\":\"a\"}"),
        hash("POST", "/workspaces", "{\"name\":\"b\"}"));
  }

  @Test
  void changesWithThePathWhichCarriesTheWorkspace() {
    assertNotEquals(hash("DELETE", "/workspaces/one", ""),
        hash("DELETE", "/workspaces/two", ""));
  }

  @Test
  void changesWithTheMethod() {
    assertNotEquals(hash("PUT", "/platform-admins/p", ""),
        hash("DELETE", "/platform-admins/p", ""));
  }

  private static String hash(String method, String path, String body) {
    return RequestHash.of(method, path,
        body.getBytes(StandardCharsets.UTF_8));
  }
}
