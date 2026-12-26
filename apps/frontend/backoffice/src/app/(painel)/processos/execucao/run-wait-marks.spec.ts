import {
  fakeRun,
  fakeTimelineEntry,
  fakeTimerActivation,
} from '@/shared/api/run-api-fake';
import { fakeCompensationActivation } from '@/shared/api/run-compensation-fake';

import { runMarks } from './run-step-states';

describe('runMarks: etapa que espera uma pessoa', () => {
  it('separa a etapa de tempo que ficou com uma pessoa da que espera o relógio', () => {
    const run = fakeRun({
      activations: [
        {
          ...fakeTimerActivation({ step: 'pause', dueAt: undefined }),
          waiting: 'person',
          taskId: 'run-1.a-1',
        },
        fakeTimerActivation({ step: 'window' }),
      ],
    });

    const { details } = runMarks({ run, timeline: [], steps: [] });

    expect(details.get('pause')?.waitsPerson).toBe(true);
    expect(details.get('pause')?.timerDueAts).toBeUndefined();
    expect(details.get('window')?.waitsPerson).toBeUndefined();
  });

  it('não conta como espera da etapa a tarefa que a desfaz', () => {
    const run = fakeRun({ activations: [fakeCompensationActivation()] });
    const decided = fakeTimelineEntry({
      type: 'run.step-decided.v1',
      body: { step: 'step-1', stepName: 'Revisar contrato', exits: ['out'] },
    });

    const { details } = runMarks({ run, timeline: [decided], steps: [] });

    expect(details.get('step-1')?.compensations).toHaveLength(1);
    expect(details.get('step-1')?.waitsPerson).toBeUndefined();
  });
});
