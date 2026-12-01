package dev.playground.access.core.access.application.service;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.Membership;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Memberships;
import io.smallrye.mutiny.Uni;
import java.util.ArrayList;
import java.util.List;

class InMemoryMemberships implements Memberships {

  private final List<Membership> stored = new ArrayList<>();

  @Override
  public Uni<Membership> find(WorkspaceId workspace, PersonId person) {
    return Uni.createFrom().item(() -> current(workspace, person));
  }

  @Override
  public Uni<List<Membership>> in(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> stored.stream()
        .filter(member -> member.workspace().equals(workspace)).toList());
  }

  @Override
  public Uni<List<Membership>> of(PersonId person) {
    return Uni.createFrom().item(() -> stored.stream()
        .filter(member -> member.person().equals(person)).toList());
  }

  @Override
  public Uni<Membership> save(Membership membership) {
    return Uni.createFrom().item(() -> {
      long savedVersion = requireCurrentVersion(membership);
      Membership saved = new Membership(membership.workspace(),
          membership.person(), membership.roles(), savedVersion + 1);
      stored.remove(current(membership.workspace(), membership.person()));
      stored.add(saved);
      return saved;
    });
  }

  @Override
  public Uni<Void> remove(Membership membership) {
    return Uni.createFrom().item(() -> {
      requireCurrentVersion(membership);
      stored.remove(current(membership.workspace(), membership.person()));
      return null;
    });
  }

  private long requireCurrentVersion(Membership membership) {
    Membership current = current(membership.workspace(), membership.person());
    long savedVersion = current == null ? 0 : current.version();
    if (membership.version() != savedVersion) {
      throw AccessError.conflict("O membro mudou desde a leitura");
    }
    return savedVersion;
  }

  private Membership current(WorkspaceId workspace, PersonId person) {
    return stored.stream()
        .filter(member -> member.workspace().equals(workspace)
            && member.person().equals(person))
        .findFirst().orElse(null);
  }
}
