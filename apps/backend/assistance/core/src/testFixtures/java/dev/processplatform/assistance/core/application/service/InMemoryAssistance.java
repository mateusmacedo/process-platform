package dev.processplatform.assistance.core.application.service;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.port.out.SuggestionResolutions;
import dev.processplatform.assistance.core.domain.model.RecordedResolution;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.MonthlySpend;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import dev.processplatform.assistance.core.domain.port.out.SuggestionQueue;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import io.smallrye.mutiny.Uni;

/**
 * A tabela e a fila em memória, com as condições das escritas condicionais do
 * DynamoDB (id novo, revisão, contagem de tentativas e estado) e a fila que o
 * teste manda falhar.
 */
public final class InMemoryAssistance
    implements
      SettingsStore,
      Suggestions,
      Spending,
      SuggestionQueue,
      SuggestionResolutions {

  public static final long LIMIT_MICROS = 10_000_000;

  private final List<SuggestionId> discarded = new ArrayList<>();
  private final Map<WorkspaceId, AssistanceSettings> settings = new HashMap<>();
  private final Map<String, Suggestion> suggestions = new HashMap<>();
  private final Map<String, Long> spent = new HashMap<>();
  private final Map<ReceiptScope, Receipt> receipts = new HashMap<>();
  private final List<SuggestionId> sent = new ArrayList<>();
  private final Map<String, RecordedResolution> resolutions = new HashMap<>();
  private boolean queueDown;

  /** Como a escrita condicional: só a sugestão que existe e não tem desfecho. */
  @Override
  public Uni<Boolean> resolve(WorkspaceId workspace, SuggestionId id,
      RecordedResolution resolution) {
    String key = key(workspace, id);
    return Uni.createFrom().item(suggestions.containsKey(key)
        && resolutions.putIfAbsent(key, resolution) == null);
  }

  @Override
  public Uni<RecordedResolution> resolutionOf(WorkspaceId workspace,
      SuggestionId id) {
    return Uni.createFrom().item(resolutions.get(key(workspace, id)));
  }

  public void seed(AssistanceSettings current) {
    settings.put(current.workspace(), current);
  }

  public void seed(Suggestion suggestion) {
    suggestions.put(key(suggestion.workspace(), suggestion.id()), suggestion);
  }

  public void spend(WorkspaceId workspace, long micros, Instant at) {
    spent.merge(month(workspace, at), micros, Long::sum);
  }

  public void takeQueueDown() {
    queueDown = true;
  }

  public void bringQueueBack() {
    queueDown = false;
  }

  /** Os ids na ordem em que chegaram à fila, com as repetições. */
  public List<SuggestionId> sent() {
    return List.copyOf(sent);
  }

  public Suggestion stored(WorkspaceId workspace, SuggestionId id) {
    return suggestions.get(key(workspace, id));
  }

  public int count() {
    return suggestions.size();
  }

  @Override
  public Uni<AssistanceSettings> of(WorkspaceId workspace) {
    return Uni.createFrom().item(settings.getOrDefault(workspace,
        AssistanceSettings.untouched(workspace)));
  }

  @Override
  public Uni<Receipt> receiptOf(WorkspaceId workspace, ReceiptScope scope) {
    return Uni.createFrom().item(receipts.get(scope));
  }

  @Override
  public Uni<Void> save(AssistanceSettings changed, NewReceipt receipt) {
    AssistanceSettings current = settings.getOrDefault(changed.workspace(),
        AssistanceSettings.untouched(changed.workspace()));
    if (current.revision() != changed.revision() - 1) {
      return Uni.createFrom().failure(AssistanceError.preconditionFailed());
    }
    settings.put(changed.workspace(), changed);
    receipts.put(receipt.scope(),
        new Receipt(receipt.requestHash(), receipt.result()));
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Suggestion> find(WorkspaceId workspace, SuggestionId id) {
    return Uni.createFrom().item(stored(workspace, id));
  }

  @Override
  public Uni<Boolean> create(Suggestion suggestion) {
    String key = key(suggestion.workspace(), suggestion.id());
    return Uni.createFrom()
        .item(suggestions.putIfAbsent(key, suggestion) == null);
  }

  @Override
  public Uni<Boolean> claim(Suggestion attempted) {
    Suggestion current = stored(attempted.workspace(), attempted.id());
    boolean free = current.isPending()
        && current.attempts() == attempted.attempts() - 1;
    if (free) {
      seed(attempted);
    }
    return Uni.createFrom().item(free);
  }

  @Override
  public Uni<Boolean> conclude(Suggestion concluded) {
    boolean open = stored(concluded.workspace(), concluded.id()).isPending();
    if (open) {
      seed(concluded);
    }
    return Uni.createFrom().item(open);
  }

  /** As sugestões que tiveram as partes apagadas, na ordem. */
  public List<SuggestionId> discarded() {
    return List.copyOf(discarded);
  }

  @Override
  public Uni<Boolean> concludeAttempt(Suggestion concluded) {
    Suggestion current = stored(concluded.workspace(), concluded.id());
    return current.attempts() == concluded.attempts()
        ? conclude(concluded)
        : Uni.createFrom().item(false);
  }

  @Override
  public Uni<Void> discardParts(WorkspaceId workspace, SuggestionId id) {
    discarded.add(id);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<MonthlySpend> of(WorkspaceId workspace, Instant at) {
    return Uni.createFrom().item(new MonthlySpend(
        spent.getOrDefault(month(workspace, at), 0L), LIMIT_MICROS));
  }

  @Override
  public Uni<Void> send(WorkspaceId workspace, SuggestionId id) {
    if (queueDown) {
      return Uni.createFrom()
          .failure(new IllegalStateException("fila fora do ar"));
    }
    sent.add(id);
    return Uni.createFrom().voidItem();
  }

  private static String key(WorkspaceId workspace, SuggestionId id) {
    return workspace.value() + "#" + id.value();
  }

  private static String month(WorkspaceId workspace, Instant at) {
    return workspace.value() + "#" + YearMonth.from(at.atZone(ZoneOffset.UTC));
  }
}
