package dev.processplatform.access.adapters.in.rest;

import java.util.Optional;

import org.jose4j.jwt.consumer.JwtContext;
import org.jose4j.jwt.consumer.Validator;

import dev.processplatform.access.config.AccessConfig;
import io.quarkus.arc.Unremovable;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Os claims do access token que o serviço exige, com nome e valor vindos da
 * configuração: o client que o emitiu e, quando o provedor o emite, o tipo do
 * token (ADR 0021).
 *
 * <p>
 * NOTE: é um validador do token, que o {@code quarkus-oidc} aplica na
 * verificação: o token recusado volta 401. O {@code required-claims} do
 * Quarkus não serve, porque o nome do claim ficaria na chave da propriedade.
 */
@Unremovable
@ApplicationScoped
public class AccessTokenClaims implements Validator {

  private final String clientClaim;
  private final String clientId;
  private final Optional<String> useClaim;
  private final Optional<String> use;

  public AccessTokenClaims(AccessConfig config) {
    AccessConfig.Token token = config.token();
    if (token.useClaim().isPresent() != token.use().isPresent()) {
      throw new IllegalStateException(
          "access.token.use-claim e access.token.use andam juntos");
    }
    this.clientClaim = token.clientClaim();
    this.clientId = token.clientId();
    this.useClaim = token.useClaim();
    this.use = token.use();
  }

  @Override
  public String validate(JwtContext context) {
    Object client = context.getJwtClaims().getClaimValue(clientClaim);
    if (!clientId.equals(client)) {
      return "o token não é de um client aceito";
    }
    if (useClaim.isPresent()) {
      Object tokenUse = context.getJwtClaims().getClaimValue(useClaim.get());
      if (!use.get().equals(tokenUse)) {
        return "o token não é do tipo aceito";
      }
    }
    return null;
  }
}
