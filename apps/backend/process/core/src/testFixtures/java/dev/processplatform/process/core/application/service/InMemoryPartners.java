package dev.processplatform.process.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerType;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/**
 * Os parceiros em memória, com as mesmas recusas do adaptador: nome único por
 * tipo no workspace e revisão conferida na alteração e na remoção.
 */
public class InMemoryPartners implements Partners {

  private static final Comparator<Partner> BY_TYPE_AND_NAME = Comparator
      .comparing((Partner partner) -> partner.type().value())
      .thenComparing(Partner::nameKey)
      .thenComparing(partner -> partner.id().value());

  private final Map<PartnerId, Partner> partners = new HashMap<>();

  public void clear() {
    partners.clear();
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

  @Override
  public Uni<Void> add(Partner partner) {
    return Uni.createFrom().voidItem().invoke(() -> {
      requireNameFree(partner);
      partners.put(partner.id(), partner);
    });
  }

  @Override
  public Uni<Void> replace(Partner read, Partner changed) {
    return Uni.createFrom().voidItem().invoke(() -> {
      requireStored(read);
      requireNameFree(changed);
      partners.put(changed.id(), changed);
    });
  }

  @Override
  public Uni<Void> remove(Partner read) {
    return Uni.createFrom().voidItem().invoke(() -> {
      requireStored(read);
      partners.remove(read.id());
    });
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
