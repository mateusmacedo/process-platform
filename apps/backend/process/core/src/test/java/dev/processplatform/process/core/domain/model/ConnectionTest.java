package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.core.ProcessError;

class ConnectionTest {

  private static final ConnectionId ID = new ConnectionId("c-1");
  private static final WorkspaceId WS = new WorkspaceId("w-1");
  private static final Instant CREATED = Instant.parse("2026-12-13T10:00:00Z");
  private static final Instant LATER = Instant.parse("2026-12-13T11:00:00Z");
  private static final String API = "https://api.example.com/v1";

  private static ConnectionSettings http(String destination) {
    return new ConnectionSettings("Pedidos", ConnectionType.HTTP, destination,
        5, null, null, 60, RecipientDomains.none());
  }

  private static ConnectionSettings authenticated() {
    return new ConnectionSettings("Pedidos", ConnectionType.HTTP, API, 5,
        "Idempotency-Key", "Authorization", 60, RecipientDomains.none());
  }

  private static ConnectionSettings email(List<String> domains) {
    return new ConnectionSettings("Avisos", ConnectionType.EMAIL,
        "atendimento@example.com", 5, null, null, 60,
        RecipientDomains.of(domains));
  }

  private static ConnectionChanges newDestination(String destination) {
    return new ConnectionChanges(null, destination, null, null, null, null,
        null, null, false);
  }

  private static List<String> refusedFields(Runnable failing) {
    return assertThrows(ProcessError.class, failing::run).fields().stream()
        .map(ProcessError.FieldRefusal::name).toList();
  }

  private static ProcessError.Code codeOf(Runnable failing) {
    return assertThrows(ProcessError.class, failing::run).code();
  }

  private static ConnectionChanges changes(String name, String destination,
      Integer capacity) {
    return new ConnectionChanges(name, destination, capacity, null, null, null,
        null,
        null, false);
  }

  @Test
  void createsTheConnectionInTheFirstRevision() {
    Connection created = Connection.create(ID, WS, http(API), false, CREATED);

    assertEquals(1, created.revision());
    assertEquals(CREATED, created.createdAt());
    assertEquals(CREATED, created.updatedAt());
    assertEquals("Pedidos", created.name());
    assertEquals(ConnectionType.HTTP, created.type());
    assertFalse(created.secretConfigured());
  }

  @Test
  void trimsTheNameAndComparesItWithoutCase() {
    ConnectionSettings settings = new ConnectionSettings("  Pedidos  ",
        ConnectionType.EMAIL, " vendas@example.com ", 5, null, null, 60,
        RecipientDomains.none());

    assertEquals("Pedidos", settings.name());
    assertEquals("pedidos", settings.nameKey());
    assertEquals("vendas@example.com", settings.destination());
  }

  @Test
  void refusesAMissingOrTooLongName() {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> new ConnectionSettings(" ", ConnectionType.HTTP, API, 5,
            null, null, 60, RecipientDomains.none())));
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> new ConnectionSettings("x".repeat(81),
            ConnectionType.HTTP, API, 5, null, null, 60,
            RecipientDomains.none())));
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://api.example.com",
      "http://localhost:8080/hooks", "HTTPS://Example.com/a/b"})
  void acceptsAnHttpAddressWithHostAndPath(String destination) {
    assertEquals(destination, http(destination).destination());
  }

  @ParameterizedTest
  @ValueSource(strings = {"ftp://example.com", "https://",
      "https://user:pass@example.com", "https://example.com/?q=1",
      "https://example.com/#top", "example.com", "https:///path",
      "http://exa mple.com"})
  void refusesAnHttpDestinationOutOfTheExpectedForm(String destination) {
    assertEquals(ProcessError.Code.INVALID_DESTINATION,
        codeOf(() -> http(destination)));
  }

  @Test
  void refusesAnHttpDestinationLongerThanTheLimit() {
    String longPath = "https://example.com/" + "a".repeat(2048);

    assertEquals(ProcessError.Code.INVALID_DESTINATION,
        codeOf(() -> http(longPath)));
  }

  @Test
  void refusesAMissingDestination() {
    assertEquals(ProcessError.Code.INVALID_INPUT, codeOf(() -> http(" ")));
    assertEquals(ProcessError.Code.INVALID_INPUT, codeOf(() -> http(null)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"vendas", "vendas@example", "a b@example.com",
      "@example.com", "vendas@.example.com", "vendas@example..com",
      "vendas@example.com.", "!@!.!.!.!.!.!.!.!.!.!.!.!.!.!.!.!.!.!.!."})
  void refusesAnEmailDestinationThatIsNotAnAddress(String destination) {
    assertEquals(ProcessError.Code.INVALID_DESTINATION,
        codeOf(() -> new ConnectionSettings("E-mail", ConnectionType.EMAIL,
            destination, 5, null, null, 60, RecipientDomains.none())));
  }

  @Test
  void refusesAnEmailAddressLongerThanTheLimit() {
    String address = "a".repeat(250) + "@example.com";

    assertEquals(ProcessError.Code.INVALID_DESTINATION,
        codeOf(() -> new ConnectionSettings("E-mail", ConnectionType.EMAIL,
            address, 5, null, null, 60, RecipientDomains.none())));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 101})
  void refusesACapacityOutOfRange(int capacity) {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> new ConnectionSettings("Pedidos", ConnectionType.HTTP,
            API, capacity, null, null, 60, RecipientDomains.none())));
  }

  @Test
  void refusesHeadersOnAnEmailConnection() {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> new ConnectionSettings("E-mail", ConnectionType.EMAIL,
            "vendas@example.com", 5, "Idempotency-Key", null, 60,
            RecipientDomains.none())));
  }

  @Test
  void refusesAnInvalidHeaderName() {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> new ConnectionSettings("Pedidos", ConnectionType.HTTP,
            API, 5, "Idempotency Key", null, 60, RecipientDomains.none())));
  }

  @Test
  void refusesTheSameHeaderForIdempotencyAndAuthentication() {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> new ConnectionSettings("Pedidos", ConnectionType.HTTP,
            API, 5, "X-Key", "x-key", 60, RecipientDomains.none())));
  }

  @Test
  void keepsTheSecretAndTheAuthenticationHeaderTogether() {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> Connection.create(ID, WS, http(API), true, CREATED)));
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> Connection.create(ID, WS, authenticated(), false,
            CREATED)));
    assertTrue(Connection.create(ID, WS, authenticated(), true, CREATED)
        .secretConfigured());
  }

  @Test
  void refusesASecretOnAnEmailConnection() {
    ConnectionSettings email = new ConnectionSettings("E-mail",
        ConnectionType.EMAIL, "vendas@example.com", 5, null, null, 60,
        RecipientDomains.none());

    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> Connection.create(ID, WS, email, true, CREATED)));
  }

  @Test
  void refusesARevisionBeforeTheFirst() {
    ConnectionSettings settings = http(API);

    assertThrows(IllegalArgumentException.class, () -> new Connection(ID, WS,
        settings, false, CREATED, CREATED, 0));
  }

  @Test
  void changesTheGivenFieldsInTheNextRevisionAndKeepsTheOthers() {
    Connection created = Connection.create(ID, WS, http(API), false, CREATED);

    Connection changed = created.change(
        changes("Pedidos novos", null, 10), LATER);

    assertEquals("Pedidos novos", changed.name());
    assertEquals(API, changed.settings().destination());
    assertEquals(10, changed.settings().capacity());
    assertEquals(2, changed.revision());
    assertEquals(CREATED, changed.createdAt());
    assertEquals(LATER, changed.updatedAt());
  }

  @Test
  void answersTheSameConnectionWhenNothingChanges() {
    Connection created = Connection.create(ID, WS, http(API), false, CREATED);

    assertSame(created, created.change(changes("Pedidos", API, 5), LATER));
  }

  @Test
  void clearsAHeaderWithAnEmptyText() {
    Connection created = Connection.create(ID, WS, authenticated(), true,
        CREATED);

    Connection changed = created.change(new ConnectionChanges(null, null,
        null, "", null, null, null, null, false), LATER);

    assertNull(changed.settings().idempotencyHeader());
    assertEquals("Authorization", changed.settings().authHeader());
  }

  @Test
  void removesTheSecretTogetherWithItsHeader() {
    Connection created = Connection.create(ID, WS, authenticated(), true,
        CREATED);

    Connection changed = created.change(new ConnectionChanges(null, null,
        null, null, "", null, null, null, true), LATER);

    assertFalse(changed.secretConfigured());
    assertNull(changed.settings().authHeader());
  }

  @Test
  void movesToTheNextRevisionWhenOnlyTheSecretIsReplaced() {
    Connection created = Connection.create(ID, WS, authenticated(), true,
        CREATED);

    Connection changed = created.change(new ConnectionChanges(null, null,
        null, null, null, null, null, ConnectionSecret.of("novo"), false),
        LATER);

    assertTrue(changed.secretConfigured());
    assertEquals(2, changed.revision());
  }

  @Test
  void addsASecretWithItsHeader() {
    Connection created = Connection.create(ID, WS, http(API), false, CREATED);

    Connection changed = created.change(new ConnectionChanges(null, null,
        null, null, "Authorization", null, null, ConnectionSecret.of("token"),
        false),
        LATER);

    assertTrue(changed.secretConfigured());
    assertEquals("Authorization", changed.settings().authHeader());
  }

  @Test
  void refusesReplacingAndRemovingTheSecretTogether() {
    ConnectionSecret secret = ConnectionSecret.of("token");

    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> new ConnectionChanges(null, null, null, null, null, null,
            null,
            secret, true)));
  }

  @Test
  void createsWithTheRateLimitAndNoRecipientRestrictionByDefault() {
    ConnectionSettings settings = http(API);

    assertEquals(60, settings.ratePerMinute());
    assertTrue(settings.allowedRecipientDomains().isEmpty());
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 601})
  void refusesARateLimitOutOfRange(int ratePerMinute) {
    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> new ConnectionSettings("Pedidos", ConnectionType.HTTP,
            API, 5, null, null, ratePerMinute, RecipientDomains.none())));
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 600})
  void acceptsTheRateLimitsAtTheEdges(int ratePerMinute) {
    ConnectionSettings settings = new ConnectionSettings("Pedidos",
        ConnectionType.HTTP, API, 5, null, null, ratePerMinute,
        RecipientDomains.none());

    assertEquals(ratePerMinute, settings.ratePerMinute());
  }

  @Test
  void keepsTheRecipientDomainsOfAnEmailConnection() {
    ConnectionSettings settings = email(
        List.of("Example.com", "parceiro.com.br"));

    assertEquals(List.of("example.com", "parceiro.com.br"),
        settings.allowedRecipientDomains().values());
  }

  @Test
  void refusesRecipientDomainsOnAnHttpConnection() {
    RecipientDomains domains = RecipientDomains.of(List.of("example.com"));

    assertEquals(ProcessError.Code.INVALID_INPUT,
        codeOf(() -> new ConnectionSettings("Pedidos", ConnectionType.HTTP,
            API, 5, null, null, 60, domains)));
  }

  @Test
  void speaksOfTheReplyAddressWhenTheEmailDestinationIsNotAnAddress() {
    RecipientDomains anyDomain = RecipientDomains.none();
    ProcessError refused = assertThrows(ProcessError.class,
        () -> new ConnectionSettings("Avisos", ConnectionType.EMAIL, "vendas",
            5, null, null, 60, anyDomain));

    assertTrue(refused.getMessage().contains("recebe as respostas"));
  }

  @Test
  void changesTheRateLimitAndTheRecipientDomains() {
    Connection created = Connection.create(ID, WS, email(List.of()), false,
        CREATED);

    Connection changed = created.change(new ConnectionChanges(null, null,
        null, null, null, 120, List.of("example.com"), null, false), LATER);

    assertEquals(120, changed.settings().ratePerMinute());
    assertEquals(List.of("example.com"),
        changed.settings().allowedRecipientDomains().values());
    assertEquals(2, changed.revision());
  }

  @Test
  void clearsTheRecipientDomainsWithAnEmptyListAndKeepsThemWhenAbsent() {
    Connection created = Connection.create(ID, WS,
        email(List.of("example.com")), false, CREATED);

    Connection renamed = created.change(changes("Avisos novos", null, null),
        LATER);
    Connection cleared = created.change(new ConnectionChanges(null, null,
        null, null, null, null, List.of(), null, false), LATER);

    assertEquals(List.of("example.com"),
        renamed.settings().allowedRecipientDomains().values());
    assertTrue(cleared.settings().allowedRecipientDomains().isEmpty());
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://outro.example.com/v1",
      "https://api.example.com:8443/v1", "http://api.example.com/v1"})
  void requiresTheSecretAgainWhenTheServerOfTheDestinationChanges(
      String destination) {
    Connection created = Connection.create(ID, WS, authenticated(), true,
        CREATED);

    assertEquals(List.of("secret"),
        refusedFields(() -> created.change(newDestination(destination),
            LATER)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://api.example.com/v2",
      "HTTPS://API.example.com:443/v1"})
  void keepsTheSecretWhenTheServerOfTheDestinationStaysTheSame(
      String destination) {
    Connection created = Connection.create(ID, WS, authenticated(), true,
        CREATED);

    Connection changed = created.change(newDestination(destination), LATER);

    assertTrue(changed.secretConfigured());
    assertEquals(destination, changed.settings().destination());
  }

  @Test
  void movesTheSecretToANewServerOnlyWithTheSecretGivenAgain() {
    Connection created = Connection.create(ID, WS, authenticated(), true,
        CREATED);

    Connection changed = created.change(new ConnectionChanges(null,
        "https://outro.example.com", null, null, null, null, null,
        ConnectionSecret.of("novo"), false), LATER);

    assertTrue(changed.secretConfigured());
    assertEquals("https://outro.example.com", changed.settings().destination());
  }

  @Test
  void movesToANewServerWhenTheSecretIsRemovedInTheSameChange() {
    Connection created = Connection.create(ID, WS, authenticated(), true,
        CREATED);

    Connection changed = created.change(new ConnectionChanges(null,
        "https://outro.example.com", null, null, "", null, null, null, true),
        LATER);

    assertFalse(changed.secretConfigured());
    assertNull(changed.settings().authHeader());
  }

  @Test
  void changesTheServerOfAConnectionWithoutSecretFreely() {
    Connection created = Connection.create(ID, WS, http(API), false, CREATED);

    Connection changed = created.change(
        newDestination("https://outro.example.com"), LATER);

    assertEquals("https://outro.example.com", changed.settings().destination());
  }

  @Test
  void knowsEachTypeByItsCode() {
    assertEquals(ConnectionType.HTTP, ConnectionType.of("http").orElseThrow());
    assertEquals(ConnectionType.EMAIL,
        ConnectionType.of("email").orElseThrow());
    assertTrue(ConnectionType.of("sms").isEmpty());
  }

  @Test
  void refusesAnEmptyConnectionId() {
    assertThrows(IllegalArgumentException.class, () -> new ConnectionId(" "));
  }
}
