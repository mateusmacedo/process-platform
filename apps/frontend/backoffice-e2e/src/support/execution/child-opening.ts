import type { ActivationRecord, RunRecord } from './records';
import { stepNameOf } from './step-forms';
import { calledOf, sentInputsOf } from './step-settings';
import { documentOf, type StepOpening } from './task-opening';

const SYSTEM_ACTOR = 'system';

/** O id da filha: o da mãe e o da ativação, como o `run` o monta (`RunId.childOf`). */
function childIdOf(run: RunRecord, activationId: string): string {
  return `${run.runId}.${activationId}`;
}

/**
 * A etapa do roteiro que é um subprocesso chamando uma versão publicada: a filha nasce como execução própria (id
 * `<mãe>.<ativação>`, cartão, quadro e vínculo da mãe, sem marcos, iniciada pelo sistema) e a mãe fica com a ativação
 * `child` (`run.child-started.v1`). A primeira parada da filha abre depois, quando a mãe já guarda a ativação. Com dados
 * de entrada na chamada, a filha diz o nome de cada um (`run.inputs-received.v1`).
 */
export function openChild({
  world,
  run,
  scripted,
}: StepOpening): ActivationRecord {
  const document = documentOf({ world, run });
  const called = calledOf({ document, step: scripted.step });
  if (called === null) {
    throw new Error(
      `A etapa ${scripted.step} não chama uma versão publicada (\`called\`), e não abre execução filha.`,
    );
  }
  const activationId = `activation-${world.nextNumber()}`;
  const childRunId = childIdOf(run, activationId);
  const stepName = stepNameOf({ document, step: scripted.step });
  const child = world.addRun({
    runId: childRunId,
    cardId: run.cardId,
    boardId: run.boardId,
    processId: called.processId,
    processVersion: called.version,
    processName: world.processes.find(called.processId)?.name ?? null,
    bindingKey: run.bindingKey,
    bindingVersion: run.bindingVersion,
    milestones: [],
    trigger: run.trigger,
    startedBy: SYSTEM_ACTOR,
    startedAt: new Date().toISOString(),
    lifecycle: 'active',
    activations: [],
    pending: null,
    closing: null,
    data: {},
    stop: 0,
    parentRunId: run.runId,
    parentActivationId: activationId,
  });
  world.record({
    run: child,
    type: 'run.started.v1',
    body: {
      cardId: child.cardId,
      boardId: child.boardId,
      processId: child.processId,
      processVersion: child.processVersion,
      bindingKey: child.bindingKey,
      bindingVersion: child.bindingVersion,
      trigger: child.trigger,
    },
    actor: SYSTEM_ACTOR,
  });
  const inputs = sentInputsOf({ document, step: scripted.step });
  if (inputs.length > 0) {
    world.record({
      run: child,
      type: 'run.inputs-received.v1',
      body: { inputs },
      actor: SYSTEM_ACTOR,
    });
  }
  world.record({
    run,
    type: 'run.child-started.v1',
    body: {
      runId: run.runId,
      activationId,
      step: scripted.step,
      stepName,
      childRunId,
      processId: child.processId,
      processVersion: child.processVersion,
    },
    actor: SYSTEM_ACTOR,
  });
  return {
    activationId,
    taskId: null,
    step: scripted.step,
    stepName,
    waiting: 'child',
    milestone: null,
    childRunId,
  };
}
