package dev.processplatform.process.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerType;
import dev.processplatform.process.core.domain.model.PartnerUse;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/**
 * Os parceiros em memória, com as mesmas recusas do adaptador: nome único por
 * tipo no workspace, revisão conferida na alteração e na remoção e o parceiro
 * citado por versão publicada que não sai.
 */
public class InMemoryPartners implements Partners {

  private static final Comparator<Partner> BY_TYPE_AND_NAME = Comparator
      .comparing((Partner partner) -> partner.type().value())
      .thenComparing(Partner::nameKey)
      .thenComparing(partner -> partner.id().value());

  private final Map<PartnerId, Partner> partners = new HashMap<>();
  private final Map<PartnerId, List<PartnerUse>> uses = new HashMap<>();

  private InMemoryReceipts receipts = new InMemoryReceipts();

  /** Onde as gravações com chave deixam o recibo, como a transação. */
  public void recordIn(InMemoryReceipts target) {
    receipts = target;
  }

  public void clear() {
    partners.clear();
    uses.clear();
  }

  public int size() {
    return partners.size();
  }

  public Partner get(WorkspaceId workspace, PartnerId id) {
    Partner found = partners.get(id);
    if (found == null || !found.workspace().equals(workspace)) {
      return null;
    }
    return found;
  }

  /**
   * Recusa com {@code conflict}, sem marcar nada, quando algum parceiro não
   * existe no workspace, como a transação da publicação.
   */
  public void requireAll(WorkspaceId workspace, Set<PartnerId> ids) {
    for (PartnerId id : ids) {
      if (get(workspace, id) == null) {
        throw ProcessError.conflict("parceiro removido");
      }
    }
  }

  /** O que a publicação grava no índice de uso de cada parceiro. */
  public void markUsed(Set<PartnerId> ids, PartnerUse use) {
    for (PartnerId id : ids) {
      uses.computeIfAbsent(id, partner -> new ArrayList<>()).add(use);
    }
  }

  @Override
  public Uni<List<PartnerUse>> uses(WorkspaceId workspace, PartnerId id) {
    return Uni.createFrom().item(() -> usesOf(workspace, id));
  }

  private List<PartnerUse> usesOf(WorkspaceId workspace, PartnerId id) {
    if (get(workspace, id) == null) {
      return List.of();
    }
    return List.copyOf(uses.getOrDefault(id, List.of()));
  }

  @Override
  public Uni<List<Partner>> list(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> sortedOf(workspace));
  }

  @Override
  public Uni<List<Partner>> list(WorkspaceId workspace, PartnerType type) {
    return Uni.createFrom().item(() -> sortedOf(workspace).stream()
        .filter(partner -> partner.type() == type).toList());
  }

  @Override
  public Uni<Partner> find(WorkspaceId workspace, PartnerId id) {
    return Uni.createFrom().item(() -> get(workspace, id));
  }

  public Uni<Void> add(Partner partner) {
    return Uni.createFrom().voidItem().invoke(() -> {
      requireNameFree(partner);
      partners.put(partner.id(), partner);
    });
  }

  public Uni<Void> replace(Partner read, Partner changed) {
    return Uni.createFrom().voidItem().invoke(() -> {
      requireStored(read);
      requireNameFree(changed);
      partners.put(changed.id(), changed);
    });
  }

  public Uni<Void> remove(Partner read) {
    return Uni.createFrom().voidItem().invoke(() -> {
      requireStored(read);
      if (uses.containsKey(read.id())) {
        throw ProcessError.partnerInUse("parceiro usado");
      }
      partners.remove(read.id());
    });
  }

  @Override
  public Uni<Void> add(Partner partner, CommandContext context) {
    return add(partner).invoke(
        () -> receipts.store(partner.workspace(), context, partner));
  }

  @Override
  public Uni<Void> replace(Partner read, Partner changed,
      CommandContext context) {
    return replace(read, changed).invoke(
        () -> receipts.store(changed.workspace(), context, changed));
  }

  /** NOTE: a remoção não tem resposta; o resultado só marca a chave. */
  @Override
  public Uni<Void> remove(Partner read, CommandContext context) {
    return remove(read).invoke(
        () -> receipts.store(read.workspace(), context, Boolean.TRUE));
  }

  private List<Partner> sortedOf(WorkspaceId workspace) {
    List<Partner> found = new ArrayList<>();
    for (Partner partner : partners.values()) {
      if (partner.workspace().equals(workspace)) {
        found.add(partner);
      }
    }
    found.sort(BY_TYPE_AND_NAME);
    return found;
  }

  private void requireStored(Partner read) {
    Partner stored = get(read.workspace(), read.id());
    if (stored == null || stored.revision() != read.revision()) {
      throw ProcessError.preconditionFailed("o parceiro mudou");
    }
  }

  private void requireNameFree(Partner partner) {
    for (Partner other : sortedOf(partner.workspace())) {
      boolean sameName = other.type() == partner.type()
          && other.nameKey().equals(partner.nameKey());
      if (sameName && !other.id().equals(partner.id())) {
        throw ProcessError.conflict("nome tomado");
      }
    }
  }
}
