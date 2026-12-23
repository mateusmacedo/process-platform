package dev.processplatform.machine.client;

import java.time.Duration;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.quarkus.arc.Unremovable;
import io.quarkus.credentials.CredentialsProvider;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Named;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse;

/**
 * O segredo do client de máquina do serviço (ADR 0033), lido no Secrets
 * Manager pelo ARN de {@code machine-client.secret-arn}, que o cliente OIDC
 * usa ao pedir o token pelo provedor de credenciais {@code machine-client}.
 *
 * <p>
 * NOTE: o segredo é o JSON que o Terraform da plataforma grava
 * ({@code client_id} e {@code client_secret}); ele só passa ao cliente OIDC e
 * nunca vai para o log nem para a mensagem de falha.
 */
@ApplicationScoped
@Unremovable
@Named(MachineSecret.NAME)
public class MachineSecret implements CredentialsProvider {

  public static final String NAME = "machine-client";
  public static final String KEY = "secret";
  private static final Duration TIMEOUT = Duration.ofSeconds(10);
  private static final ObjectMapper JSON = new ObjectMapper();

  private final SecretsManagerAsyncClient secrets;
  private final MachineClientSettings settings;

  MachineSecret(SecretsManagerAsyncClient secrets,
      MachineClientSettings settings) {
    this.secrets = secrets;
    this.settings = settings;
  }

  @Override
  public Uni<Map<String, String>> getCredentialsAsync(String providerName) {
    return Uni.createFrom()
        .completionStage(() -> secrets.getSecretValue(
            request -> request.secretId(settings.secretArn())))
        .map(MachineSecret::credentialsOf);
  }

  @Override
  public Map<String, String> getCredentials(String providerName) {
    return getCredentialsAsync(providerName).await().atMost(TIMEOUT);
  }

  private static Map<String, String> credentialsOf(
      GetSecretValueResponse response) {
    JsonNode secret = parsed(response.secretString());
    JsonNode value = secret.path("client_secret");
    if (!value.isTextual() || value.asText().isBlank()) {
      throw new IllegalStateException(
          "O segredo do client de máquina não tem client_secret");
    }
    return Map.of(KEY, value.asText());
  }

  private static JsonNode parsed(String text) {
    try {
      return JSON.readTree(text == null ? "" : text);
    } catch (JsonProcessingException unreadable) {
      throw new IllegalStateException(
          "O segredo do client de máquina não é JSON");
    }
  }
}
