package dev.processplatform.run.worker.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerServiceClientConfiguration;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse;

class MachineSecretTest {

  private static final String ARN = "arn:aws:secretsmanager:us-east-1:000000000000:secret:run";

  /** O Secrets Manager em memória, com o texto do segredo dado. */
  private static final class Secrets implements SecretsManagerAsyncClient {

    private final String text;
    private final List<String> asked = new ArrayList<>();

    Secrets(String text) {
      this.text = text;
    }

    @Override
    public CompletableFuture<GetSecretValueResponse> getSecretValue(
        GetSecretValueRequest request) {
      asked.add(request.secretId());
      return CompletableFuture.completedFuture(
          GetSecretValueResponse.builder().secretString(text).build());
    }

    @Override
    public String serviceName() {
      return "secretsmanager";
    }

    @Override
    public SecretsManagerServiceClientConfiguration serviceClientConfiguration() {
      return SecretsManagerServiceClientConfiguration.builder().build();
    }

    @Override
    public void close() {
      asked.clear();
    }
  }

  private static MachineSecret secretOf(Secrets secrets) {
    return new MachineSecret(secrets, () -> ARN);
  }

  @Test
  void givesTheClientSecretOfTheMachineClientReadByTheArn() {
    Secrets secrets = new Secrets(
        "{\"client_id\":\"run-client\",\"client_secret\":\"s3cret\"}");

    Map<String, String> credentials = secretOf(secrets)
        .getCredentials(MachineSecret.NAME);

    assertEquals(Map.of(MachineSecret.KEY, "s3cret"), credentials);
    assertEquals(List.of(ARN), secrets.asked);
  }

  @Test
  void refusesASecretWithoutTheClientSecretOrThatIsNotJson() {
    MachineSecret empty = secretOf(new Secrets("{\"client_id\":\"x\"}"));
    MachineSecret broken = secretOf(new Secrets("not json"));
    MachineSecret missing = secretOf(new Secrets(null));
    MachineSecret blank = secretOf(
        new Secrets("{\"client_id\":\"x\",\"client_secret\":\" \"}"));

    assertThrows(IllegalStateException.class,
        () -> empty.getCredentials(MachineSecret.NAME));
    assertThrows(IllegalStateException.class,
        () -> broken.getCredentials(MachineSecret.NAME));
    assertThrows(IllegalStateException.class,
        () -> missing.getCredentials(MachineSecret.NAME));
    assertThrows(IllegalStateException.class,
        () -> blank.getCredentials(MachineSecret.NAME));
  }
}
