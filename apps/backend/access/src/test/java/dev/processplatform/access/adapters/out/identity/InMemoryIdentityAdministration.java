package dev.processplatform.access.adapters.out.identity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.IdentityProfiles;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Substitui o adaptador do Cognito nos testes da aplicação.
 *
 * <p>
 * NOTE: {@code profileReads} conta as leituras de perfil por identidade, e não
 * no total, porque o armazenamento vale para todos os testes da aplicação.
 */
@Mock
@ApplicationScoped
public class InMemoryIdentityAdministration
    implements
      IdentityAdministration,
      IdentityProfiles {

  public static final String ISSUER = "https://issuer.test/pool";

  private final Map<ExternalIdentity, Profile> known = new ConcurrentHashMap<>();
  private final Set<ExternalIdentity> platformGroup = ConcurrentHashMap
      .newKeySet();
  private final Set<ExternalIdentity> disabled = ConcurrentHashMap
      .newKeySet();
  private final Set<ExternalIdentity> signedOut = ConcurrentHashMap
      .newKeySet();
  private final Map<ExternalIdentity, Integer> reads = new ConcurrentHashMap<>();
  private final Set<ExternalIdentity> unverified = ConcurrentHashMap
      .newKeySet();
  private volatile boolean unavailable;

  public void enroll(ExternalIdentity identity, Profile profile) {
    known.put(identity, profile);
  }

  public void addToGroup(ExternalIdentity identity) {
    platformGroup.add(identity);
  }

  public Set<ExternalIdentity> group() {
    return Set.copyOf(platformGroup);
  }

  public void failing(boolean failing) {
    unavailable = failing;
  }

  public boolean knows(String email) {
    return emailTaken(email);
  }

  public int profileReads(ExternalIdentity identity) {
    return reads.getOrDefault(identity, 0);
  }

  public boolean isDisabled(ExternalIdentity identity) {
    return disabled.contains(identity);
  }

  public boolean hasEndedSessions(ExternalIdentity identity) {
    return signedOut.contains(identity);
  }

  public void unconfirmedEmail(ExternalIdentity identity) {
    unverified.add(identity);
  }

  public void reset() {
    unverified.clear();
    platformGroup.clear();
    disabled.clear();
    signedOut.clear();
    unavailable = false;
  }

  @Override
  public Uni<ProviderAccount> findByEmail(String email) {
    return call(() -> known.entrySet().stream()
        .filter(account -> account.getValue().email().equalsIgnoreCase(email))
        .map(account -> new ProviderAccount(account.getKey(),
            !unverified.contains(account.getKey())))
        .findFirst().orElse(null));
  }

  @Override
  public Uni<ExternalIdentity> create(Profile profile) {
    return call(() -> {
      if (profile.email().isEmpty()) {
        throw AccessError.invalidInput("Informe o e-mail da pessoa.");
      }
      if (emailTaken(profile.email())) {
        throw AccessError.identityExists("A pessoa já existe no provedor.");
      }
      ExternalIdentity identity = new ExternalIdentity(ISSUER,
          "sub-" + UUID.randomUUID());
      known.put(identity, profile);
      return identity;
    });
  }

  @Override
  public Uni<Profile> profileOf(ExternalIdentity identity) {
    reads.merge(identity, 1, Integer::sum);
    return call(() -> {
      requireKnown(identity);
      return known.get(identity);
    });
  }

  @Override
  public Uni<Void> deactivate(ExternalIdentity identity) {
    return call(() -> {
      requireKnown(identity);
      disabled.add(identity);
      return null;
    });
  }

  @Override
  public Uni<Void> reactivate(ExternalIdentity identity) {
    return call(() -> {
      requireKnown(identity);
      disabled.remove(identity);
      return null;
    });
  }

  @Override
  public Uni<Void> endSessions(ExternalIdentity identity) {
    return call(() -> {
      requireKnown(identity);
      signedOut.add(identity);
      return null;
    });
  }

  @Override
  public Uni<Void> addToPlatformGroup(ExternalIdentity identity) {
    return call(() -> {
      requireKnown(identity);
      platformGroup.add(identity);
      return null;
    });
  }

  @Override
  public Uni<Void> removeFromPlatformGroup(ExternalIdentity identity) {
    return call(() -> {
      requireKnown(identity);
      platformGroup.remove(identity);
      return null;
    });
  }

  @Override
  public Uni<List<ExternalIdentity>> platformMembers() {
    return call(() -> new ArrayList<>(platformGroup));
  }

  private <T> Uni<T> call(Supplier<T> action) {
    return Uni.createFrom().item(() -> {
      if (unavailable) {
        throw AccessError
            .identityUnavailable("O provedor de identidade não respondeu.");
      }
      return action.get();
    });
  }

  private Void requireKnown(ExternalIdentity identity) {
    if (!known.containsKey(identity)) {
      throw AccessError.identityNotFound("A pessoa não existe no provedor.");
    }
    return null;
  }

  private boolean emailTaken(String email) {
    String wanted = email.toLowerCase(Locale.ROOT);
    return known.values().stream()
        .anyMatch(profile -> profile.email().toLowerCase(Locale.ROOT)
            .equals(wanted));
  }
}
