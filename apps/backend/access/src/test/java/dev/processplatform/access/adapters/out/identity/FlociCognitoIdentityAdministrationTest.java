package dev.processplatform.access.adapters.out.identity;

import static dev.processplatform.access.adapters.out.identity.FlociCognito.assertFails;
import static dev.processplatform.access.adapters.out.identity.FlociCognito.await;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderAsyncClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDeleteUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminGetUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminGetUserResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;

/**
 * A administração de pessoas contra o pool {@code process-platform-local} do
 * Floci, sem implantar nada: cria uma pessoa descartável, desativa, reativa,
 * põe no grupo da plataforma e tira, encerra as sessões e confere o estado pelo
 * {@code AdminGetUser}. Cada teste usa uma pessoa nova, apagada no fim pelo
 * cliente do teste, e não pela porta.
 *
 * <p>
 * WHY: um JUnit sem {@code @QuarkusTest}, como o
 * {@code FlociWorkspaceDeletionTest}, porque o que se prova é o adaptador
 * contra o provedor; o convite por e-mail é conferido pelo 09.11, que espera
 * a caixa local do SES.
 */
@Tag("floci")
class FlociCognitoIdentityAdministrationTest {

  private final FlociCognito floci = new FlociCognito();
  private final CognitoIdentityProviderAsyncClient cognito = floci.cognito;
  private final String poolId = floci.poolId;
  private final CognitoIdentityAdministration provider = floci.provider;
  private final String email = "probe-" + UUID.randomUUID()
      + "@example.test";
  private ExternalIdentity created;

  @AfterEach
  void deleteThePerson() {
    if (created != null) {
      cognito.adminDeleteUser(AdminDeleteUserRequest.builder()
          .userPoolId(poolId).username(created.subject()).build()).join();
    }
  }

  @Test
  void createsAPersonAndTogglesItsStatus() throws Exception {
    created = await(provider.create(new Profile("Probe Floci", email)));

    assertEquals(FlociCognito.ISSUER, created.issuer());
    assertTrue(stored().enabled());
    assertEquals(email, attribute(stored(), "email"));
    assertEquals("Probe Floci", attribute(stored(), "name"));

    await(provider.deactivate(created));
    assertFalse(stored().enabled());

    await(provider.reactivate(created));
    assertTrue(stored().enabled());
  }

  @Test
  void managesTheMembershipOfThePlatformGroup() {
    created = await(provider.create(new Profile("Probe Floci", email)));

    await(provider.addToPlatformGroup(created));
    assertTrue(await(provider.platformMembers()).contains(created));

    await(provider.removeFromPlatformGroup(created));
    assertFalse(await(provider.platformMembers()).contains(created));
  }

  @Test
  void endsTheSessionsOfThePerson() {
    created = await(provider.create(new Profile("Probe Floci", email)));

    assertDoesNotThrow(() -> await(provider.endSessions(created)));
  }

  @Test
  void reportsAPersonThatAlreadyExists() {
    created = await(provider.create(new Profile("Probe Floci", email)));

    assertEquals(AccessError.Code.IDENTITY_EXISTS,
        assertFails(provider.create(new Profile("Outra", email))).code());
  }

  @Test
  void readsTheProfileOfThePersonBySub() {
    created = await(provider.create(new Profile("Probe Floci", email)));

    assertEquals(new Profile("Probe Floci", email),
        await(provider.profileOf(created)));
  }

  @Test
  void reportsAPersonTheProviderDoesNotKnow() {
    ExternalIdentity stranger = new ExternalIdentity(FlociCognito.ISSUER,
        UUID.randomUUID().toString());

    assertEquals(AccessError.Code.IDENTITY_NOT_FOUND,
        assertFails(provider.deactivate(stranger))
            .code());
  }

  private AdminGetUserResponse stored() throws InterruptedException,
      ExecutionException, TimeoutException {
    return cognito.adminGetUser(AdminGetUserRequest.builder()
        .userPoolId(poolId).username(created.subject()).build())
        .get(FlociCognito.PATIENCE.toSeconds(), TimeUnit.SECONDS);
  }

  private static String attribute(AdminGetUserResponse user, String name) {
    return user.userAttributes().stream()
        .filter(attribute -> name.equals(attribute.name()))
        .map(AttributeType::value).findFirst().orElseThrow();
  }
}
