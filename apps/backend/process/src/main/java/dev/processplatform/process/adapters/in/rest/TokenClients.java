package dev.processplatform.process.adapters.in.rest;

import java.util.Arrays;
import java.util.Optional;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.jose4j.jwt.MalformedClaimException;
import org.jose4j.jwt.consumer.JwtContext;
import org.jose4j.jwt.consumer.Validator;

import dev.processplatform.process.config.ProcessConfig;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.json.JsonString;

/**
 * Os clients do provedor cujo token o serviço aceita (ADR 0033): o do painel,
 * que chama com o token da pessoa, e os de máquina, que chamam sem pessoa com o
 * escopo que o Cognito dá a eles: o do {@code run}, que lê versões publicadas e
 * conexões, e o do {@code activity-worker}, que só lê conexões.
 *
 * <p>
 * NOTE: é um validador do token, que o {@code quarkus-oidc} aplica na
 * verificação: o token de outro client recusa com 401, como antes recusava o
 * {@code required-claims.client_id}, que só aceita um valor por claim.
 */
@ApplicationScoped
public class TokenClients implements Validator {

  static final String CLIENT_CLAIM = "client_id";
  static final String SCOPE_CLAIM = "scope";

  private final String personClient;
  private final Optional<String> machineClient;
  private final Optional<String> workerClient;
  private final String machineScope;

  public TokenClients(ProcessConfig config) {
    this.personClient = config.token().personClientId();
    this.machineClient = config.token().machineClientId();
    this.workerClient = config.token().workerClientId();
    this.machineScope = config.token().machineScope();
  }

  @Override
  public String validate(JwtContext context) throws MalformedClaimException {
    String client = context.getJwtClaims().getStringClaimValue(CLIENT_CLAIM);
    if (personClient.equals(client) || isMachineClient(client)) {
      return null;
    }
    return "o client_id " + client + " não é aceito";
  }

  /** O token é do client de máquina, e não de uma pessoa. */
  public boolean isMachine(JsonWebToken token) {
    return isMachineClient(textOf(token, CLIENT_CLAIM));
  }

  /** O token é do client de máquina do {@code activity-worker}. */
  public boolean isActivityWorker(JsonWebToken token) {
    return isWorkerClient(textOf(token, CLIENT_CLAIM));
  }

  /** O token de máquina traz o escopo da leitura de versões. */
  public boolean readsVersions(JsonWebToken token) {
    String scopes = textOf(token, SCOPE_CLAIM);
    if (scopes == null) {
      return false;
    }
    return Arrays.asList(scopes.split(" ")).contains(machineScope);
  }

  private boolean isMachineClient(String client) {
    return machineClient.filter(id -> id.equals(client)).isPresent()
        || isWorkerClient(client);
  }

  private boolean isWorkerClient(String client) {
    return workerClient.filter(id -> id.equals(client)).isPresent();
  }

  /**
   * WHY: o {@code client_id} e o {@code scope} não são claims padrão do JWT, e
   * o principal os devolve como valor JSON, e não como texto.
   */
  private static String textOf(JsonWebToken token, String claim) {
    Object value = token.getClaim(claim);
    if (value instanceof JsonString json) {
      return json.getString();
    }
    return value instanceof String text ? text : null;
  }
}
