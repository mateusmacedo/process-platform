package dev.processplatform.access.core.domain.port.out;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import io.smallrye.mutiny.Uni;

/**
 * Porta da leitura do perfil que o provedor de identidade guarda de uma pessoa.
 *
 * <p>
 * NOTE: nome ou e-mail que o provedor não tem chegam vazios. A falha do
 * provedor chega como {@link AccessError} com {@code identity_unavailable}, e a
 * identidade que ele não conhece, como {@code identity_not_found}.
 */
public interface IdentityProfiles {

  Uni<Profile> profileOf(ExternalIdentity identity);
}
