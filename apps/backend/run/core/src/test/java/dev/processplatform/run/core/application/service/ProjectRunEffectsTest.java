package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.TOKEN_2;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.approvalForm;
import static dev.processplatform.run.core.RunSamples.assertFails;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.context;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.InterpreterEffect.DecisionTaken;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MilestoneReached;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalListeners;
import dev.processplatform.run.core.domain.model.SignalListener;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.core.domain.model.StepStates;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class ProjectRunEffectsTest {

  private static final StepOpened APPROVAL = new StepOpened(TOKEN_1,
      "n-approve", "Aprovar compra", approvalForm(), Optional.empty(),
      Optional.empty());
  private static final SignalListeners LISTENING = new SignalListeners(
      List.of(SignalListener
          .of(new SignalSubscription("esperar", "token-1", "parada"))));

  private final InMemoryRuns runs = new InMemoryRuns();
  private final ProjectRunEffects projectRunEffects = new ProjectRunEffects(
      runs, CLOCK);

  @BeforeEach
  void storeTheRun() {
    runs.put(WORKSPACE, activeRun());
  }

  private static final StepStates APPROVAL_OPEN = steps(
      StepStates.State.ACTIVE);

  private ProjectRunEffects.Command effects(InterpreterEffect... effects) {
    return new ProjectRunEffects.Command(WORKSPACE, RUN, List.of(effects),
        Optional.empty(), context(Actor.system(), "evt-step"));
  }

  private static ProjectRunEffects.Command marked(StepStates steps,
      InterpreterEffect... effects) {
    return new ProjectRunEffects.Command(WORKSPACE, RUN, List.of(effects),
        Optional.of(steps), context(Actor.system(), "evt-step"));
  }

  private static StepStates steps(StepStates.State approval) {
    Map<String, StepStates.State> states = new LinkedHashMap<>();
    states.put("n-start", StepStates.State.DONE);
    states.put("n-approve", approval);
    return new StepStates(states, List.of("n-start:out"), Map.of());
  }

  @Test
  void projectsTheEffectsOfAStepInOrderInOneWrite() {
    DecisionTaken route = new DecisionTaken(Optional.empty(), "n-route",
        "Rota", List.of("x-big"));
    MilestoneReached approved = new MilestoneReached(TOKEN_2, "n-approve",
        "Aprovar compra", "approved");

    ProcessRun run = await(
        projectRunEffects.execute(effects(route, APPROVAL, approved)));

    assertEquals(2, run.activations().size());
    assertEquals(1, runs.writes());
    assertEquals(List.of("run.step-decided.v1", "task.dispatched.v1",
        "card.milestone-requested.v1"),
        runs.facts().stream().map(RunFact::type).toList());
    assertEquals(List.of(context(Actor.system(), "evt-step")),
        runs.contexts());
  }

  @Test
  void savesTheListeningOfTheRunEvenWithoutFacts() {
    ProcessRun run = await(projectRunEffects.execute(effects(LISTENING)));

    assertEquals(LISTENING.listeners(), run.listening().current());
    assertEquals(1, runs.writes());
    assertEquals(List.of(), runs.facts());
  }

  @Test
  void theSameListeningWritesNothing() {
    await(projectRunEffects.execute(effects(LISTENING)));

    ProcessRun run = await(projectRunEffects.execute(
        new ProjectRunEffects.Command(WORKSPACE, RUN, List.of(LISTENING),
            Optional.empty(), context(Actor.system(), "evt-next"))));

    assertEquals(LISTENING.listeners(), run.listening().current());
    assertEquals(1, runs.writes());
  }

  @Test
  void theInMemoryRunsRefuseAChangeWithNothingToSave() {
    Uni<ProcessRun> saving = runs.save(WORKSPACE, Change.none(activeRun()),
        context(Actor.system(), "evt-step"));

    assertThrows(IllegalStateException.class, () -> await(saving));
    assertEquals(0, runs.writes());
  }

  @Test
  void keepsTheStateOfEachStepInTheSameWriteAsTheEffects() {
    ProcessRun run = await(
        projectRunEffects.execute(marked(APPROVAL_OPEN, APPROVAL)));

    assertEquals(Optional.of(APPROVAL_OPEN), run.steps());
    assertEquals(Optional.of(APPROVAL_OPEN),
        runs.get(WORKSPACE, RUN).steps());
    assertEquals(1, runs.writes());
  }

  @Test
  void theStateOfEachStepAloneWritesNothing() {
    await(projectRunEffects.execute(marked(APPROVAL_OPEN, APPROVAL)));

    await(projectRunEffects.execute(marked(
        steps(StepStates.State.DONE), APPROVAL)));

    assertEquals(Optional.of(APPROVAL_OPEN),
        runs.get(WORKSPACE, RUN).steps());
    assertEquals(1, runs.writes());
  }

  @Test
  void withoutTheStateOfEachStepTheRunKeepsWhatItHad() {
    await(projectRunEffects.execute(marked(APPROVAL_OPEN, APPROVAL)));
    DecisionTaken route = new DecisionTaken(Optional.empty(), "n-route",
        "Rota", List.of("x-big"));

    ProcessRun run = await(projectRunEffects.execute(
        new ProjectRunEffects.Command(WORKSPACE, RUN, List.of(route),
            Optional.empty(), context(Actor.system(), "evt-route"))));

    assertEquals(Optional.of(APPROVAL_OPEN), run.steps());
    assertEquals(2, runs.writes());
  }

  @Test
  void effectsThatChangeNothingWriteNothing() {
    await(projectRunEffects.execute(effects(APPROVAL)));

    await(projectRunEffects.execute(effects(APPROVAL)));

    assertEquals(1, runs.writes());
  }

  @Test
  void projectsAgainWhenTheRunChangedSinceTheRead() {
    runs.interfere(() -> {
      runs.interfere(() -> {
      });
      runs.touch(WORKSPACE, RUN);
    });

    ProcessRun run = await(projectRunEffects.execute(effects(APPROVAL)));

    assertEquals(1, run.activations().size());
    assertEquals(2, runs.writes());
  }

  @Test
  void givesUpWithConflictWhenTheRunKeepsChanging() {
    runs.interfere(() -> runs.touch(WORKSPACE, RUN));

    assertFails(Code.CONFLICT, projectRunEffects.execute(effects(APPROVAL)));
    assertEquals(RunWrites.ATTEMPTS, runs.writes());
  }

  @Test
  void aRunOfAnotherWorkspaceIsNotFound() {
    ProjectRunEffects.Command elsewhere = new ProjectRunEffects.Command(
        new WorkspaceId("w-2"), RUN, List.of(APPROVAL), Optional.empty(),
        context(Actor.system(), "evt-step"));

    assertFails(Code.NOT_FOUND, projectRunEffects.execute(elsewhere));
    assertTrue(runs.facts().isEmpty());
  }

  @Test
  void aFailureOfTheStorageIsNotTriedAgain() {
    runs.interfere(() -> {
      throw new IllegalStateException("tabela fora do ar");
    });
    Uni<ProcessRun> projection = projectRunEffects.execute(effects(APPROVAL));

    assertThrows(IllegalStateException.class, () -> await(projection));
    assertEquals(1, runs.writes());
  }
}
