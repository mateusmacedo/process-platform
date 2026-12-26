import { isStopDone } from './ad-hoc-activations';
import { openIncident } from './incidents';
import type { ActivationRecord, FieldRecord, RunRecord } from './records';
import { outputKeysOf } from './step-settings';
import { documentOf } from './task-opening';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';
const COMPLETED_EXIT = 'out';

interface StopTarget {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
  readonly stop: number;
}

/** Abre uma parada do roteiro; vem de fora para este arquivo não importar o motor do roteiro (ciclo de importação). */
export type StopEntering = (target: StopTarget) => void;

export interface ParentSettling {
  readonly world: ExecutionWorld;
  /** A execução que acabou de fechar; sem mãe, nada acontece. */
  readonly child: RunRecord;
  readonly enterStop: StopEntering;
}

/** Um campo de texto por saída do subprocesso, não obrigatório, como o `run` monta o formulário do `child-failed`. */
function outputFields(keys: readonly string[]): readonly FieldRecord[] {
  return keys.map((key) => ({
    id: key,
    label: key,
    type: 'text',
    required: false,
    options: [],
  }));
}

function waitingForChild(
  mother: RunRecord,
  child: RunRecord,
): ActivationRecord | undefined {
  return mother.activations.find(
    (candidate) =>
      candidate.activationId === child.parentActivationId &&
      candidate.waiting === 'child',
  );
}

interface CompletedFollow {
  readonly world: ExecutionWorld;
  readonly mother: RunRecord;
  readonly activation: ActivationRecord;
  readonly enterStop: StopEntering;
}

/** A filha concluída: a etapa da mãe segue pela saída (a única do subprocesso) e a mãe anda para a parada seguinte. */
function followCompleted({
  world,
  mother,
  activation,
  enterStop,
}: CompletedFollow): void {
  world.record({
    run: mother,
    type: 'run.step-decided.v1',
    body: {
      activationId: activation.activationId,
      step: activation.step,
      stepName: activation.stepName,
      exits: [COMPLETED_EXIT],
    },
    actor: SYSTEM_ACTOR,
  });
  const activations = mother.activations.filter(
    (candidate) => candidate.activationId !== activation.activationId,
  );
  const remaining = world.saveRun({ ...mother, activations });
  if (isStopDone(activations)) {
    enterStop({ world, run: remaining, stop: remaining.stop + 1 });
  }
}

/**
 * A filha fechou (`run.child-closed.v1`, gravado pelo sistema na mãe): concluída, a etapa da mãe segue; falha ou
 * cancelada, a etapa para num incidente `child-failed`, com um campo de texto por saída do subprocesso. A mãe encerrada
 * ou em cancelamento não reage (o cancelamento dela é quem fecha a filha), e a filha que a mãe já não espera também não.
 */
export function settleParent({
  world,
  child,
  enterStop,
}: ParentSettling): void {
  if (child.parentRunId === undefined) {
    return;
  }
  const mother = world.run(child.parentRunId);
  if (mother.lifecycle === 'closed' || mother.lifecycle === 'cancelling') {
    return;
  }
  const activation = waitingForChild(mother, child);
  if (activation === undefined) {
    return;
  }
  const cause = child.closing?.cause ?? 'failed';
  world.record({
    run: mother,
    type: 'run.child-closed.v1',
    body: {
      runId: mother.runId,
      activationId: activation.activationId,
      childRunId: child.runId,
      cause,
    },
    actor: SYSTEM_ACTOR,
  });
  if (cause === 'completed') {
    followCompleted({ world, mother, activation, enterStop });
    return;
  }
  const keys = outputKeysOf({
    document: documentOf({ world, run: mother }),
    step: activation.step,
  });
  openIncident({
    world,
    run: mother,
    activation,
    cause: 'child-failed',
    form: {
      resolution: 'complete',
      choices: [],
      fields: outputFields(keys),
      initialValues: {},
    },
  });
}
