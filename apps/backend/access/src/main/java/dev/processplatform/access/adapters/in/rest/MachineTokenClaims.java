package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import org.jose4j.jwt.consumer.JwtContext;
import org.jose4j.jwt.consumer.Validator;

import dev.processplatform.access.config.AccessConfig;
import io.quarkus.arc.Unremovable;
import io.quarkus.oidc.TenantFeature;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Os claims do token de máquina dos serviços que consultam sem pessoa (ADR
 * 0033): o diretório e a situação do workspace. Ele só vale nas rotas de
 * {@code quarkus.oidc.machine.tenant-paths}: nelas, o token da pessoa recusa
 * com 401, e nas outras é o de máquina que recusa ({@link AccessTokenClaims}).
 *
 * <p>
 * NOTE: sem client configurado, as consultas não aceitam token nenhum.
 */
@Unremovable
@ApplicationScoped
@TenantFeature(MachineTokenClaims.TENANT)
public class MachineTokenClaims implements Validator {

  static final String TENANT = "machine";

  private final AcceptedToken accepted;

  public MachineTokenClaims(AccessConfig config) {
    this.accepted = AcceptedToken.from(config.token(),
        config.machine().clientIds().orElse(List.of()));
  }

  @Override
  public String validate(JwtContext context) {
    return accepted.refusalOf(context);
  }
}
