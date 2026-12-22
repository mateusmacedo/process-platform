package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.core.ProcessError;

class DestinationPolicyTest {

  private static final ConnectionId ID = new ConnectionId("c-1");
  private static final WorkspaceId WS = new WorkspaceId("w-1");
  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

  private static Connection http(String destination) {
    return Connection.create(ID, WS,
        new ConnectionSettings("Pedidos", ConnectionType.HTTP, destination, 5,
            null, null, 60, RecipientDomains.none()),
        false, NOW);
  }

  private static Connection authenticated(String destination) {
    return Connection.create(ID, WS,
        new ConnectionSettings("Pedidos", ConnectionType.HTTP, destination, 5,
            null, "Authorization", 60, RecipientDomains.none()),
        true, NOW);
  }

  private static ProcessError.Code refusal(DestinationPolicy policy,
      Connection connection) {
    return assertThrows(ProcessError.class, () -> policy.require(connection))
        .code();
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://api.example.com:8443",
      "http://api.example.com:25", "https://api.example.com:6379/v1"})
  void refusesAPortOutsideTheWebOnes(String destination) {
    assertEquals(ProcessError.Code.INVALID_DESTINATION,
        refusal(DestinationPolicy.STRICT, http(destination)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://api.example.com", "http://api.example.com",
      "https://api.example.com:443/v1", "http://api.example.com:80"})
  void acceptsTheWebPorts(String destination) {
    assertDoesNotThrow(
        () -> DestinationPolicy.STRICT.require(http(destination)));
  }

  @Test
  void refusesASecretSentToAPlainHttpDestination() {
    assertEquals(ProcessError.Code.INVALID_DESTINATION,
        refusal(DestinationPolicy.STRICT,
            authenticated("http://api.example.com")));
  }

  @Test
  void acceptsASecretSentToAnHttpsDestination() {
    assertDoesNotThrow(() -> DestinationPolicy.STRICT
        .require(authenticated("https://api.example.com")));
  }

  @Test
  void acceptsTheDestinationsOfTheLocalEnvironmentWhenLiberated() {
    assertDoesNotThrow(() -> DestinationPolicy.LOCAL
        .require(authenticated("http://mock-api:8080/hooks")));
  }

  @Test
  void leavesEmailConnectionsOutOfThePolicy() {
    Connection email = Connection.create(ID, WS,
        new ConnectionSettings("Avisos", ConnectionType.EMAIL,
            "atendimento@example.com", 5, null, null, 60,
            RecipientDomains.none()),
        false, NOW);

    assertDoesNotThrow(() -> DestinationPolicy.STRICT.require(email));
  }
}
