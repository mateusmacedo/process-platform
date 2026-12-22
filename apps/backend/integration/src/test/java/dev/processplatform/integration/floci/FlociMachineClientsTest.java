package dev.processplatform.integration.floci;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.adapters.out.identity.CognitoMachineClients;
import dev.processplatform.integration.core.domain.model.MachineClient;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderAsyncClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DescribeUserPoolClientRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.OAuthFlowType;

/**
 * O app client de máquina criado no Cognito do Floci. O teste confere o fluxo e
 * o escopo gravados e apaga o client mesmo quando uma conferência falha.
 */
@QuarkusTest
@Tag("floci")
@TestProfile(FlociIntegrationProfile.class)
class FlociMachineClientsTest {

  private static final String USER_POOL = "us-east-1_a69739861";
  private static final String SCOPE = "process-platform-services/integrations.ingest";

  @Inject
  CognitoMachineClients clients;

  @Inject
  CognitoIdentityProviderAsyncClient cognito;

  @Test
  void aClientIsCreatedWithItsScopeAndDeletedTwice() {
    String name = "floci-" + UUID.randomUUID();
    MachineClient client = clients.create(name, SCOPE).await().indefinitely();
    try {
      assertFalse(client.clientId().isBlank());
      assertFalse(client.clientSecret().isBlank());
      assertClientCredentialsOn(client.clientId());
    } finally {
      clients.delete(client.clientId()).await().indefinitely();
      clients.delete(client.clientId()).await().indefinitely();
    }
  }

  private void assertClientCredentialsOn(String clientId) {
    var described = cognito.describeUserPoolClient(
        DescribeUserPoolClientRequest.builder().userPoolId(USER_POOL)
            .clientId(clientId).build())
        .join().userPoolClient();
    assertTrue(described.allowedOAuthScopes().contains(SCOPE));
    assertEquals(OAuthFlowType.CLIENT_CREDENTIALS,
        described.allowedOAuthFlows().get(0));
  }
}
