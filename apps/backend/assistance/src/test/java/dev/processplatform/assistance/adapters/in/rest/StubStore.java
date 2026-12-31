package dev.processplatform.assistance.adapters.in.rest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.InMemoryAssistance;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.RecordedResolution;
import dev.processplatform.assistance.core.domain.model.MonthlySpend;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionChange;
import dev.processplatform.assistance.core.domain.model.SuggestionChanges;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ChangedSuggestions;
import dev.processplatform.assistance.core.domain.port.out.PendingSuggestions;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import dev.processplatform.assistance.core.domain.port.out.SuggestionPartsAfter;
import dev.processplatform.assistance.core.domain.port.out.SuggestionResolutions;
import dev.processplatform.assistance.core.domain.port.out.SuggestionStops;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * As portas de dados da API, em memória.
 *
 * <p>
 * WHY: o espaço excluído é imitado como a persistência o recusa, na escrita
 * que cria o pedido ou grava a configuração.
 */
@Mock
@ApplicationScoped
public class StubStore
    implements
      SettingsStore,
      Suggestions,
      Spending,
      SuggestionStops,
      SuggestionPartsAfter,
      ChangedSuggestions,
      PendingSuggestions,
      SuggestionResolutions {

  private InMemoryAssistance data = new InMemoryAssistance();
  private final Map<SuggestionId, List<SuggestionPart>> parts = new HashMap<>();
  private final List<Suggestion> known = new ArrayList<>();
  private final List<SuggestionId> stopped = new ArrayList<>();
  private final List<SuggestionChange> changed = new ArrayList<>();
  private String changesWorkspace = "";
  private boolean workspaceClosed;
  private boolean spendUnreadable;
  private int spendReads;

  public void clear() {
    data = new InMemoryAssistance();
    parts.clear();
    known.clear();
    stopped.clear();
    changed.clear();
    changesWorkspace = "";
    workspaceClosed = false;
    spendUnreadable = false;
    spendReads = 0;
  }

  public int spendReads() {
    return spendReads;
  }

  public void loseTheSpend() {
    spendUnreadable = true;
  }

  public InMemoryAssistance data() {
    return data;
  }

  public void seed(Suggestion suggestion) {
    known.add(suggestion);
    data.seed(suggestion);
  }

  public void closeWorkspace() {
    workspaceClosed = true;
  }

  public void addPart(SuggestionId id, SuggestionPart part) {
    parts.computeIfAbsent(id, key -> new ArrayList<>()).add(part);
  }

  public void addChange(WorkspaceId workspace, SuggestionChange change) {
    changesWorkspace = workspace.value();
    changed.add(change);
  }

  public List<SuggestionId> stopRequests() {
    return List.copyOf(stopped);
  }

  @Override
  public Uni<AssistanceSettings> of(WorkspaceId workspace) {
    return data.of(workspace);
  }

  @Override
  public Uni<Receipt> receiptOf(WorkspaceId workspace, ReceiptScope scope) {
    return data.receiptOf(workspace, scope);
  }

  @Override
  public Uni<Void> save(AssistanceSettings settings, NewReceipt receipt) {
    if (workspaceClosed) {
      return Uni.createFrom().failure(AssistanceError.workspaceDeleted());
    }
    return data.save(settings, receipt);
  }

  @Override
  public Uni<Suggestion> find(WorkspaceId workspace, SuggestionId id) {
    return data.find(workspace, id);
  }

  @Override
  public Uni<Boolean> create(Suggestion suggestion) {
    if (workspaceClosed) {
      return Uni.createFrom().failure(AssistanceError.workspaceDeleted());
    }
    return data.create(suggestion).invoke(created -> {
      if (created) {
        known.add(suggestion);
      }
    });
  }

  @Override
  public Uni<Boolean> claim(Suggestion attempted) {
    return data.claim(attempted);
  }

  @Override
  public Uni<Boolean> conclude(Suggestion concluded) {
    return data.conclude(concluded);
  }

  @Override
  public Uni<Boolean> concludeAttempt(Suggestion concluded) {
    return data.concludeAttempt(concluded);
  }

  @Override
  public Uni<Void> discardParts(WorkspaceId workspace, SuggestionId id) {
    return data.discardParts(workspace, id);
  }

  @Override
  public Uni<MonthlySpend> of(WorkspaceId workspace, Instant at) {
    spendReads++;
    if (spendUnreadable) {
      return Uni.createFrom()
          .failure(new IllegalStateException("tabela fora do ar"));
    }
    return data.of(workspace, at);
  }

  @Override
  public Uni<Boolean> requestStop(WorkspaceId workspace, SuggestionId id) {
    return Uni.createFrom().item(() -> {
      Suggestion current = data.stored(workspace, id);
      if (current == null || !current.isPending()) {
        return false;
      }
      stopped.add(id);
      return true;
    });
  }

  @Override
  public Uni<List<Suggestion>> pendingIn(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> known.stream()
        .map(one -> data.stored(one.workspace(), one.id()))
        .filter(one -> one.workspace().equals(workspace) && one.isPending())
        .toList());
  }

  @Override
  public Uni<List<SuggestionPart>> partsAfter(WorkspaceId workspace,
      SuggestionId id, int seq) {
    return Uni.createFrom().item(parts.getOrDefault(id, List.of()).stream()
        .filter(part -> part.seq() > seq).toList());
  }

  @Override
  public Uni<SuggestionChanges> after(WorkspaceId workspace,
      Optional<String> cursor) {
    List<SuggestionChange> found = workspace.value().equals(changesWorkspace)
        ? List.copyOf(changed)
        : List.of();
    return Uni.createFrom()
        .item(new SuggestionChanges(found, "cursor-1", false));
  }

  @Override
  public Uni<Boolean> resolve(WorkspaceId workspace, SuggestionId id,
      RecordedResolution resolution) {
    return data.resolve(workspace, id, resolution);
  }

  @Override
  public Uni<RecordedResolution> resolutionOf(WorkspaceId workspace,
      SuggestionId id) {
    return data.resolutionOf(workspace, id);
  }
}
