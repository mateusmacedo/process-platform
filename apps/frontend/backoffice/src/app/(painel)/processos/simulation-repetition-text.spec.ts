import type { RepetitionTrailEffect } from '@/shared/api/process-simulation-repetition-contract';

import { EMPTY_DECLARATIONS } from './model/declarations';
import { simulationStepDetails } from './simulation-step-details';
import { openStep, resultOf } from './simulation-test-kit';
import { trailLines } from './simulation-trail-text';

const ON_STEP = { step: 'cotar', name: 'Cotar' };

function lineOf(effect: RepetitionTrailEffect): string | undefined {
  const lines = trailLines({
    trail: [effect],
    declarations: EMPTY_DECLARATIONS,
  });
  return lines[0]?.text;
}

describe('trailLines: etapa que se repete', () => {
  it('diz quantas instâncias a etapa abre e como', () => {
    expect(
      lineOf({
        type: 'repetition-started',
        ...ON_STEP,
        mode: 'sequential',
        instances: 3,
      }),
    ).toBe('Cotar: abre 3 instâncias, uma de cada vez.');
  });

  it('diz o que encerrou a etapa e quantas foram dispensadas', () => {
    expect(
      lineOf({
        type: 'repetition-ended',
        ...ON_STEP,
        created: 3,
        completed: 2,
        terminated: 1,
        ending: 'completion_condition',
      }),
    ).toBe(
      'Cotar: a condição de conclusão encerrou a etapa: 2 concluídas e 1 dispensada.',
    );
  });

  it('diz que a condição não se calculou, sem repetir o ponto final', () => {
    expect(
      lineOf({
        type: 'repetition-problem',
        ...ON_STEP,
        message: 'Os tipos não combinam.',
      }),
    ).toBe(
      'Cotar: a condição de conclusão não se calculou e valeu como falsa: Os tipos não combinam.',
    );
  });

  it('diz que a origem parou a etapa e o que isso vira na execução', () => {
    const stopped = { type: 'repetition-stopped', ...ON_STEP } as const;

    expect(
      lineOf({ ...stopped, message: 'A expressão precisa dar uma lista.' }),
    ).toBe(
      'Cotar: a quantidade de instâncias não se calculou: A expressão precisa dar uma lista; na execução, abre uma intervenção.',
    );
    expect(lineOf({ ...stopped, message: '' })).toBe(
      'Cotar: a quantidade de instâncias não se calculou; na execução, abre uma intervenção.',
    );
  });
});

describe('simulationStepDetails: etapa que se repete', () => {
  it('guarda o começo da repetição nos registros e as instâncias abertas', () => {
    const second = { mode: 'parallel', number: 2, total: 2 } as const;
    const details = simulationStepDetails({
      steps: [{ stepRef: 'cotar', label: 'Cotar', kind: 'human-task' }],
      result: resultOf({
        trail: [
          {
            type: 'repetition-started',
            ...ON_STEP,
            mode: 'parallel',
            instances: 2,
          },
        ],
        open: [openStep({ step: 'cotar', token: 't-2', repetition: second })],
      }),
    });

    const step = details.get('cotar');
    expect(step?.instances).toEqual([second]);
    expect(step?.events).toMatchObject([
      { kind: 'repetition', detail: 'abre 2 instâncias ao mesmo tempo' },
    ]);
  });
});
