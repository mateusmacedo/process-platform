package dev.processplatform.access.core.application.service;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.port.out.IdentityProfiles;
import io.smallrye.mutiny.Uni;

/** Os perfis que o provedor de identidade guarda, para os testes do núcleo. */
class InMemoryIdentityProfiles implements IdentityProfiles {

  final Map<ExternalIdentity, Profile> profiles = new HashMap<>();
  AccessError failure;
  int reads;

  @Override
  public Uni<Profile> profileOf(ExternalIdentity identity) {
    return Uni.createFrom().deferred(() -> {
      reads++;
      if (failure != null) {
        return Uni.createFrom().failure(failure);
      }
      Profile profile = profiles.get(identity);
      if (profile == null) {
        return Uni.createFrom().failure(
            AccessError.identityNotFound("A pessoa não existe no provedor."));
      }
      return Uni.createFrom().item(profile);
    });
  }
}
