package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.UUID;

import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.PersonId;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestIdentityAssociation;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;

/**
 * A desativação repetida por quem deixou de administrar a plataforma pula os
 * passos no provedor, e o log diz isso numa linha própria (entrada 58).
 */
@QuarkusTest
@TestSecurity(user = "sub-root", roles = "platform-admins")
@OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
    @Claim(key = "sub", value = "sub-root")})
class SkippedProviderStepsLogTest {

  private final String key = "key-" + UUID.randomUUID();

  @Inject
  AccessSeeds seeds;

  @Inject
  TestIdentityAssociation signedIn;

  private PersonId caio;

  @BeforeEach
  void deactivateOnce() {
    seeds.reset();
    seeds.atTheProvider("sub-root", "Root", "");
    caio = seeds.person("Caio Pulado", "caio@pulado.test");
    deactivate();
  }

  @AfterEach
  void forgetThePeople() {
    seeds.reset();
  }

  @Test
  void logsTheSkippedStepsWithoutNamingAnyone() {
    stopAdministeringThePlatform();

    try (CapturedLog log = CapturedLog.ofTheService()) {
      deactivate();

      List<String> skipped = skippedStepsOf(log);
      assertEquals(1, skipped.size(), () -> log.lines().stream()
          .map(ExtLogRecord::getFormattedMessage).toList().toString());
      String line = skipped.getFirst();
      assertFalse(line.contains(caio.value()), line);
      assertFalse(line.contains("Caio"), line);
      assertFalse(line.contains("@"), line);
      assertFalse(line.contains("sub-"), line);
    }
  }

  @Test
  void doesNotLogSkippedStepsForWhoStillAdministers() {
    try (CapturedLog log = CapturedLog.ofTheService()) {
      deactivate();

      assertEquals(List.of(), skippedStepsOf(log));
    }
  }

  private void deactivate() {
    given().header(IdempotencyKeys.HEADER, key).when()
        .post("/people/{id}/deactivation", caio.value()).then()
        .statusCode(204);
  }

  /** A mesma pessoa, com o mesmo token, agora sem o grupo da plataforma. */
  private void stopAdministeringThePlatform() {
    var current = signedIn.getTestIdentity();
    signedIn.setTestIdentity(QuarkusSecurityIdentity.builder()
        .setPrincipal(current.getPrincipal())
        .addCredentials(current.getCredentials())
        .addAttributes(current.getAttributes()).build());
  }

  private static List<String> skippedStepsOf(CapturedLog log) {
    return log.lines().stream().map(ExtLogRecord::getFormattedMessage)
        .filter(line -> line.contains("operation=deactivate_person")
            && line.contains("reason="))
        .toList();
  }
}
