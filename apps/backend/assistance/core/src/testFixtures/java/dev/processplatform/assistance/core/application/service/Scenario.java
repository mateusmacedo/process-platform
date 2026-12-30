package dev.processplatform.assistance.core.application.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.DraftSnapshot;
import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.assistance.core.domain.model.RequestLimits;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionBase;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionRequest;
import dev.processplatform.assistance.core.domain.model.SuggestionSelection;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.support.MovingClock;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.inference.domain.model.InferenceProvider;

/**
 * O cenário comum dos testes: o espaço com a chave ligada, a Ana, que pode
 * criar e alterar processos, e o rascunho da compra na revisão 7.
 */
public final class Scenario {

  public static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  public static final WorkspaceId OTHER_WORKSPACE = new WorkspaceId("w-2");
  public static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");
  public static final IdempotencyKey KEY = new IdempotencyKey("key-1");
  public static final String PROCESS = "p-1";
  public static final long REVISION = 7;
  public static final RequestLimits LIMITS = new RequestLimits(400, 6_000,
      Duration.ofMinutes(2), Duration.ofHours(1));

  public final InMemoryAssistance store = new InMemoryAssistance();
  public final InMemoryDrafts drafts = new InMemoryDrafts();
  public final InMemoryOpenRequests openRequests = new InMemoryOpenRequests();
  public final InMemoryClosures closures = new InMemoryClosures();
  public final MovingClock clock = new MovingClock(NOW);
  public final FakeGrants grants = new FakeGrants().allow(WORKSPACE,
      AssistancePermission.READ_PROCESSES,
      AssistancePermission.CREATE_PROCESSES,
      AssistancePermission.UPDATE_PROCESSES);

  public Scenario() {
    store.seed(enabled(WORKSPACE));
    drafts.put(WORKSPACE, PROCESS,
        new DraftSnapshot(REVISION, Purchase.graph()));
  }

  /** A chave ligada uma hora antes do primeiro pedido, com a Anthropic. */
  public static AssistanceSettings enabled(WorkspaceId workspace) {
    return AssistanceSettings.untouched(workspace).change(true,
        InferenceProvider.ANTHROPIC, 0, FakeGrants.ANA,
        NOW.minus(Duration.ofHours(1)));
  }

  public static AssistanceSettings disabled(AssistanceSettings current,
      Instant now) {
    return current.change(false, current.provider(), current.revision(),
        FakeGrants.ANA, now);
  }

  public static SuggestionBase base() {
    return new SuggestionBase(PROCESS, REVISION, 3, List.of());
  }

  /** O pedido de referência: a condição do ramo do valor alto. */
  public static SuggestionRequest branchRequest(String text) {
    return new SuggestionRequest(SuggestionIntent.EDIT_BRANCH, text,
        List.of(), base(), new SuggestionSelection(Purchase.DECISION,
            Purchase.HIGH, ""));
  }

  /** Grava a sugestão do pedido de referência, feita pela Ana agora. */
  public Suggestion pending() {
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(WORKSPACE, FakeGrants.ANA, KEY), WORKSPACE,
        FakeGrants.ANA, "hash-1");
    Suggestion suggestion = Suggestion.requested(origin,
        branchRequest("Acima de R$ 5.000"), Purchase.graph(), LIMITS,
        clock.instant());
    store.seed(suggestion);
    return suggestion;
  }
}
