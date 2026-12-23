package dev.processplatform.task.adapters.in.rest;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * Liga o cliente OIDC e aponta o Secrets Manager, o provedor do token e o
 * {@code activity-worker} para o {@link FakeWorkerServer}.
 */
public class FakeWorkerProfile implements QuarkusTestProfile {

  @Override
  public Map<String, String> getConfigOverrides() {
    String serverUrl = FakeWorkerServer.serve();
    return Map.of("quarkus.oidc-client.enabled", "true",
        "quarkus.oidc-client.auth-server-url", serverUrl,
        "quarkus.rest-client.activity-worker.url", serverUrl,
        "quarkus.secretsmanager.endpoint-override", serverUrl,
        "quarkus.secretsmanager.aws.credentials.type", "static",
        "quarkus.secretsmanager.aws.credentials.static-provider.access-key-id",
        "test",
        "quarkus.secretsmanager.aws.credentials.static-provider.secret-access-key",
        "test");
  }
}
