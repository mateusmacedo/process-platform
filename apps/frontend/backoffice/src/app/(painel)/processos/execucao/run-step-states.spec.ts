import { fakeRun, fakeTimelineEntry } from '@/shared/api/run-api-fake';

import type { DocumentStep } from '../viewer/document-steps';
import { UNNAMED_STEP } from '../viewer/step-details';
import { runMarks } from './run-step-states';

const STEPS: readonly DocumentStep[] = [
  { stepRef: 'start', label: 'Início', kind: 'start' },
  { stepRef: 'route', label: 'Rota', kind: 'decision' },
  { stepRef: 'review', label: 'Analisar', kind: 'task' },
  { stepRef: 'blank', label: '  ', kind: 'task' },
];

const REVIEW_DECIDED = fakeTimelineEntry({
  eventId: 'e-2',
  type: 'run.step-decided.v1',
  occurredAt: '2026-12-10T10:00:00.000Z',
  body: { step: 'review', stepName: 'Analisar', exits: ['out'] },
});

describe('runMarks', () => {
  it('marca pelo estado de cada etapa do run, com os nomes do desenho para as etapas sem fato', () => {
    const run = fakeRun({
      activations: [],
      stepStates: {
        states: new Map([
          ['start', 'done'],
          ['route', 'done'],
          ['review', 'done'],
          ['blank', 'waiting'],
          ['sub/gone', 'active'],
        ]),
        takenExits: new Set(['start:out', 'route:big']),
      },
    });

    const marks = runMarks({ run, timeline: [REVIEW_DECIDED], steps: STEPS });

    expect(marks.states.get('route')).toBe('done');
    expect(marks.states.get('blank')).toBe('waiting');
    expect([...marks.takenExits]).toEqual(['start:out', 'route:big']);
    expect(marks.details.get('start')?.name).toBe('Início');
    expect(marks.details.get('blank')?.name).toBe(UNNAMED_STEP);
    expect(marks.details.get('sub/gone')?.name).toBe('sub/gone');
    expect(marks.details.get('review')?.events).toHaveLength(1);
  });

  it('leva ao diagrama o andamento dos Laços que o run devolve', () => {
    const progress = new Map([['route', { done: 1, total: 2 }]]);
    const run = fakeRun({
      activations: [],
      stepStates: {
        states: new Map([['route', 'done']]),
        takenExits: new Set(),
        progress,
      },
    });

    expect(runMarks({ run, timeline: [], steps: STEPS }).progress).toEqual(
      progress,
    );
  });

  it('marca em curso a etapa que espera o quadro, além do estado do run', () => {
    const run = fakeRun({
      activations: [
        {
          taskId: null,
          step: 'route',
          stepName: 'Rota',
          waiting: 'milestone',
          milestone: 'Em análise',
        },
      ],
      stepStates: {
        states: new Map([['route', 'done']]),
        takenExits: new Set(),
      },
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.states.get('route')).toBe('active');
  });

  it('junta os itens do "para cada" em curso nos detalhes da etapa, um por ativação', () => {
    const itemStep = {
      step: 'review',
      stepName: 'Analisar',
      waiting: 'person' as const,
      milestone: null,
    };
    const run = fakeRun({
      activations: [
        { ...itemStep, taskId: 'run-1.a-1', item: { index: 0, value: 'A' } },
        { ...itemStep, taskId: 'run-1.a-2', item: { index: 1, value: 'B' } },
      ],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.states.get('review')).toBe('active');
    expect(marks.details.get('review')?.openItems).toEqual([
      { index: 0, value: 'A' },
      { index: 1, value: 'B' },
    ]);
    expect(marks.details.get('route')?.openItems).toBeUndefined();
  });

  it('sem o estado de cada etapa, marca pelos fatos da linha do tempo e pelas etapas em curso', () => {
    const run = fakeRun();

    const marks = runMarks({ run, timeline: [REVIEW_DECIDED], steps: STEPS });

    expect(marks.states.get('review')).toBe('done');
    expect(marks.states.get('step-1')).toBe('active');
    expect(marks.states.has('start')).toBe(false);
    expect([...marks.takenExits]).toEqual(['review:out']);
    expect(marks.details.get('step-1')?.name).toBe('Revisar contrato');
  });
});
