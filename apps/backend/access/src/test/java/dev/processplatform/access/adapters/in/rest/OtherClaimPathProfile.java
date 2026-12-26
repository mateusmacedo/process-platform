package dev.processplatform.access.adapters.in.rest;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * Configura o serviço para um provedor diferente do Cognito: os grupos em
 * {@code realm_access/roles}, o client em {@code azp} e o tipo do token em
 * {@code typ}, tudo por propriedade, como no Keycloak.
 */
public class OtherClaimPathProfile implements QuarkusTestProfile {

  @Override
  public Map<String, String> getConfigOverrides() {
    String providerUrl = FakeIdentityProvider.serve();
    return Map.of(
        "quarkus.oidc.auth-server-url", providerUrl,
        "quarkus.oidc.user-info-path", providerUrl + "/userinfo",
        "quarkus.oidc.token.issuer", FakeIdentityProvider.ISSUER,
        "quarkus.oidc.roles.role-claim-path", "realm_access/roles",
        "access.token.client-claim", "azp",
        "access.token.client-id", FakeIdentityProvider.CLIENT_ID,
        "access.machine.client-id", FakeIdentityProvider.MACHINE_CLIENT_ID,
        "access.token.use-claim", "typ",
        "access.token.use", "Bearer");
  }
}
