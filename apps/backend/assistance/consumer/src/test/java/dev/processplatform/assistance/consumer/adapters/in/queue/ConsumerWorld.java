package dev.processplatform.assistance.consumer.adapters.in.queue;

import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.assistance.core.application.service.InMemoryAssistance;
import dev.processplatform.assistance.core.application.service.InMemoryClosures;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.MonthlySpend;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionControl;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.WorkspaceClosure;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.PendingSuggestions;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.assistance.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** As portas de dados do consumidor, em memória. */
@Mock
@ApplicationScoped
public class ConsumerWorld
    implements
      SettingsStore,
      Suggestions,
      Spending,
      SuggestionProgress,
      SpendReservations,
      WorkspaceClosures,
      PendingSuggestions {

  private InMemoryAssistance data = new InMemoryAssistance();
  private InMemoryClosures closures = new InMemoryClosures();
  private final Map<SuggestionId, List<SuggestionPart>> parts = new HashMap<>();
  private final List<Suggestion> seeded = new ArrayList<>();
  private boolean stopRequested;
  private RuntimeException breakage;
  private RuntimeException spendBreakage;

  public void clear() {
    data = new InMemoryAssistance();
    closures = new InMemoryClosures();
    parts.clear();
    seeded.clear();
    stopRequested = false;
    breakage = null;
    spendBreakage = null;
  }

  /** Faz a leitura da sugestão e a marca da exclusão falharem. */
  public void breakWith(RuntimeException cause) {
    breakage = cause;
  }

  /**
   * WHY: o gasto é lido antes de responder e de novo depois; só a segunda
   * leitura é a medida.
   */
  public void breakSpendingOnceConcluded(RuntimeException cause) {
    spendBreakage = cause;
  }

  private boolean hasConcluded() {
    return seeded.stream()
        .anyMatch(one -> !data.stored(one.workspace(), one.id()).isPending());
  }

  public InMemoryAssistance data() {
    return data;
  }

  public void seed(Suggestion suggestion) {
    seeded.add(suggestion);
    data.seed(suggestion);
  }

  public void requestStop() {
    stopRequested = true;
  }

  public WorkspaceClosure closure(WorkspaceId workspace) {
    return closures.closure(workspace);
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
  public Uni<Void> save(AssistanceSettings changed, NewReceipt receipt) {
    return data.save(changed, receipt);
  }

  @Override
  public Uni<Suggestion> find(WorkspaceId workspace, SuggestionId id) {
    return breakage != null
        ? Uni.createFrom().failure(breakage)
        : data.find(workspace, id);
  }

  @Override
  public Uni<Boolean> create(Suggestion suggestion) {
    return data.create(suggestion);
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
    return spendBreakage != null && hasConcluded()
        ? Uni.createFrom().failure(spendBreakage)
        : data.of(workspace, at);
  }

  @Override
  public Uni<List<SuggestionPart>> parts(WorkspaceId workspace,
      SuggestionId id) {
    return Uni.createFrom()
        .item(() -> List.copyOf(parts.getOrDefault(id, List.of())));
  }

  @Override
  public Uni<Boolean> append(Suggestion attempted, SuggestionPart part,
      Instant leaseEnd) {
    parts.computeIfAbsent(attempted.id(), key -> new ArrayList<>()).add(part);
    return Uni.createFrom().item(true);
  }

  private final List<String> stages = new ArrayList<>();

  public List<String> stages() {
    return List.copyOf(stages);
  }

  @Override
  public Uni<Boolean> enter(Suggestion attempted, SuggestionStage stage,
      String tool) {
    stages.add(tool == null ? stage.value() : stage.value() + ":" + tool);
    return Uni.createFrom().item(true);
  }

  @Override
  public Uni<Boolean> renew(Suggestion attempted, Instant leaseEnd) {
    return Uni.createFrom().item(true);
  }

  @Override
  public Uni<SuggestionControl> control(WorkspaceId workspace,
      SuggestionId id) {
    return Uni.createFrom().item(() -> {
      Suggestion current = data.stored(workspace, id);
      if (current == null || !current.isPending()) {
        return SuggestionControl.ENDED;
      }
      return stopRequested
          ? SuggestionControl.STOP_REQUESTED
          : SuggestionControl.RUNNING;
    });
  }

  @Override
  public Uni<Boolean> reserve(Suggestion attempted, int call,
      long ceilingMicros, Instant at) {
    return Uni.createFrom().item(true);
  }

  @Override
  public Uni<Void> settle(Suggestion attempted, int call, long costMicros,
      Instant at) {
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> markClosed(WorkspaceClosure closure) {
    return breakage != null
        ? Uni.createFrom().failure(breakage)
        : closures.markClosed(closure);
  }

  @Override
  public Uni<Boolean> isClosed(WorkspaceId workspace) {
    return closures.isClosed(workspace);
  }

  @Override
  public Uni<List<Suggestion>> pendingIn(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> seeded.stream()
        .map(one -> data.stored(one.workspace(), one.id()))
        .filter(one -> one.workspace().equals(workspace) && one.isPending())
        .toList());
  }
}
