package dev.processplatform.assistance.core.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.assistance.core.domain.model.OpenRequests;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import io.smallrye.mutiny.Uni;

/**
 * As vagas em memória, com a condição de versão da tabela. O teste manda perder
 * disputas e lê as que o serviço declarou perdidas.
 */
public final class InMemoryOpenRequests implements OpenRequestStore {

  public record GivenUp(WorkspaceId workspace, SuggestionId suggestion,
      int attempts) {
  }

  private final Map<String, OpenRequests> stored = new HashMap<>();
  private final List<GivenUp> givenUp = new ArrayList<>();
  private final List<SuggestionId> kept = new ArrayList<>();
  private RuntimeException broken;
  private int disputesToLose;
  private int saves;

  public void loseDisputes(int count) {
    disputesToLose = count;
  }

  public void breakSaves(RuntimeException failure) {
    broken = failure;
  }

  public List<SuggestionId> keptUntilDeadline() {
    return List.copyOf(kept);
  }

  public int saves() {
    return saves;
  }

  public List<GivenUp> givenUp() {
    return List.copyOf(givenUp);
  }

  public Map<SuggestionId, Instant> deadlines(WorkspaceId workspace,
      PersonId person) {
    return current(workspace, person).deadlines();
  }

  @Override
  public Uni<OpenRequests> of(WorkspaceId workspace, PersonId person) {
    return Uni.createFrom().item(() -> current(workspace, person));
  }

  @Override
  public Uni<Boolean> save(WorkspaceId workspace, PersonId person,
      OpenRequests changed) {
    return Uni.createFrom().item(() -> {
      saves++;
      if (broken != null) {
        throw broken;
      }
      if (disputesToLose > 0) {
        disputesToLose--;
        return false;
      }
      if (current(workspace, person).version() != changed.version() - 1) {
        return false;
      }
      stored.put(key(workspace, person), changed);
      return true;
    });
  }

  public void gaveUp(WorkspaceId workspace, SuggestionId suggestion,
      int attempts) {
    givenUp.add(new GivenUp(workspace, suggestion, attempts));
  }

  public void keptUntilDeadline(WorkspaceId workspace,
      SuggestionId suggestion, Throwable cause) {
    kept.add(suggestion);
  }

  private OpenRequests current(WorkspaceId workspace, PersonId person) {
    return stored.getOrDefault(key(workspace, person), OpenRequests.none());
  }

  private static String key(WorkspaceId workspace, PersonId person) {
    return workspace.value() + "#" + person.value();
  }
}
