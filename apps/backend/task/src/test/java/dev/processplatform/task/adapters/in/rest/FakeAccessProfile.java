package dev.processplatform.task.adapters.in.rest;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * Aponta o cliente REST de verdade e o provedor de identidade para o
 * {@link FakeAccessServer}.
 */
public class FakeAccessProfile implements QuarkusTestProfile {

  @Override
  public Map<String, String> getConfigOverrides() {
    String serverUrl = FakeAccessServer.serve();
    return Map.of("quarkus.rest-client.access.url", serverUrl,
        "quarkus.oidc.auth-server-url", serverUrl);
  }
}
