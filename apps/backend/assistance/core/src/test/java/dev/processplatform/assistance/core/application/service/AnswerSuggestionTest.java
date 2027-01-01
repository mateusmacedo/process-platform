package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.application.service.ScriptedTurns.USAGE;
import static dev.processplatform.assistance.core.application.service.ScriptedTurns.completed;
import static dev.processplatform.assistance.core.application.service.ScriptedTurns.deliver;
import static dev.processplatform.assistance.core.application.service.ScriptedTurns.ended;
import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.MemberAccess;
import dev.processplatform.assistance.core.domain.model.Parts;
import dev.processplatform.assistance.core.domain.model.ProposedOperation;
import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionActivity;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionReport;
import dev.processplatform.assistance.core.domain.model.SuggestionRequest;
import dev.processplatform.assistance.core.domain.model.SuggestionSelection;
import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.inference.domain.model.CallRecord;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.process.graph.domain.model.NodeKind;

class AnswerSuggestionTest {

  private final AnswerBench bench = new AnswerBench();
  private final Scenario scenario = bench.scenario;
  private final ScriptedTurns model = bench.model;

  @Test
  void storesTheAcceptedProposalAndWhatItCost() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed()).then(completed());

    SuggestionReport report = bench.answer(pending.id());

    Suggestion stored = bench.stored(pending);
    assertEquals("ready", report.outcome());
    assertEquals(SuggestionStatus.READY, stored.status());
    assertEquals("5000",
        stored.proposal().operations().getFirst().value());
    assertFalse(stored.proposal().partial());
    assertNull(stored.material());
    assertEquals(InferenceProvider.ANTHROPIC, report.provider());
    assertEquals(1, report.attempts());
    assertEquals(2 * USAGE.costMicros(), report.usage().costMicros());
    assertEquals(2 * USAGE.costMicros(), bench.reservations.committed());
  }

  @Test
  void sendsTheSketchOfTheDesignAndTheClosedListOfTools() {
    Suggestion pending = scenario.pending();

    bench.answer(pending.id());

    assertFalse(model.requests().isEmpty());
    TurnRequest first = model.requests().getFirst();
    String input = first.input().toString();
    assertEquals("editBranch", first.input().get("intent"));
    assertEquals("Acima de R$ 5.000", first.input().get("text"));
    assertTrue(input.contains(Purchase.DECISION), input);
    assertTrue(input.contains("Valor alto?"), input);
    assertFalse(input.contains("Compra que pede a diretoria"), input);
    assertFalse(input.contains("etapas.pedido.valor"), input);
    assertEquals(List.of(FakeTools.READ, FakeTools.PART),
        first.tools().stream().map(tool -> tool.name()).toList());
    assertEquals(AnswerFixtures.CALL_TIMEOUT, first.timeout());
    assertEquals(8_000, first.maxOutputTokens());
  }

  @Test
  void sendsNothingButTheSketchFieldsInTheFirstRequest() {
    Suggestion pending = scenario.pending();

    bench.answer(pending.id());

    Map<String, Object> input = model.requests().getFirst().input();
    Map<?, ?> design = (Map<?, ?>) input.get("design");
    assertEquals(
        Set.of("intent", "text", "answers", "selection", "design"),
        input.keySet());
    assertEquals(Set.of("steps", "links"), design.keySet());
    assertOnlyKeys(design.get("steps"), Set.of("nodeId", "kind", "label"));
    assertOnlyKeys(design.get("links"),
        Set.of("edgeId", "nodeId", "port", "targetId"));
  }

  @Test
  void keepsWhatThePersonAndTheDesignWroteOutOfTheInstructions() {
    Suggestion pending = scenario.pending();

    bench.answer(pending.id());

    String instructions = model.requests().getFirst().instructions();
    assertFalse(instructions.contains("Acima de R$ 5.000"), instructions);
    assertFalse(instructions.contains("Valor alto?"), instructions);
  }

  @Test
  void reservesBeforeEachTurnAndSettlesTheRealCostAfter() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed()).then(completed());

    bench.answer(pending.id());

    assertEquals(
        List.of(settled(1, 1, USAGE.costMicros()),
            settled(1, 2, USAGE.costMicros())),
        bench.reservations.all());
  }

  @Test
  void keepsCountingTheReservationOfTheTurnThatNeverEnded() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.thenBreak().then(deliver("good"), completed()).then(completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("ready", report.outcome());
    assertEquals(
        new InMemoryReservations.Reservation(1, 1, ScriptedTurns.CEILING,
            false),
        bench.reservations.all().getFirst());
    assertEquals(ScriptedTurns.CEILING + 2 * USAGE.costMicros(),
        bench.reservations.committed());
  }

  @Test
  void continuesFromThePartsOfARunThatStoppedOnTheWay() {
    Suggestion held = scenario.pending()
        .attempted(Scenario.NOW.plusSeconds(55));
    scenario.store.seed(held);
    bench.progress.seed(held.id(),
        Parts.comparison("valor", "5000").numbered(1));
    awaitResult(bench.reservations.reserve(held, 1, ScriptedTurns.CEILING,
        Scenario.NOW));
    scenario.clock.advance(Duration.ofSeconds(55));
    bench.tools.holding("why", Parts.explanation("Vai à diretoria"));
    model.then(deliver("why"), completed()).then(completed());

    SuggestionReport report = bench.answer(held.id());

    assertEquals("ready", report.outcome());
    assertEquals(2, report.attempts());
    assertEquals(1, ((List<?>) model.requests().getFirst().input()
        .get("parts")).size());
    assertEquals(List.of(1, 2), seqs(held));
    assertEquals(
        new InMemoryReservations.Reservation(1, 1, ScriptedTurns.CEILING,
            false),
        bench.reservations.all().getFirst());
    assertEquals(
        new InMemoryReservations.Reservation(2, 1, USAGE.costMicros(), true),
        bench.reservations.all().get(1));
  }

  @Test
  void leavesAloneTheSuggestionThatAnotherRunIsAnswering() {
    Suggestion held = scenario.pending()
        .attempted(Scenario.NOW.plusSeconds(55));
    scenario.store.seed(held);
    bench.progress.seed(held.id(),
        Parts.comparison("valor", "5000").numbered(1));

    SuggestionReport report = bench.answer(held.id());

    assertEquals(SuggestionReport.IN_PROGRESS, report.outcome());
    assertTrue(model.requests().isEmpty());
    assertTrue(bench.reservations.all().isEmpty());
    assertEquals(List.of(1), seqs(held));
  }

  @Test
  void givesUpTheAttemptThatAnotherRunTookFirst() {
    Suggestion pending = scenario.pending();
    scenario.store.seed(pending.attempted(Scenario.NOW.plusSeconds(55)));
    AnswerSuggestion racing = bench
        .useCase(new StaleSuggestions(scenario.store, pending));

    SuggestionReport report = awaitResult(
        racing.execute(AnswerBench.command(pending.id())));

    assertEquals(SuggestionReport.IN_PROGRESS, report.outcome());
    assertTrue(model.requests().isEmpty());
    assertTrue(bench.reservations.all().isEmpty());
  }

  @Test
  void leavesTheOutcomeToTheOwnerWhenTheLeaseIsLost() {
    Suggestion pending = scenario.pending();
    bench.progress.loseTheLease();

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(SuggestionReport.IN_PROGRESS, report.outcome());
    assertEquals("lease_lost", report.loop().gateReason());
    assertTrue(bench.stored(pending).isPending());
    assertTrue(model.requests().isEmpty());
  }

  @Test
  void renewsTheLeaseForTheCallAndTheMarginAfterIt() {
    Suggestion pending = scenario.pending();

    bench.answer(pending.id());

    assertFalse(bench.progress.leases().isEmpty());
    assertEquals(Scenario.NOW.plus(AnswerFixtures.CALL_TIMEOUT)
        .plusSeconds(10), bench.progress.leases().getFirst());
  }

  @ParameterizedTest
  @CsvSource({"REFUSED, model_refused", "TRUNCATED, answer_too_long",
      "MISCONFIGURED, provider_error"})
  void doesNotRepeatWhatWouldEndTheSameWay(TurnStatus status,
      String outcome) {
    Suggestion pending = scenario.pending();
    model.then(ended(status, USAGE));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(outcome, report.outcome());
    assertEquals(1, model.requests().size());
    assertEquals(USAGE.costMicros(), bench.reservations.committed());
  }

  @ParameterizedTest
  @CsvSource({"OUT_OF_SHAPE, out_of_contract", "LIMITED, provider_limited",
      "UNAVAILABLE, provider_unavailable"})
  void repeatsWhatMayWorkNextTime(TurnStatus status, String outcome) {
    Suggestion pending = scenario.pending();
    model.then(ended(status, InferenceUsage.NONE))
        .then(ended(status, InferenceUsage.NONE));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(outcome, report.outcome());
    assertEquals(2, model.requests().size());
    assertEquals(2, report.attempts());
    assertEquals(List.of(SuggestionFailure.of(outcome).orElseThrow()),
        report.retriedAfter());
    assertEquals(0, bench.reservations.committed());
  }

  @Test
  void repeatsAfterTheFailureWithThePartsAlreadyReceived() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed())
        .then(ended(TurnStatus.UNAVAILABLE, InferenceUsage.NONE))
        .then(completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("ready", report.outcome());
    assertEquals(3, model.requests().size());
    assertEquals(1, ((List<?>) model.requests().get(2).input().get("parts"))
        .size());
    assertEquals(List.of(1), seqs(pending));
    assertEquals(2, bench.reservations.all().get(2).attempt());
  }

  @Test
  void countsAgainstTheNewAttemptTheReadingsAlreadyMade() {
    Suggestion pending = scenario.pending();
    Suggestion exhausted = new Suggestion(pending.id(), pending.workspace(),
        pending.person(), pending.requestHash(), pending.intent(),
        pending.base(), pending.selection(), pending.material(),
        pending.status(), pending.failure(), pending.unknownData(),
        pending.proposal(),
        pending.attempts(), pending.leasedUntil(), pending.requestedAt(),
        pending.deadline(), pending.expiresAt(),
        new SuggestionActivity(SuggestionStage.READING, null, 2,
            AnswerFixtures.LOOP.reads()));
    scenario.store.seed(exhausted);
    model.then(ScriptedTurns.call("c-1", FakeTools.READ, Purchase.DECISION),
        completed()).then(completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(List.of("call_limit_reached"),
        report.loop().calls().stream().map(CallRecord::outcome).toList());
  }

  @Test
  void countsAgainstTheNewAttemptThePartsAlreadyReceived() {
    bench.limitedTo(AnswerFixtures.limits(
        new LoopLimits(70, 8, 1, 3, Duration.ofSeconds(2)), 8_000, 60_000));
    Suggestion pending = scenario.pending();
    bench.progress.seed(pending.id(),
        Parts.comparison("valor", "5000").numbered(1));
    offerTheGoodComparison();
    model.then(deliver("good"), completed());

    assertEquals("answer_too_long", bench.answer(pending.id()).outcome());
  }

  @Test
  void sendsTheRefusalAndTheWholeHistoryToTheModelToCorrect() {
    Suggestion pending = scenario.pending();
    bench.progress.seed(pending.id(),
        Parts.comparison("total", "5000").numbered(1));
    bench.tools.holding("fix", Parts.revision(
        Parts.comparison("valor", "7000").operation(), 1, "dado errado"));
    model.then(ScriptedTurns.call("c-x", "sumir", "x"),
        ScriptedTurns.completedWith(() -> 7))
        .then(completed())
        .then(deliver("fix"), completed())
        .then(completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("ready", report.outcome());
    assertEquals(4, model.requests().size());
    TurnRequest adjusting = model.requests().get(2);
    assertEquals("unknown_data", adjusting.input().get("refusal"));
    assertTrue(adjusting.history().stream()
        .flatMap(turn -> turn.exchanges().stream())
        .anyMatch(exchange -> "sumir".equals(exchange.call().name())),
        adjusting.history().toString());
    assertEquals(7, model.requests().get(1).history().get(0).continuation()
        .outputTokens());
    assertTrue(adjusting.history().stream()
        .allMatch(turn -> turn.continuation() == null));
    assertEquals(List.of(1, 2, 3, 4), bench.reservations.all().stream()
        .map(InMemoryReservations.Reservation::call).toList());
    assertEquals(List.of("7000"), bench.stored(pending).proposal()
        .operations().stream().map(ProposedOperation::value).toList());
    assertEquals(4, report.loop().turns());
    assertEquals(1, report.loop().parts());
    assertEquals(1, report.loop().reads());
  }

  @Test
  void failsWhenTheSetIsRefusedAgain() {
    Suggestion pending = scenario.pending();
    bench.progress.seed(pending.id(),
        Parts.comparison("total", "5000").numbered(1));
    model.then(completed()).then(completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("unknown_data", report.outcome());
    assertEquals(2, model.requests().size());
    assertEquals(SuggestionFailure.UNKNOWN_DATA,
        bench.stored(pending).failure());
    assertNull(bench.stored(pending).proposal());
    assertEquals(List.of(1), seqs(pending));
  }

  @Test
  void correctsOnlyWithinTheLimitsThatAreLeft() {
    bench.limitedTo(AnswerFixtures.limits(
        new LoopLimits(70, 8, 1, 3,
            Duration.ofSeconds(2)),
        8_000, 60_000));
    Suggestion pending = scenario.pending();
    bench.tools.holding("only", Parts.understanding("Entendi"))
        .holding("good", Parts.comparison("valor", "5000"));
    model.then(deliver("only"), completed()).then(completed())
        .then(deliver("good"), completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("answer_too_long", report.outcome());
    assertEquals(3, model.requests().size());
    assertEquals(List.of(1), seqs(pending));
  }

  @ParameterizedTest
  @CsvSource({"70, 1", "1, 60"})
  void failsAsTooLongWhenTheTurnsOrThePartsRunOut(int turns, int parts) {
    bench.limitedTo(AnswerFixtures.limits(
        new LoopLimits(turns, 8, parts, 3, Duration.ofSeconds(2)),
        8_000, 60_000));
    Suggestion pending = scenario.pending();
    bench.tools.holding("good", Parts.comparison("valor", "5000"))
        .holding("again", Parts.comparison("valor", "6000"));
    model.then(deliver("good"), deliver("again"), completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("answer_too_long", report.outcome());
    assertEquals(1, model.requests().size());
    assertNull(bench.stored(pending).proposal());
  }

  @Test
  void failsOutOfContractWhenTheRefusedTurnsRunOut() {
    bench.limitedTo(AnswerFixtures.limits(
        new LoopLimits(70, 8, 60, 2, Duration.ofSeconds(2)),
        8_000, 60_000));
    Suggestion pending = scenario.pending();
    bench.tools.holding("bad", Parts.comparison("total", "5000"));
    model.then(deliver("bad"), completed()).then(deliver("bad"), completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("out_of_contract", report.outcome());
    assertEquals(2, model.requests().size());
    assertNull(bench.stored(pending).proposal());
  }

  @Test
  void failsBeforeSendingAContextThatIsTooLarge() {
    bench.limitedTo(
        AnswerFixtures.limits(AnswerFixtures.LOOP, 8_000, 10));
    Suggestion pending = scenario.pending();

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("context_too_large", report.outcome());
    assertEquals(SuggestionFailure.CONTEXT_TOO_LARGE,
        bench.stored(pending).failure());
    assertTrue(model.requests().isEmpty());
    assertTrue(bench.reservations.all().isEmpty());
  }

  @Test
  void failsWhenTheMonthlyLimitIsReachedBetweenTurns() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    scenario.store.spend(Scenario.WORKSPACE,
        InMemoryAssistance.LIMIT_MICROS - ScriptedTurns.CEILING,
        Scenario.NOW);
    model.then(deliver("good"), completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("spend_limit_reached", report.outcome());
    assertEquals(1, model.requests().size());
    assertEquals(List.of(1), seqs(pending));
    assertNull(bench.stored(pending).proposal());
    assertEquals(SuggestionStatus.FAILED, bench.stored(pending).status());
  }

  @Test
  void writesNoOutcomeAfterAnotherRunTookTheSuggestion() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed()).then(
        () -> scenario.store.seed(
            bench.stored(pending).attempted(Scenario.NOW.plusSeconds(90))),
        completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("already_concluded", report.outcome());
    assertEquals(SuggestionStatus.PENDING, bench.stored(pending).status());
  }

  @Test
  void discardsThePartsOfWhoeverLostThePermission() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed())
        .then(() -> bench.permissions.answer(FakePermissions.granted()),
            completed());

    bench.answer(pending.id());

    assertEquals(List.of(pending.id()), scenario.store.discarded());
  }

  @Test
  void discardsThePartsOfTheStoppedOneThatBecameCancelled() {
    Suggestion pending = scenario.pending();
    bench.tools.holding("why", Parts.explanation("Vai à diretoria"));
    model.then(deliver("why"), completed())
        .thenHang(bench.progress::requestStop);

    bench.answer(pending.id());

    assertEquals(List.of(pending.id()), scenario.store.discarded());
  }

  @Test
  void keepsThePartsOfTheReadySuggestion() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed()).then(completed());

    assertEquals("ready", bench.answer(pending.id()).outcome());
    assertEquals(List.of(), scenario.store.discarded());
  }

  @Test
  void asksForPermissionBeforeSendingAnything() {
    Suggestion pending = scenario.pending();
    bench.permissions.answer(FakePermissions.granted(
        AssistancePermission.UPDATE_PROCESSES));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("permission_revoked", report.outcome());
    assertTrue(bench.permissions.asked() > 0);
    assertTrue(model.requests().isEmpty());
    assertTrue(bench.reservations.all().isEmpty());
  }

  @Test
  void stopsThePartsWhenThePermissionIsRevokedDuringATurn() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    bench.tools.holding("why", Parts.explanation("Vai à diretoria"));
    model.then(deliver("good"), completed())
        .then(() -> bench.permissions.answer(FakePermissions.granted()),
            deliver("why"), completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("permission_revoked", report.outcome());
    assertEquals(2, model.requests().size());
    assertEquals(List.of(1), seqs(pending));
  }

  @Test
  void asksForPermissionAgainBeforeConcluding() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed())
        .then(() -> bench.permissions.answer(FakePermissions.granted()),
            completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("permission_revoked", report.outcome());
    assertNull(bench.stored(pending).proposal());
    assertEquals(SuggestionFailure.PERMISSION_REVOKED,
        bench.stored(pending).failure());
  }

  @Test
  void failsWhenTheWorkspaceIsGone() {
    Suggestion pending = scenario.pending();
    bench.permissions.answer(
        new MemberAccess.WorkspaceGone());

    assertEquals("workspace_deleted", bench.answer(pending.id()).outcome());
    assertTrue(model.requests().isEmpty());
  }

  @Test
  void asksAgainWhenTheAccessDidNotAnswerOnce() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    bench.permissions.once(
        new MemberAccess.Unavailable());
    model.then(deliver("good"), completed()).then(completed());

    assertEquals("ready", bench.answer(pending.id()).outcome());
  }

  @Test
  void sendsNothingWhileTheAccessDoesNotAnswer() {
    Suggestion pending = scenario.pending();
    bench.permissions.answer(
        new MemberAccess.Unavailable());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("access_unavailable", report.outcome());
    assertTrue(bench.permissions.asked() > 0);
    assertTrue(model.requests().isEmpty());
    assertTrue(bench.reservations.all().isEmpty());
  }

  @Test
  void keepsWhatArrivedAsPartialWhenThePersonStops() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed())
        .thenHang(bench.progress::requestStop);

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("ready", report.outcome());
    assertTrue(report.loop().partial());
    assertTrue(bench.stored(pending).proposal().partial());
    assertEquals(1, model.cancellations());
    assertEquals(
        new InMemoryReservations.Reservation(1, 2, ScriptedTurns.CEILING,
            false),
        bench.reservations.all().get(1));
  }

  @Test
  void cancelsWhenThePersonStopsBeforeAnyOperation() {
    Suggestion pending = scenario.pending();
    bench.tools.holding("why", Parts.explanation("Vai à diretoria"));
    model.then(deliver("why"), completed())
        .thenHang(bench.progress::requestStop);

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("cancelled", report.outcome());
    assertEquals(SuggestionStatus.CANCELLED, bench.stored(pending).status());
  }

  @Test
  void cancelsWithoutAskingWhenTheStopCameBeforeTheFirstTurn() {
    Suggestion pending = scenario.pending();
    bench.progress.requestStop();

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("cancelled", report.outcome());
    assertEquals(SuggestionStatus.CANCELLED, bench.stored(pending).status());
    assertTrue(model.requests().isEmpty());
    assertTrue(bench.reservations.all().isEmpty());
  }

  @Test
  void cancelsWhenThePersonStopsBeforeTheFirstPart() {
    Suggestion pending = scenario.pending();
    model.thenHang(bench.progress::requestStop);

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("cancelled", report.outcome());
    assertNull(bench.stored(pending).failure());
    assertEquals(1, model.cancellations());
  }

  @Test
  void keepsNoPartialProposalWhenThePermissionIsGoneAtTheStop() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed()).thenHang(() -> {
      bench.permissions.answer(FakePermissions.granted());
      bench.progress.requestStop();
    });

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("permission_revoked", report.outcome());
    assertNull(bench.stored(pending).proposal());
  }

  @Test
  void doesNotRepeatWhenTheProviderAsksForMoreTimeThanIsLeft() {
    Suggestion pending = scenario.pending();
    model.then(limitedFor(Duration.ofMinutes(10)));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("provider_limited", report.outcome());
    assertEquals(1, model.requests().size());
    assertEquals(1, report.attempts());
    assertTrue(report.retriedAfter().isEmpty());
  }

  @ParameterizedTest
  @CsvSource({"1, 300", "300, 1"})
  void waitsTheLongerPauseBeforeRepeating(long ownMillis,
      long providerMillis) {
    bench.limitedTo(new AnswerLimits(2, AnswerFixtures.CALL_TIMEOUT,
        Duration.ofMillis(ownMillis), 8_000, AnswerFixtures.LOOP, 8_000,
        60_000, Duration.ofMillis(5)));
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(limitedFor(Duration.ofMillis(providerMillis)))
        .then(deliver("good"), completed()).then(completed());
    long startedAt = System.nanoTime();

    SuggestionReport report = bench.answer(pending.id());

    Duration waited = Duration.ofNanos(System.nanoTime() - startedAt);
    assertEquals("ready", report.outcome());
    assertTrue(waited.toMillis() >= 300, waited.toString());
  }

  @Test
  void repeatsWhenTheAccessDoesNotAnswerTheFinalCheck() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed())
        .then(() -> bench.permissions.once(new MemberAccess.Unavailable()),
            completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("ready", report.outcome());
    assertEquals(2, report.attempts());
    assertEquals(List.of(SuggestionFailure.ACCESS_UNAVAILABLE),
        report.retriedAfter());
    assertEquals(List.of(1), seqs(pending));
  }

  @Test
  void concludesNothingAsReadyWhileTheFinalCheckGetsNoAnswer() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed())
        .then(() -> bench.permissions.answer(new MemberAccess.Unavailable()),
            completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("access_unavailable", report.outcome());
    assertNull(bench.stored(pending).proposal());
  }

  @Test
  void doesNotAdjustWithoutATurnLeft() {
    bench.limitedTo(AnswerFixtures.limits(
        new LoopLimits(1, 8, 60, 3, Duration.ofSeconds(2)), 8_000, 60_000));
    Suggestion pending = scenario.pending();
    bench.progress.seed(pending.id(),
        Parts.comparison("total", "5000").numbered(1));
    model.then(completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("answer_too_long", report.outcome());
    assertEquals(1, model.requests().size());
  }

  @Test
  void leavesToTheAdjustmentOnlyTheReadingsThatAreLeft() {
    bench.limitedTo(AnswerFixtures.limits(
        new LoopLimits(70, 1, 60, 3, Duration.ofSeconds(2)), 8_000, 60_000));
    Suggestion pending = scenario.pending();
    bench.progress.seed(pending.id(),
        Parts.comparison("total", "5000").numbered(1));
    model
        .then(ScriptedTurns.call("c-1", FakeTools.READ, Purchase.DECISION),
            completed())
        .then(completed())
        .then(ScriptedTurns.call("c-2", FakeTools.READ, Purchase.DECISION),
            completed())
        .then(completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("unknown_data", report.outcome());
    assertEquals(List.of("answered", "call_limit_reached"),
        report.loop().calls().stream().map(CallRecord::outcome).toList());
  }

  @Test
  void failsWithoutGeneratingAgainWhenTheStoppedSetIsRefused() {
    Suggestion pending = scenario.pending();
    bench.tools.holding("only", Parts.understanding("Entendi"));
    model.then(deliver("only"), completed())
        .thenHang(bench.progress::requestStop);

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("out_of_contract", report.outcome());
    assertEquals(SuggestionStatus.FAILED, bench.stored(pending).status());
    assertEquals(2, model.requests().size());
  }

  @Test
  void writesNothingAfterTheCancellationThatCameDuringTheCall() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(
        () -> scenario.store.seed(bench.stored(pending).cancelled()),
        deliver("good"), completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(SuggestionReport.ALREADY_CONCLUDED, report.outcome());
    assertEquals("ended_elsewhere", report.loop().gateReason());
    assertEquals(SuggestionStatus.CANCELLED, bench.stored(pending).status());
    assertTrue(seqs(pending).isEmpty());
  }

  @Test
  void countsWhatTheLoopDidAndCarriesNobodysText() {
    Suggestion pending = scenario.pending();
    bench.tools.holding("good", Parts.comparison("valor", "5000"))
        .holding("why", Parts.explanation("TEXTO-DO-MODELO"));
    model.then(ScriptedTurns.call("c-1", FakeTools.READ, Purchase.DECISION),
        deliver("good"), deliver("why"), completed()).then(completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(2, report.loop().turns());
    assertEquals(1, report.loop().reads());
    assertEquals(2, report.loop().parts());
    assertEquals(3, report.loop().calls().size());
    assertFalse(report.loop().partial());
    assertFalse(report.toString().contains("TEXTO-DO-MODELO"),
        report.toString());
    assertFalse(report.toString().contains("Acima de"), report.toString());
  }

  @Test
  void asksTheProviderThatIsChosenNow() {
    Suggestion pending = scenario.pending();
    AssistanceSettings settings = Scenario.enabled(Scenario.WORKSPACE);
    scenario.store.seed(settings.change(true, InferenceProvider.OPENAI,
        settings.revision(), FakeGrants.ANA, Scenario.NOW));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(InferenceProvider.OPENAI, report.provider());
    assertFalse(model.requests().isEmpty());
    assertEquals(InferenceProvider.OPENAI,
        model.requests().getFirst().provider());
  }

  @Test
  void doesNotAskWhenTheSwitchWasTurnedOff() {
    Suggestion pending = scenario.pending();
    scenario.store.seed(Scenario.disabled(
        Scenario.enabled(Scenario.WORKSPACE), Scenario.NOW));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("assistance_disabled", report.outcome());
    assertEquals(0, report.attempts());
    assertTrue(model.requests().isEmpty());
  }

  @Test
  void doesNotAskWhenTheMonthlyLimitWasReached() {
    Suggestion pending = scenario.pending();
    scenario.store.spend(Scenario.WORKSPACE, InMemoryAssistance.LIMIT_MICROS,
        Scenario.NOW);

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("spend_limit_reached", report.outcome());
    assertEquals(0, report.attempts());
    assertTrue(model.requests().isEmpty());
  }

  @Test
  void endsASuggestionPastItsDeadlineWithoutAsking() {
    Suggestion pending = scenario.pending();
    scenario.clock.advance(Duration.ofMinutes(2));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("timed_out", report.outcome());
    assertNull(report.provider());
    assertEquals(Duration.ofMinutes(2), report.elapsed());
    assertTrue(model.requests().isEmpty());
  }

  @Test
  void givesUpTheTurnThatPassedTheDeadline() {
    Suggestion pending = scenario.pending();
    model.thenHang(() -> scenario.clock.advance(Duration.ofMinutes(2)));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("timed_out", report.outcome());
    assertEquals(1, model.cancellations());
  }

  @Test
  void givesTheCallOnlyTheTimeThatIsLeft() {
    Suggestion pending = scenario.pending();
    scenario.clock.advance(Duration.ofSeconds(90));

    bench.answer(pending.id());

    assertFalse(model.requests().isEmpty());
    assertEquals(Duration.ofSeconds(30),
        model.requests().getFirst().timeout());
  }

  @Test
  void takesOverFromARunThatStoppedOnTheWay() {
    Suggestion held = scenario.pending()
        .attempted(Scenario.NOW.plusSeconds(55));
    scenario.store.seed(held);
    scenario.clock.advance(Duration.ofSeconds(55));
    offerTheGoodComparison();
    model.then(deliver("good"), completed()).then(completed());

    SuggestionReport report = bench.answer(held.id());

    assertEquals("ready", report.outcome());
    assertEquals(2, report.attempts());
  }

  @Test
  void endsTheSuggestionWhoseLastAttemptWasLost() {
    Suggestion lost = scenario.pending()
        .attempted(Scenario.NOW.plusSeconds(1))
        .attempted(Scenario.NOW.plusSeconds(1));
    scenario.store.seed(lost);
    scenario.clock.advance(Duration.ofSeconds(1));

    assertEquals("timed_out", bench.answer(lost.id()).outcome());
    assertTrue(model.requests().isEmpty());
  }

  @Test
  void changesNothingInASuggestionThatAlreadyEnded() {
    Suggestion cancelled = scenario.pending().cancelled();
    scenario.store.seed(cancelled);

    assertEquals(SuggestionReport.ALREADY_CONCLUDED,
        bench.answer(cancelled.id()).outcome());
    assertEquals(cancelled, bench.stored(cancelled));
    assertTrue(model.requests().isEmpty());
  }

  @Test
  void reportsTheBypassedApprovalsAndTheChangedSteps() {
    Suggestion pending = describing();
    List<SuggestionPart> received = List
        .of(Parts.operation(Parts.insertStep("n1", NodeKind.DECISION,
            "Urgente?", Purchase.REQUEST + "-out", "b1")),
            Parts.operation(Parts.addBranch("b1", "n1", "Não")),
            Parts.operation(Parts.addBranch("b2", "n1", "Sim")),
            Parts.operation(Parts.connect("n1", "b2", Purchase.MERGE)),
            Parts.operation(Parts.addNumberField("f1", Purchase.REQUEST,
                "Prazo", "prazo")));
    for (int index = 0; index < received.size(); index++) {
      bench.progress.seed(pending.id(), received.get(index)
          .numbered(index + 1));
    }

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("ready", report.outcome());
    assertEquals(1, report.bypassedApprovals());
    assertEquals(1, report.changedSteps());
    assertEquals(List.of(Purchase.APPROVAL),
        bench.stored(pending).proposal().bypassedApprovals());
  }

  @Test
  void reportsNothingForASuggestionThatIsGone() {
    assertNull(bench.answer(new SuggestionId("outra")));
  }

  private Suggestion describing() {
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(Scenario.WORKSPACE, FakeGrants.ANA, Scenario.KEY),
        Scenario.WORKSPACE, FakeGrants.ANA, "hash-2");
    Suggestion suggestion = Suggestion.requested(origin,
        new SuggestionRequest(SuggestionIntent.DESCRIBE_PROCESS,
            "Urgente não passa pela diretoria", List.of(), Scenario.base(),
            SuggestionSelection.nothing()),
        Purchase.approvedAlways(), Scenario.LIMITS, scenario.clock.instant());
    scenario.store.seed(suggestion);
    return suggestion;
  }

  private static InferenceEvent limitedFor(Duration retryAfter) {
    return new InferenceEvent.TurnEnded(TurnStatus.LIMITED,
        InferenceUsage.NONE, retryAfter);
  }

  private static void assertOnlyKeys(Object items, Set<String> allowed) {
    for (Object item : (List<?>) items) {
      Set<?> keys = ((Map<?, ?>) item).keySet();
      assertTrue(allowed.containsAll(keys), keys.toString());
    }
  }

  @Test
  void announcesTheCheckOfTheSetBeforeConcluding() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed()).then(completed());

    bench.answer(pending.id());

    assertEquals(List.of("checking"), bench.progress.stages());
  }

  @Test
  void announcesTheCheckOfWhatIsKeptWhenThePersonStops() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed())
        .thenHang(bench.progress::requestStop);

    bench.answer(pending.id());

    assertEquals(List.of("checking"), bench.progress.stages());
  }

  @Test
  void reportsReadingWhenTheAttemptStopsBeforeAnyTool() {
    Suggestion pending = scenario.pending();
    model.then(ended(TurnStatus.REFUSED, InferenceUsage.NONE));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("model_refused", report.outcome());
    assertEquals(SuggestionStage.READING, report.stage());
    assertNull(report.tool());
  }

  @Test
  void reportsTheReadingThatWasBeingConsultedWhenTheSuggestionFails() {
    Suggestion pending = scenario.pending();
    model
        .then(ScriptedTurns.call("c-1", FakeTools.READ, Purchase.DECISION),
            completed())
        .then(ended(TurnStatus.REFUSED, InferenceUsage.NONE));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(SuggestionStage.CONSULTING, report.stage());
    assertEquals(FakeTools.READ, report.tool());
  }

  @Test
  void reportsAssemblingWithoutAToolAfterAPartIsStored() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model
        .then(ScriptedTurns.call("c-1", FakeTools.READ, Purchase.DECISION),
            completed())
        .then(deliver("good"), completed())
        .then(ended(TurnStatus.REFUSED, InferenceUsage.NONE));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(SuggestionStage.ASSEMBLING, report.stage());
    assertNull(report.tool());
  }

  @Test
  void keepsTheStageWhenThePartIsRefused() {
    Suggestion pending = scenario.pending();
    bench.tools.holding("bad", Parts.comparison("total", "5000"));
    model
        .then(ScriptedTurns.call("c-1", FakeTools.READ, Purchase.DECISION),
            completed())
        .then(deliver("bad"), completed())
        .then(ended(TurnStatus.REFUSED, InferenceUsage.NONE));

    SuggestionReport report = bench.answer(pending.id());

    assertTrue(seqs(pending).isEmpty());
    assertEquals(SuggestionStage.CONSULTING, report.stage());
    assertEquals(FakeTools.READ, report.tool());
  }

  @Test
  void reportsCheckingWhenTheProposalIsReady() {
    Suggestion pending = scenario.pending();
    offerTheGoodComparison();
    model.then(deliver("good"), completed()).then(completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("ready", report.outcome());
    assertEquals(SuggestionStage.CHECKING, report.stage());
    assertNull(report.tool());
  }

  @Test
  void reportsReadingWhenThePersonStopsBeforeTheFirstPart() {
    Suggestion pending = scenario.pending();
    model.thenHang(bench.progress::requestStop);

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("cancelled", report.outcome());
    assertEquals(SuggestionStage.READING, report.stage());
  }

  @Test
  void reportsTheStageInWhichTheLeaseWasLost() {
    Suggestion pending = scenario.pending();
    bench.progress.loseTheLease();

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(SuggestionReport.IN_PROGRESS, report.outcome());
    assertEquals(SuggestionStage.READING, report.stage());
  }

  @Test
  void reportsTheRecordedStageOfASuggestionThatAlreadyEnded() {
    Suggestion pending = scenario.pending();
    scenario.store.seed(
        pending.attempted(Scenario.NOW.plusSeconds(55)).cancelled());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(SuggestionReport.ALREADY_CONCLUDED, report.outcome());
    assertEquals(SuggestionStage.READING, report.stage());
  }

  @Test
  void reportsQueuedForTheSuggestionThatWasNeverTaken() {
    Suggestion pending = scenario.pending();
    scenario.clock.advance(Duration.ofDays(1));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals("timed_out", report.outcome());
    assertEquals(SuggestionStage.QUEUED, report.stage());
  }

  @Test
  void keepsTheStageOfTheAttemptThatWasRepeated() {
    Suggestion pending = scenario.pending();
    model
        .then(ScriptedTurns.call("c-1", FakeTools.READ, Purchase.DECISION),
            completed())
        .then(ended(TurnStatus.UNAVAILABLE, InferenceUsage.NONE))
        .then(ended(TurnStatus.REFUSED, InferenceUsage.NONE));

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(2, report.attempts());
    assertEquals(SuggestionStage.CONSULTING, report.stage());
    assertEquals(FakeTools.READ, report.tool());
  }

  private void offerTheGoodComparison() {
    bench.tools.holding("good", Parts.comparison("valor", "5000"));
  }

  private List<Integer> seqs(Suggestion suggestion) {
    assertNotNull(suggestion);
    return bench.progress.stored(suggestion.id()).stream()
        .map(part -> part.seq()).toList();
  }

  private static InMemoryReservations.Reservation settled(int attempt,
      int call, long micros) {
    return new InMemoryReservations.Reservation(attempt, call, micros, true);
  }
}
