import { fakeRun, fakeTimelineEntry } from '@/shared/api/run-api-fake';
import type { RunActivation } from '@/shared/api/run-contract';

import { eventRecords } from './run-event-records';
import { runMarks } from './run-step-states';

const STARTED = fakeTimelineEntry({
  eventId: 'e-1',
  type: 'run.repetition-started.v1',
  occurredAt: '2026-12-10T10:00:00.000Z',
  body: {
    step: 'quote',
    stepName: 'Cotar',
    mode: 'parallel',
    instancesToGenerate: 3,
  },
});

const ENDED = fakeTimelineEntry({
  eventId: 'e-2',
  type: 'run.repetition-ended.v1',
  occurredAt: '2026-12-10T11:00:00.000Z',
  body: {
    step: 'quote',
    stepName: 'Cotar',
    mode: 'parallel',
    created: 3,
    completed: 2,
    terminated: 1,
    ending: 'completion_condition',
  },
});

function openInstance(number: number): RunActivation {
  return {
    activationId: `a-${number}`,
    step: 'quote',
    stepName: 'Cotar',
    waiting: 'person',
    taskId: `run-1.a-${number}`,
    milestone: null,
    repetition: { mode: 'parallel', number, total: 3 },
  };
}

describe('eventRecords: etapa que se repete', () => {
  it('guarda na etapa quantas instâncias ela abre', () => {
    expect(eventRecords(STARTED)).toEqual([
      {
        stepRef: 'quote',
        name: 'Cotar',
        event: {
          at: '2026-12-10T10:00:00.000Z',
          kind: 'repetition',
          label: 'Cotar',
          stepRef: 'quote',
          detail: 'abre 3 instâncias ao mesmo tempo',
        },
      },
    ]);
  });

  it('usa o endereço da etapa quando o fato não traz o nome', () => {
    const [record] = eventRecords({ ...STARTED, body: { step: 'quote' } });

    expect(record.name).toBe('quote');
  });

  it('não registra o fato sem etapa', () => {
    expect(eventRecords({ ...ENDED, body: {} })).toEqual([]);
  });
});

describe('runMarks: etapa que se repete', () => {
  it('leva aos detalhes as instâncias abertas e quantas a condição dispensou', () => {
    const run = fakeRun({ activations: [openInstance(2), openInstance(3)] });

    const { details } = runMarks({
      run,
      timeline: [ENDED, STARTED],
      steps: [],
    });

    const step = details.get('quote');
    expect(step?.instances).toEqual([
      { mode: 'parallel', number: 2, total: 3 },
      { mode: 'parallel', number: 3, total: 3 },
    ]);
    expect(step?.events.map((event) => event.detail)).toEqual([
      'abre 3 instâncias ao mesmo tempo',
      'a condição de conclusão encerrou a etapa: 2 concluídas e 1 dispensada',
    ]);
  });
});
