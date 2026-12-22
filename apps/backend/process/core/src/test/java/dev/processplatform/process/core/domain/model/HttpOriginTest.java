package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HttpOriginTest {

  @Test
  void usesTheDefaultPortOfTheSchemeWhenTheAddressOmitsIt() {
    assertEquals(new HttpOrigin("https", "api.example.com", 443),
        HttpOrigin.of("https://api.example.com/v1"));
    assertEquals(new HttpOrigin("http", "api.example.com", 80),
        HttpOrigin.of("http://api.example.com"));
  }

  @Test
  void comparesSchemeAndServerWithoutCaseAndIgnoresThePath() {
    assertEquals(HttpOrigin.of("https://api.example.com/a"),
        HttpOrigin.of("HTTPS://API.Example.com:443/b"));
    assertNotEquals(HttpOrigin.of("https://api.example.com"),
        HttpOrigin.of("https://api.example.com:8443"));
  }

  @Test
  void knowsTheEncryptedSchemeAndTheWebPorts() {
    assertTrue(HttpOrigin.of("https://api.example.com").secure());
    assertFalse(HttpOrigin.of("http://api.example.com").secure());
    assertTrue(HttpOrigin.of("http://api.example.com:443").webPort());
    assertFalse(HttpOrigin.of("https://api.example.com:8080").webPort());
  }
}
