package dev.processplatform.access.adapters.in.rest;

import java.util.Optional;

import org.jose4j.jwt.consumer.JwtContext;
import org.jose4j.jwt.consumer.Validator;

import dev.processplatform.access.config.AccessConfig;
import io.quarkus.arc.Unremovable;
import io.quarkus.oidc.TenantFeature;
import io.quarkus.oidc.runtime.OidcUtils;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Os claims do access token da pessoa que o serviço exige, com nome e valor
 * vindos da configuração: o client que o emitiu e, quando o provedor o emite, o
 * tipo do token (ADR 0021).
 *
 * <p>
 * NOTE: é um validador do token, que o {@code quarkus-oidc} aplica na
 * verificação: o token recusado volta 401. O {@code required-claims} do
 * Quarkus não serve, porque o nome do claim ficaria na chave da propriedade.
 * Ele vale só no tenant padrão; o token de máquina tem o
 * {@link MachineTokenClaims}.
 */
@Unremovable
@ApplicationScoped
@TenantFeature(OidcUtils.DEFAULT_TENANT_ID)
public class AccessTokenClaims implements Validator {

  private final AcceptedToken accepted;

  public AccessTokenClaims(AccessConfig config) {
    AccessConfig.Token token = config.token();
    this.accepted = AcceptedToken.from(token, Optional.of(token.clientId()));
  }

  @Override
  public String validate(JwtContext context) {
    return accepted.refusalOf(context);
  }
}
