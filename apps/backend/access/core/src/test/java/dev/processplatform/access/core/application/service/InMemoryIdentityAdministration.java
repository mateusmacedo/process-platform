package dev.processplatform.access.core.application.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import io.smallrye.mutiny.Uni;

public class InMemoryIdentityAdministration implements IdentityAdministration {

  static final String ISSUER = "https://issuer.test/pool";

  final Map<ExternalIdentity, Profile> people = new HashMap<>();
  final Set<ExternalIdentity> disabled = new HashSet<>();
  final Set<ExternalIdentity> signedOut = new HashSet<>();
  final Set<ExternalIdentity> platformGroup = new LinkedHashSet<>();
  final Set<ExternalIdentity> unverified = new HashSet<>();
  boolean unavailable;
  final Set<String> unavailableOn = new HashSet<>();
  final Set<String> failingOnce = new HashSet<>();

  @Override
  public Uni<ExternalIdentity> create(Profile profile) {
    return call("create", () -> {
      if (profile.email().isEmpty()) {
        throw AccessError.invalidInput("Informe o e-mail da pessoa.");
      }
      if (emailTaken(profile.email())) {
        throw AccessError.identityExists("A pessoa já existe no provedor.");
      }
      ExternalIdentity identity = new ExternalIdentity(ISSUER,
          UUID.randomUUID().toString());
      people.put(identity, profile);
      return identity;
    });
  }

  @Override
  public Uni<ProviderAccount> findByEmail(String email) {
    return call("findByEmail", () -> people.entrySet().stream()
        .filter(known -> known.getValue().email().equalsIgnoreCase(email))
        .map(known -> new ProviderAccount(known.getKey(),
            !unverified.contains(known.getKey())))
        .findFirst().orElse(null));
  }

  @Override
  public Uni<Void> deactivate(ExternalIdentity identity) {
    return call("deactivate", () -> {
      requirePerson(identity);
      disabled.add(identity);
      return null;
    });
  }

  @Override
  public Uni<Void> reactivate(ExternalIdentity identity) {
    return call("reactivate", () -> {
      requirePerson(identity);
      disabled.remove(identity);
      return null;
    });
  }

  @Override
  public Uni<Void> endSessions(ExternalIdentity identity) {
    return call("endSessions", () -> {
      requirePerson(identity);
      signedOut.add(identity);
      return null;
    });
  }

  @Override
  public Uni<Void> addToPlatformGroup(ExternalIdentity identity) {
    return call("addToPlatformGroup", () -> {
      requirePerson(identity);
      platformGroup.add(identity);
      return null;
    });
  }

  @Override
  public Uni<Void> removeFromPlatformGroup(ExternalIdentity identity) {
    return call("removeFromPlatformGroup", () -> {
      requirePerson(identity);
      platformGroup.remove(identity);
      return null;
    });
  }

  @Override
  public Uni<List<ExternalIdentity>> platformMembers() {
    return call("platformMembers", () -> new ArrayList<>(platformGroup));
  }

  private <T> Uni<T> call(String operation, Supplier<T> action) {
    return Uni.createFrom().item(() -> {
      if (unavailable || unavailableOn.contains(operation)
          || failingOnce.remove(operation)) {
        throw AccessError
            .identityUnavailable("O provedor de identidade não respondeu.");
      }
      return action.get();
    });
  }

  private void requirePerson(ExternalIdentity identity) {
    if (!people.containsKey(identity)) {
      throw AccessError
          .identityNotFound("A pessoa não existe no provedor.");
    }
  }

  private boolean emailTaken(String email) {
    return people.values().stream().anyMatch(
        known -> known.email().toLowerCase(Locale.ROOT)
            .equals(email.toLowerCase(Locale.ROOT)));
  }
}
