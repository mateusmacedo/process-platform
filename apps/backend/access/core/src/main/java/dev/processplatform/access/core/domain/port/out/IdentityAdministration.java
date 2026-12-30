package dev.processplatform.access.core.domain.port.out;

import java.util.List;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import io.smallrye.mutiny.Uni;

/**
 * Porta da administração de pessoas e do grupo da plataforma no provedor de
 * identidade (ADR 0021, decisão 7).
 *
 * <p>
 * NOTE: {@code create} cria a pessoa no provedor, que manda o convite com a
 * senha temporária, e emite a identidade externa dela; o e-mail do perfil é
 * obrigatório e o nome é opcional. As demais operações localizam a pessoa pela
 * identidade externa. A falha do provedor chega como {@link AccessError} com
 * {@code identity_unavailable}; a pessoa que já existe no provedor, como
 * {@code identity_exists}; a que não existe, como {@code identity_not_found}.
 * {@code platformMembers} lista quem está no grupo da plataforma.
 */
public interface IdentityAdministration {

  Uni<ExternalIdentity> create(Profile profile);

  Uni<Void> deactivate(ExternalIdentity identity);

  Uni<Void> reactivate(ExternalIdentity identity);

  Uni<Void> endSessions(ExternalIdentity identity);

  Uni<Void> addToPlatformGroup(ExternalIdentity identity);

  Uni<Void> removeFromPlatformGroup(ExternalIdentity identity);

  Uni<List<ExternalIdentity>> platformMembers();

  /**
   * NOTE: emite a conta que o provedor tem com este e-mail, ou {@code null};
   * serve para registrar quem foi criado lá e não chegou a ser gravado aqui.
   */
  Uni<ProviderAccount> findByEmail(String email);

  record ProviderAccount(ExternalIdentity identity, boolean emailVerified) {
  }
}
