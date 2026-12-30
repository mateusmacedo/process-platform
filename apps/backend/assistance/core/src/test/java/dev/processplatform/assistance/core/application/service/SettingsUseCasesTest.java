package dev.processplatform.assistance.core.application.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.IdempotencyRefusal;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.inference.domain.model.InferenceProvider;
import io.smallrye.mutiny.Uni;

/** Ler e mudar a chave e o fornecedor do espaço. */
class SettingsUseCasesTest {

  private static final WorkspaceId WORKSPACE = Scenario.OTHER_WORKSPACE;

  private final Scenario scenario = new Scenario();
  private final ReadSettings read = new ReadSettings(scenario.grants,
      scenario.store);
  private final ChangeSettings change = new ChangeSettings(scenario.grants,
      scenario.store, scenario.clock);
  private int requests;

  @BeforeEach
  void manageTheWorkspace() {
    scenario.grants.allow(WORKSPACE, AssistancePermission.MANAGE_WORKSPACE);
  }

  @Test
  void startsTurnedOffWithoutAProvider() {
    AssistanceSettings settings = read();

    assertFalse(settings.enabled());
    assertNull(settings.provider());
    assertEquals(0, settings.revision());
  }

  @Test
  void letsAnyMemberReadWithoutTheSpend() {
    scenario.grants.allow(WORKSPACE);

    ReadSettings.Seen seen = awaitResult(read.execute(WORKSPACE));

    assertEquals(WORKSPACE, seen.settings().workspace());
    assertFalse(seen.showsSpend());
  }

  @Test
  void showsTheSpendToWhoManagesTheWorkspace() {
    assertTrue(awaitResult(read.execute(WORKSPACE)).showsSpend());
  }

  @Test
  void hidesTheWorkspaceFromWhoIsNotAMember() {
    Uni<ReadSettings.Seen> refused = read.execute(new WorkspaceId("w-9"));

    AssistanceError error = assertThrows(AssistanceError.class,
        () -> awaitResult(refused));
    assertEquals(AssistanceError.Code.NOT_FOUND, error.code());
  }

  @Test
  void turnsOnWithTheChosenProvider() {
    AssistanceSettings changed = change(true, InferenceProvider.OPENAI, 0);

    assertEquals(new AssistanceSettings(WORKSPACE, true,
        InferenceProvider.OPENAI, 1, Scenario.NOW, FakeGrants.ANA,
        Scenario.NOW), changed);
    assertEquals(changed, read());
  }

  @Test
  void keepsSinceWhenItIsOnWhenOnlyTheProviderChanges() {
    change(true, InferenceProvider.OPENAI, 0);
    scenario.clock.advance(Duration.ofMinutes(5));

    AssistanceSettings changed = change(true, InferenceProvider.ANTHROPIC, 1);

    assertEquals(InferenceProvider.ANTHROPIC, changed.provider());
    assertEquals(Scenario.NOW, changed.enabledSince());
    assertEquals(Scenario.NOW.plus(Duration.ofMinutes(5)),
        changed.changedAt());
  }

  @Test
  void turnsOffAndKeepsTheProvider() {
    change(true, InferenceProvider.OPENAI, 0);

    AssistanceSettings changed = change(false, InferenceProvider.OPENAI, 1);

    assertFalse(changed.enabled());
    assertEquals(InferenceProvider.OPENAI, changed.provider());
    assertNull(changed.enabledSince());
    assertFalse(changed.covers(Instant.MAX));
  }

  @Test
  void refusesToTurnOnWithoutAProvider() {
    assertRefused(AssistanceError.Code.PROVIDER_REQUIRED, true, null, 0);
  }

  @Test
  void refusesAChangeOverSomeoneElsesChange() {
    change(true, InferenceProvider.OPENAI, 0);

    assertRefused(AssistanceError.Code.PRECONDITION_FAILED, false,
        InferenceProvider.OPENAI, 0);
  }

  @Test
  void refusesWhoCannotManageTheWorkspace() {
    scenario.grants.allow(WORKSPACE, AssistancePermission.UPDATE_PROCESSES);

    assertRefused(AssistanceError.Code.FORBIDDEN, true,
        InferenceProvider.OPENAI, 0);
  }

  @Test
  void answersARepeatedChangeWithWhatTheFirstOneSaved() {
    AssistanceSettings first = awaitResult(
        execute(true, InferenceProvider.OPENAI, 0, "put-1"));
    scenario.clock.advance(Duration.ofMinutes(5));

    AssistanceSettings repeated = awaitResult(
        execute(true, InferenceProvider.OPENAI, 0, "put-1"));

    assertEquals(first, repeated);
    assertEquals(first, read());
  }

  @Test
  void refusesTheKeyOfAnotherChange() {
    awaitResult(execute(true, InferenceProvider.OPENAI, 0, "put-1"));

    Uni<AssistanceSettings> refused = execute(false, InferenceProvider.OPENAI,
        1,
        "put-1");

    IdempotencyRefusal refusal = assertThrows(IdempotencyRefusal.class,
        () -> awaitResult(refused));
    assertEquals(IdempotencyRefusal.Code.KEY_REUSED, refusal.code());
    assertEquals(1, read().revision());
  }

  @Test
  void savesOnlyOneOfTwoDisputingChanges() {
    Uni<AssistanceSettings> first = execute(true, InferenceProvider.OPENAI, 0);
    Uni<AssistanceSettings> second = new ChangeSettings(scenario.grants,
        new StaleReads(scenario.store), scenario.clock)
        .execute(command(true, InferenceProvider.ANTHROPIC, 0, "put-2"));
    awaitResult(first);

    AssistanceError error = assertThrows(AssistanceError.class,
        () -> awaitResult(second));

    assertEquals(AssistanceError.Code.PRECONDITION_FAILED, error.code());
    assertEquals(InferenceProvider.OPENAI,
        read().provider());
  }

  @Test
  void answersTheLoserOfADisputeOverTheSameKeyWithTheFirstResult() {
    Uni<AssistanceSettings> first = execute(true, InferenceProvider.OPENAI, 0,
        "put-1");
    Uni<AssistanceSettings> second = new ChangeSettings(scenario.grants,
        new LateReceipt(scenario.store, new AtomicBoolean()), scenario.clock)
        .execute(command(true, InferenceProvider.OPENAI, 0, "put-1"));
    AssistanceSettings saved = awaitResult(first);

    assertEquals(saved, awaitResult(second));
  }

  /** A leitura feita antes de a outra mudança ser gravada. */
  private record StaleReads(SettingsStore store) implements SettingsStore {

    @Override
    public Uni<AssistanceSettings> of(WorkspaceId workspace) {
      return Uni.createFrom().item(AssistanceSettings.untouched(workspace));
    }

    @Override
    public Uni<Receipt> receiptOf(WorkspaceId workspace, ReceiptScope scope) {
      return store.receiptOf(workspace, scope);
    }

    @Override
    public Uni<Void> save(AssistanceSettings changed, NewReceipt receipt) {
      return store.save(changed, receipt);
    }
  }

  /** O recibo da outra só aparece na segunda leitura. */
  private record LateReceipt(SettingsStore store, AtomicBoolean looked)
      implements
        SettingsStore {

    @Override
    public Uni<AssistanceSettings> of(WorkspaceId workspace) {
      return Uni.createFrom().item(AssistanceSettings.untouched(workspace));
    }

    @Override
    public Uni<Receipt> receiptOf(WorkspaceId workspace, ReceiptScope scope) {
      if (looked.compareAndSet(false, true)) {
        return Uni.createFrom().nullItem();
      }
      return store.receiptOf(workspace, scope);
    }

    @Override
    public Uni<Void> save(AssistanceSettings changed, NewReceipt receipt) {
      return store.save(changed, receipt);
    }
  }

  private AssistanceSettings read() {
    return awaitResult(read.execute(WORKSPACE)).settings();
  }

  private AssistanceSettings change(boolean enabled,
      InferenceProvider provider, long revision) {
    return awaitResult(execute(enabled, provider, revision));
  }

  private Uni<AssistanceSettings> execute(boolean enabled,
      InferenceProvider provider, long revision) {
    return execute(enabled, provider, revision, "change-" + (++requests));
  }

  private Uni<AssistanceSettings> execute(boolean enabled,
      InferenceProvider provider, long revision, String key) {
    return change.execute(command(enabled, provider, revision, key));
  }

  private static ChangeSettings.Command command(boolean enabled,
      InferenceProvider provider, long revision, String key) {
    ChangeSettings.Repeat repeat = new ChangeSettings.Repeat(
        new IdempotencyKey(key), enabled + "/" + provider + "/" + revision);
    return new ChangeSettings.Command(WORKSPACE, enabled, provider, revision,
        repeat);
  }

  private void assertRefused(AssistanceError.Code expected, boolean enabled,
      InferenceProvider provider, long revision) {
    Uni<AssistanceSettings> refused = execute(enabled, provider, revision);
    AssistanceError error = assertThrows(AssistanceError.class,
        () -> awaitResult(refused));
    assertEquals(expected, error.code());
  }
}
