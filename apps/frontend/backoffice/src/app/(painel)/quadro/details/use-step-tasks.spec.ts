import { fakeRun } from '@/shared/api/run-api-fake';
import { fakeTask } from '@/shared/api/task-api-fake';

import { respondsToAStep, type StepTaskReading } from './use-step-tasks';

const RUN = fakeRun();
const TASK_ID = 'run-1.a-1';

function readingsOf(
  reading: StepTaskReading,
): ReadonlyMap<string, StepTaskReading> {
  return new Map([[TASK_ID, reading]]);
}

function readyWith(eligible: boolean): StepTaskReading {
  return { kind: 'ready', task: fakeTask({ taskId: TASK_ID, eligible }) };
}

describe('respondsToAStep', () => {
  it('segue o que o task diz de quem lê a tarefa da etapa', () => {
    const mine = readingsOf(readyWith(true));
    const others = readingsOf(readyWith(false));

    expect(respondsToAStep({ run: RUN, readings: mine })).toBe(true);
    expect(respondsToAStep({ run: RUN, readings: others })).toBe(false);
  });

  it('não responde pela etapa que o task não mostra', () => {
    const hidden = readingsOf({ kind: 'hidden' });

    expect(respondsToAStep({ run: RUN, readings: hidden })).toBe(false);
  });

  it('não sabe sem a execução nem enquanto a tarefa não foi lida', () => {
    const failed = readingsOf({ kind: 'failed', message: 'Sem conexão.' });

    expect(respondsToAStep({ run: null, readings: new Map() })).toBeUndefined();
    expect(respondsToAStep({ run: RUN, readings: new Map() })).toBeUndefined();
    expect(respondsToAStep({ run: RUN, readings: failed })).toBeUndefined();
  });
});
