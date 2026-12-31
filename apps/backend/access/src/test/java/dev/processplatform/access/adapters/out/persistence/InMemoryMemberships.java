package dev.processplatform.access.adapters.out.persistence;

import java.util.UUID;
import java.util.Objects;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.idempotency.NewReceipt;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@Mock
@ApplicationScoped
public class InMemoryMemberships implements Memberships {

  @Inject
  InMemoryReceipts receipts;

  private final Map<Key, Membership> stored = new ConcurrentHashMap<>();
  private final InMemoryGroups groups;
  private final AtomicReference<Supplier<Uni<?>>> afterListing = new AtomicReference<>();

  private final InMemoryRoles roles;

  InMemoryMemberships(InMemoryGroups groups, InMemoryRoles roles) {
    this.groups = groups;
    this.roles = roles;
  }

  @Override
  public Uni<Membership> find(WorkspaceId workspace, PersonId person) {
    return Uni.createFrom().item(() -> stored.get(new Key(workspace, person)));
  }

  @Override
  public Uni<List<Membership>> in(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> stored.values().stream()
        .filter(member -> member.workspace().equals(workspace)).toList())
        .call(listed -> concurrently());
  }

  /**
   * NOTE: o pedido informado roda depois da próxima listagem e antes de quem
   * listou seguir, como um pedido simultâneo.
   */
  public void afterNextListing(Supplier<Uni<?>> concurrent) {
    afterListing.set(concurrent);
  }

  private Uni<?> concurrently() {
    Supplier<Uni<?>> concurrent = afterListing.getAndSet(null);
    return concurrent == null ? Uni.createFrom().voidItem() : concurrent.get();
  }

  @Override
  public Uni<List<Membership>> of(PersonId person) {
    return Uni.createFrom().item(() -> stored.values().stream()
        .filter(member -> member.person().equals(person)).toList());
  }

  @Override
  public Uni<Membership> save(Membership membership) {
    return Uni.createFrom().item(() -> stored.compute(keyOf(membership),
        (key, current) -> membership
            .savedAs(requireCurrentVersion(current, membership) + 1)));
  }

  public Uni<Void> remove(Membership membership, List<DirectoryGroup> left) {
    return Uni.createFrom().item(() -> {
      stored.compute(keyOf(membership), (key, current) -> {
        requireCurrentVersion(current, membership);
        requireUnchangedMark(current, membership);
        return null;
      });
      left.forEach(group -> groups.write(membership.workspace(), group));
      return null;
    });
  }

  /** A marca que o cadastro de um agente deixa no vínculo da supervisora. */
  public void markSupervisor(WorkspaceId workspace, PersonId person) {
    stored.compute(new Key(workspace, person), (key, member) -> {
      if (member == null || member.pending()) {
        throw AccessError.invalidField("supervisorId",
            "A supervisora precisa ser membro ativo do espaço");
      }
      return new Membership(member.workspace(), member.person(),
          member.roles(), member.version(), member.status(),
          member.invitedAt(), member.attributes(),
          UUID.randomUUID().toString());
    });
  }

  private static void requireUnchangedMark(Membership current,
      Membership membership) {
    if (!Objects.equals(current.supervisionMark(),
        membership.supervisionMark())) {
      throw AccessError.preconditionFailed("O membro mudou desde a leitura");
    }
  }

  private static long requireCurrentVersion(Membership current,
      Membership membership) {
    long savedVersion = current == null ? 0 : current.version();
    if (membership.version() != savedVersion) {
      throw AccessError.conflict("O membro mudou desde a leitura");
    }
    return savedVersion;
  }

  private static Key keyOf(Membership membership) {
    return new Key(membership.workspace(), membership.person());
  }

  private record Key(WorkspaceId workspace, PersonId person) {
  }

  @Override
  public Uni<Membership> save(Membership membership, NewReceipt receipt) {
    return receipts.commit(receipt, save(membership));
  }

  @Override
  public Uni<Membership> saveGranting(Membership membership,
      Set<RoleId> granted, NewReceipt receipt) {
    Uni<Membership> write = Uni.createFrom().voidItem()
        .invoke(() -> granted.forEach(
            role -> roles.markAssigned(membership.workspace(), role)))
        .chain(() -> save(membership));
    return receipts.commit(receipt, write);
  }

  @Override
  public Uni<Void> remove(Membership membership, List<DirectoryGroup> left,
      NewReceipt receipt) {
    return receipts.commit(receipt, remove(membership, left));
  }
}
