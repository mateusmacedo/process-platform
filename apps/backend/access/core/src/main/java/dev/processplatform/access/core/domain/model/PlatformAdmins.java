package dev.processplatform.access.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.AccessError;

/**
 * Quem administra a plataforma, como o provedor lista o grupo.
 *
 * <p>
 * NOTE: {@code inactive} são as identidades do grupo cuja pessoa está
 * desativada; elas continuam no grupo, mas não agem, então não contam como
 * quem administra.
 */
public record PlatformAdmins(List<ExternalIdentity> members,
    Set<ExternalIdentity> inactive) {

  public PlatformAdmins {
    members = List.copyOf(members);
    inactive = Set.copyOf(inactive);
  }

  public PlatformAdmins(List<ExternalIdentity> members) {
    this(members, Set.of());
  }

  // WHY: sem ninguém no grupo, ninguém mais consegue conceder a administração
  // da plataforma, nem criar workspaces. Retirar quem já não está no grupo não
  // muda nada, então passa.
  public void requireRevocable(ExternalIdentity target) {
    requireNotTheOnlyOneActing(target);
  }

  // WHY: desativar o único administrador que age tranca todos fora, como
  // retirá-lo do grupo.
  public void requireDeactivatable(ExternalIdentity target) {
    requireNotTheOnlyOneActing(target);
  }

  private void requireNotTheOnlyOneActing(ExternalIdentity target) {
    Objects.requireNonNull(target, "target");
    List<ExternalIdentity> acting = members.stream()
        .filter(member -> !inactive.contains(member)).toList();
    if (acting.contains(target) && acting.size() == 1) {
      throw AccessError.lastPlatformAdmin(
          "Esta é a última pessoa que administra a plataforma");
    }
  }
}
