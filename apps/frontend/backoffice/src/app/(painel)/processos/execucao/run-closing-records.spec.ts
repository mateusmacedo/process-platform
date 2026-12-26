import { fakeRun, fakeTimelineEntry } from '@/shared/api/run-api-fake';

import type { DocumentStep } from '../viewer/document-steps';
import { terminatedSteps, timedActivations } from './run-closing-records';
import { runTimelineText } from './run-decisions';
import { runMarks } from './run-step-states';

const STEPS: readonly DocumentStep[] = [
  { stepRef: 'wait', label: 'Esperar dois dias', kind: 'timer' },
  { stepRef: 'review', label: 'Conferir', kind: 'task' },
  { stepRef: 'refused', label: 'Recusado', kind: 'end' },
];

const TIMER_STARTED = fakeTimelineEntry({
  eventId: 'e-1',
  type: 'run.timer-started.v1',
  body: {
    activationId: 'token-1',
    step: 'wait',
    stepName: 'Esperar dois dias',
    dueAt: '2026-12-12T10:00:00.000Z',
  },
});

const TIMER_DUE = fakeTimelineEntry({
  eventId: 'e-2',
  type: 'run.step-decided.v1',
  body: {
    activationId: 'token-1',
    step: 'wait',
    stepName: 'Esperar dois dias',
    exits: ['out'],
  },
});

const DISPATCHED = fakeTimelineEntry({
  eventId: 'e-3',
  type: 'task.dispatched.v1',
  body: { activationId: 'token-2', step: 'review', stepName: 'Conferir' },
});

const WITHDRAWN = fakeTimelineEntry({
  eventId: 'e-4',
  type: 'task.withdrawn.v1',
  body: { activationId: 'token-2', reason: 'terminated' },
});

const TERMINATED = fakeTimelineEntry({
  eventId: 'e-5',
  type: 'run.scope-terminated.v1',
  body: {
    level: 'process',
    step: 'refused',
    stepName: 'Recusado',
    cancelledSteps: 1,
    cancelledItems: 0,
    cancelledActivities: 0,
    droppedArrivals: 0,
  },
});

/** A linha do tempo como o serviço a devolve: o mais novo primeiro. */
const TIMELINE = [TERMINATED, WITHDRAWN, DISPATCHED, TIMER_DUE, TIMER_STARTED];

describe('timedActivations', () => {
  it('junta as ativações que esperaram um tempo', () => {
    expect([...timedActivations(TIMELINE)]).toEqual(['token-1']);
  });

  it('ignora o fato sem a ativação', () => {
    const entry = fakeTimelineEntry({ type: 'run.timer-started.v1', body: {} });

    expect(timedActivations([entry]).size).toBe(0);
  });
});

describe('terminatedSteps', () => {
  it('acha a etapa encerrada pelo fato que a abriu', () => {
    expect(terminatedSteps(TIMELINE).get(WITHDRAWN)).toMatchObject({
      stepRef: 'review',
      name: 'Conferir',
      event: { kind: 'withdrawn', stepRef: 'review' },
    });
  });

  it('registra uma vez a ativação que saiu por dois fatos', () => {
    const second = fakeTimelineEntry({
      eventId: 'e-6',
      type: 'run.incident-withdrawn.v1',
      body: { activationId: 'token-2', reason: 'terminated' },
    });

    expect(terminatedSteps([WITHDRAWN, second, DISPATCHED]).size).toBe(1);
  });

  it('usa o endereço da etapa sem nome', () => {
    const opened = fakeTimelineEntry({
      type: 'task.dispatched.v1',
      body: { activationId: 'token-2', step: 'review' },
    });

    expect(terminatedSteps([WITHDRAWN, opened]).get(WITHDRAWN)?.name).toBe(
      'review',
    );
  });

  it('deixa de fora a retirada por outro motivo e a etapa que ele não viu abrir', () => {
    const interrupted = fakeTimelineEntry({
      type: 'task.withdrawn.v1',
      body: { activationId: 'token-2', reason: 'interrupted' },
    });

    expect(terminatedSteps([interrupted, DISPATCHED]).size).toBe(0);
    expect(terminatedSteps([WITHDRAWN]).size).toBe(0);
  });
});

describe('runTimelineText: tempo vencido', () => {
  it('diz que o tempo da etapa venceu, e não que alguém a resolveu', () => {
    const timers = timedActivations(TIMELINE);
    const boundaries = new Map<string, string>();

    expect(runTimelineText({ entry: TIMER_DUE, boundaries, timers })).toBe(
      'O tempo da etapa "Esperar dois dias" venceu',
    );
    expect(runTimelineText({ entry: TIMER_DUE, boundaries })).toBe(
      'Etapa "Esperar dois dias" resolvida',
    );
  });
});

describe('runMarks: tempo vencido e término', () => {
  it('leva ao diagrama o tempo que venceu, a etapa encerrada e o que o Fim encerrou', () => {
    const { details } = runMarks({
      run: fakeRun({ lifecycle: 'closed', activations: [] }),
      timeline: TIMELINE,
      steps: STEPS,
    });

    expect(details.get('wait')?.events).toMatchObject([
      { kind: 'step', detail: 'o tempo venceu' },
    ]);
    expect(details.get('review')?.events).toMatchObject([
      { kind: 'withdrawn' },
    ]);
    expect(details.get('refused')?.events).toMatchObject([
      { kind: 'terminated', detail: '1 etapa aberta foi encerrada.' },
    ]);
  });

  it('leva ao diagrama o temporizador que o término retirou antes de vencer', () => {
    const withdrawn = fakeTimelineEntry({
      eventId: 'e-6',
      type: 'run.timer-withdrawn.v1',
      body: { activationId: 'token-1', reason: 'terminated' },
    });

    const { details } = runMarks({
      run: fakeRun({ lifecycle: 'closed', activations: [] }),
      timeline: [TERMINATED, withdrawn, TIMER_STARTED],
      steps: STEPS,
    });

    expect(details.get('wait')?.events).toMatchObject([{ kind: 'withdrawn' }]);
  });
});

describe('runMarks: passagem sem parada', () => {
  it('marca como feito o "Lançar evento" sem gatilho e sem marco, que não abre etapa nem grava fato', () => {
    const run = fakeRun({
      activations: [],
      stepStates: {
        states: new Map([['notice', 'done']]),
        takenExits: new Set(['notice:out']),
      },
    });

    const { states, takenExits, details } = runMarks({
      run,
      timeline: [],
      steps: [{ stepRef: 'notice', label: 'Avisar', kind: 'throw-event' }],
    });

    expect(states.get('notice')).toBe('done');
    expect([...takenExits]).toEqual(['notice:out']);
    expect(details.get('notice')?.name).toBe('Avisar');
  });
});
