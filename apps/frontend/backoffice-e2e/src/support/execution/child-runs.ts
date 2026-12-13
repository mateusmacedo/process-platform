import type { RunRecord } from './records';
import { closeRun } from './run-flow';
import { pauseRun, resumeRun } from './run-pausing';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';
const FAILURE_REASON = 'A execução filha falhou.';

export interface MotherRun {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
}

function openChildrenOf({ world, run }: MotherRun): readonly RunRecord[] {
  return world
    .childrenOf(run.runId)
    .filter((child) => child.lifecycle !== 'closed');
}

/** A pausa da mãe chega às filhas em andamento, das mais fundas para as de cima: a mãe só se diz pausada com elas. */
export function pauseChildren({ world, run }: MotherRun): void {
  for (const child of openChildrenOf({ world, run })) {
    if (child.lifecycle === 'active') {
      pauseChildren({ world, run: child });
      pauseRun({ world, run: world.run(child.runId), actor: SYSTEM_ACTOR });
    }
  }
}

/** A retomada da mãe chega às filhas pausadas. */
export function resumeChildren({ world, run }: MotherRun): void {
  for (const child of openChildrenOf({ world, run })) {
    if (child.lifecycle === 'paused') {
      resumeRun({ world, run: world.run(child.runId), actor: SYSTEM_ACTOR });
      resumeChildren({ world, run: world.run(child.runId) });
    }
  }
}

/** A filha concluiu (`run.closed.v1` dela): a mãe segue com a saída da etapa. */
export function completeChild({ world, run }: MotherRun): void {
  closeRun({ world, run, cause: 'completed', outcome: 'completed' });
}

/** A filha falhou: a mãe abre o incidente `child-failed` na etapa que a esperava. */
export function failChild({ world, run }: MotherRun): void {
  closeRun({ world, run, cause: 'failed', reason: FAILURE_REASON });
}
