package dev.processplatform.access.core.application.service;

import java.util.UUID;
import java.util.Objects;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

class InMemoryMemberships implements Memberships {

  InMemoryReceipts receipts = new InMemoryReceipts();
  private final List<Membership> stored = new ArrayList<>();
  private final InMemoryGroups groups;

  Set<RoleId> lastGranted;

  InMemoryMemberships() {
    this(new InMemoryGroups());
  }

  InMemoryMemberships(InMemoryGroups groups) {
    this.groups = groups;
  }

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
      Membership saved = membership.savedAs(savedVersion + 1);
      stored.remove(current(membership.workspace(), membership.person()));
      stored.add(saved);
      return saved;
    });
  }

  public Uni<Void> remove(Membership membership, List<DirectoryGroup> left) {
    return Uni.createFrom().item(() -> {
      requireCurrentVersion(membership);
      requireUnchangedMark(membership);
      left.forEach(group -> groups
          .requireCurrentVersion(membership.workspace(), group));
      left.forEach(group -> groups.write(membership.workspace(), group));
      stored.remove(current(membership.workspace(), membership.person()));
      return null;
    });
  }

  /** A marca que o cadastro de um agente deixa no vínculo da supervisora. */
  void markSupervisor(WorkspaceId workspace, PersonId person) {
    Membership member = current(workspace, person);
    if (member == null || member.pending()) {
      throw AccessError.invalidField("supervisorId",
          "A supervisora precisa ser membro ativo do espaço");
    }
    stored.remove(member);
    stored.add(new Membership(member.workspace(), member.person(),
        member.roles(), member.version(), member.status(), member.invitedAt(),
        member.attributes(), UUID.randomUUID().toString()));
  }

  private void requireUnchangedMark(Membership membership) {
    Membership current = current(membership.workspace(), membership.person());
    if (!Objects.equals(current.supervisionMark(),
        membership.supervisionMark())) {
      throw AccessError.preconditionFailed("O membro mudou desde a leitura");
    }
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

  @Override
  public Uni<Membership> save(Membership membership, NewReceipt receipt) {
    return receipts.commit(receipt, save(membership));
  }

  @Override
  public Uni<Membership> saveGranting(Membership membership,
      Set<RoleId> granted, NewReceipt receipt) {
    lastGranted = granted;
    return save(membership, receipt);
  }

  @Override
  public Uni<Void> remove(Membership membership, List<DirectoryGroup> left,
      NewReceipt receipt) {
    return receipts.commit(receipt, remove(membership, left));
  }
}
