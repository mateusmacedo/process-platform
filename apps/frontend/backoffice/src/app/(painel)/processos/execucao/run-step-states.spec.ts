import { fakeAdHocActivation } from '@/shared/api/run-ad-hoc-fake';
import {
  fakeIncidentActivation,
  fakeMessageActivation,
  fakeMessageSubscription,
  fakeRun,
  fakeSignalActivation,
  fakeTimelineEntry,
  fakeTimerActivation,
} from '@/shared/api/run-api-fake';
import type { RunBoundary } from '@/shared/api/run-boundaries-contract';
import { fakeChildActivation, fakeChildRun } from '@/shared/api/run-child-fake';
import { fakeCompensationActivation } from '@/shared/api/run-compensation-fake';
import { fakeIncident } from '@/shared/api/run-incident-fake';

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

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.progress).toEqual(progress);
    expect(marks.details.get('route')?.progress).toEqual({ done: 1, total: 2 });
  });

  it('marca em curso a etapa que espera o quadro, além do estado do run', () => {
    const run = fakeRun({
      activations: [
        {
          activationId: 'milestone-1',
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
      activationId: 'token-1',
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

  it('leva aos detalhes da etapa o vencimento do temporizador em curso, do mais próximo ao mais distante, sem repeti-lo', () => {
    const run = fakeRun({
      activations: [
        fakeTimerActivation({
          step: 'review',
          dueAt: '2026-12-20T09:00:00.000Z',
        }),
        fakeTimerActivation({
          step: 'review',
          dueAt: '2026-12-12T09:00:00.000Z',
        }),
        fakeTimerActivation({
          step: 'review',
          dueAt: '2026-12-12T09:00:00.000Z',
        }),
      ],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.states.get('review')).toBe('active');
    expect(marks.details.get('review')?.timerDueAts).toEqual([
      '2026-12-12T09:00:00.000Z',
      '2026-12-20T09:00:00.000Z',
    ]);
  });

  it('não leva vencimento aos detalhes da etapa que não espera um temporizador ou não informa o vencimento', () => {
    const run = fakeRun({
      activations: [
        fakeTimerActivation({ step: 'route', dueAt: undefined }),
        {
          ...fakeTimerActivation({ step: 'review' }),
          waiting: 'signal',
        },
      ],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.details.get('route')?.timerDueAts).toBeUndefined();
    expect(marks.details.get('review')?.timerDueAts).toBeUndefined();
  });

  it('leva aos detalhes da etapa a espera por sinal com o evento e o prazo', () => {
    const run = fakeRun({
      activations: [
        fakeSignalActivation({
          step: 'review',
          dueAt: '2026-12-12T09:00:00.000Z',
        }),
      ],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.states.get('review')).toBe('active');
    expect(marks.details.get('review')?.signalWaits).toEqual([
      {
        activationId: 'token-3',
        eventName: 'pagamento-confirmado',
        dueAt: '2026-12-12T09:00:00.000Z',
      },
    ]);
  });

  it('não leva espera por sinal aos detalhes da etapa que espera outra coisa ou que o serviço não identificou', () => {
    const run = fakeRun({
      activations: [
        fakeSignalActivation({ step: 'route', activationId: '' }),
        fakeTimerActivation({ step: 'review' }),
      ],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.details.get('route')?.signalWaits).toBeUndefined();
    expect(marks.details.get('review')?.signalWaits).toBeUndefined();
  });

  it('leva à etapa os sinais que ela escuta, e ao subprocesso embutido os das bordas dele', () => {
    const own = {
      activationId: 'token-3',
      step: 'review',
      stepName: 'Analisar',
      signalName: 'parada.geral',
      exception: null,
    };
    const boundary = {
      ...own,
      signalName: null,
      exception: { id: 'x-any', name: 'Aviso', interrupting: false },
    };
    const embedded = {
      ...boundary,
      activationId: 'token-1',
      step: 'n-sub',
      stepName: 'Separar pedido',
    };
    const run = fakeRun({
      activations: [fakeSignalActivation({ step: 'review' })],
      signalSubscriptions: [embedded, own, boundary],
    });

    const { details, states } = runMarks({ run, timeline: [], steps: STEPS });

    expect(details.get('review')?.signalSubscriptions).toEqual([own, boundary]);
    expect(details.get('n-sub')).toMatchObject({
      name: 'Separar pedido',
      signalSubscriptions: [embedded],
    });
    expect(states.get('n-sub')).toBeUndefined();
  });

  it('leva à etapa as mensagens que ela espera, com o prazo, e ao subprocesso embutido as das bordas dele', () => {
    const own = fakeMessageSubscription({
      step: 'review',
      stepName: 'Analisar',
    });
    const embedded = fakeMessageSubscription({
      activationId: 'token-1',
      step: 'n-sub',
      stepName: 'Separar pedido',
      exception: { id: 'x-any', name: 'Aviso', interrupting: false },
    });
    const dueAt = '2026-12-12T09:00:00.000Z';
    const run = fakeRun({
      activations: [
        fakeMessageActivation({ step: 'review', stepName: 'Analisar', dueAt }),
      ],
      messageSubscriptions: [embedded, own],
    });

    const { details, states } = runMarks({ run, timeline: [], steps: STEPS });

    expect(states.get('review')).toBe('active');
    expect(details.get('review')?.messageWaits).toEqual([{ ...own, dueAt }]);
    expect(details.get('n-sub')).toMatchObject({
      name: 'Separar pedido',
      messageWaits: [embedded],
    });
    expect(states.get('n-sub')).toBeUndefined();
  });

  it('leva ao detalhe da etapa a espera por intervenção, com o incidente lido dela', () => {
    const run = fakeRun({
      activations: [
        fakeIncidentActivation({ step: 'review', stepName: 'Analisar' }),
        fakeIncidentActivation({
          step: 'route',
          stepName: 'Rota',
          activationId: 'token-9',
          incidentId: 'inc-9',
        }),
      ],
    });
    const incident = fakeIncident({ step: 'review', cause: 'child-failed' });

    const marks = runMarks({
      run,
      timeline: [],
      steps: STEPS,
      incidents: [incident],
    });

    expect(marks.details.get('review')?.incidentWaits).toMatchObject([
      {
        activation: { incidentId: 'inc-1' },
        incident: { cause: 'child-failed' },
      },
    ]);
    expect(marks.details.get('route')?.incidentWaits).toMatchObject([
      { activation: { incidentId: 'inc-9' } },
    ]);
    expect(
      marks.details.get('route')?.incidentWaits?.[0]?.incident,
    ).toBeUndefined();
  });

  it('leva ao detalhe da etapa a filha que ela espera, com o estado dela quando a tela já a leu', () => {
    const run = fakeRun({
      activations: [
        fakeChildActivation({ step: 'review', stepName: 'Analisar' }),
        fakeChildActivation({
          activationId: 'token-9',
          step: 'route',
          stepName: 'Rota',
          childRunId: 'run-9',
        }),
      ],
    });

    const marks = runMarks({
      run,
      timeline: [],
      steps: STEPS,
      children: [fakeChildRun({ lifecycle: 'paused' })],
    });

    expect(marks.details.get('review')?.childWaits).toEqual([
      { childRunId: 'run-2', stateText: 'Pausada' },
    ]);
    expect(marks.details.get('route')?.childWaits).toEqual([
      { childRunId: 'run-9', stateText: undefined },
    ]);
  });

  it('acha a filha pela ativação de origem quando a etapa não traz o endereço dela', () => {
    const run = fakeRun({
      activations: [
        fakeChildActivation({ step: 'review', childRunId: undefined }),
      ],
    });

    const marks = runMarks({
      run,
      timeline: [],
      steps: STEPS,
      children: [fakeChildRun()],
    });

    expect(marks.details.get('review')?.childWaits).toEqual([
      { childRunId: 'run-2', stateText: 'Em andamento' },
    ]);
  });

  it('leva ao detalhe da etapa original a compensação em curso que a desfaz, sem marcá-la como em curso nem trocar o nome dela', () => {
    const run = fakeRun({
      activations: [
        fakeCompensationActivation({
          step: 'review',
          stepName: 'Desfazer: Analisar',
          compensationOf: 'review',
        }),
      ],
      stepStates: {
        states: new Map([['review', 'done']]),
        takenExits: new Set(),
      },
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.states.get('review')).toBe('done');
    expect(marks.details.get('review')?.name).toBe('Analisar');
    expect(marks.details.get('review')?.compensations).toEqual([
      { activationId: 'token-6', name: 'Desfazer: Analisar' },
    ]);
  });

  it('não leva compensação aos detalhes da etapa que nenhuma compensação desfaz', () => {
    const run = fakeRun({
      activations: [fakeTimerActivation({ step: 'review' })],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.details.get('review')?.compensations).toBeUndefined();
  });

  it('não leva espera por filha aos detalhes da etapa que espera outra coisa', () => {
    const run = fakeRun({
      activations: [fakeTimerActivation({ step: 'review' })],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.details.get('review')?.childWaits).toBeUndefined();
  });

  it('não liga a etapa ao incidente de outra execução com o mesmo `incidentId`', () => {
    const run = fakeRun({
      activations: [fakeIncidentActivation({ step: 'review' })],
    });
    const foreign = fakeIncident({ runId: 'run-9', cause: 'child-failed' });

    const marks = runMarks({
      run,
      timeline: [],
      steps: STEPS,
      incidents: [foreign],
    });

    expect(
      marks.details.get('review')?.incidentWaits?.[0]?.incident,
    ).toBeUndefined();
  });

  it('não leva espera por intervenção aos detalhes da etapa que espera outra coisa', () => {
    const run = fakeRun({
      activations: [fakeTimerActivation({ step: 'review' })],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.details.get('review')?.incidentWaits).toBeUndefined();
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

describe('runMarks: atividade avulsa', () => {
  it('não marca no desenho a atividade que não está nele', () => {
    const marks = runMarks({
      run: fakeRun({ activations: [fakeAdHocActivation()] }),
      timeline: [],
      steps: STEPS,
    });

    expect(marks.states.has('ad-hoc-1')).toBe(false);
    expect(marks.details.has('ad-hoc-1')).toBe(false);
  });
});

describe('runMarks: erros', () => {
  it('registra o erro capturado na etapa e na borda', () => {
    const caught = fakeTimelineEntry({
      type: 'run.error-caught.v1',
      body: { step: 'review', exception: 'borda', exceptionName: 'Recusa' },
    });

    const marks = runMarks({
      run: fakeRun({ activations: [] }),
      timeline: [caught, caught],
      steps: STEPS,
    });

    expect(marks.details.get('review')?.events).toHaveLength(2);
    expect(marks.details.get('borda')?.name).toBe('Recusa');
  });
});

describe('runMarks: eventos de borda', () => {
  const LATE: RunBoundary = {
    step: 'review',
    id: 'late',
    name: 'Passou de dois dias',
    trigger: 'timer',
    interrupting: false,
    dueAt: '2026-12-12T09:00:00.000Z',
  };
  const RAISED = fakeTimelineEntry({
    type: 'run.step-decided.v1',
    body: { step: 'review', stepName: 'Analisar', exits: ['late'] },
  });

  it('leva à etapa em curso os eventos armados dela', () => {
    const run = fakeRun({
      activations: [
        fakeTimerActivation({ step: 'review', boundaries: [LATE] }),
        fakeTimerActivation({ step: 'review', boundaries: [] }),
        fakeTimerActivation({ step: 'route' }),
      ],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.details.get('review')?.boundaries).toEqual([LATE]);
    expect(marks.details.get('route')?.boundaries).toBeUndefined();
  });

  it('leva ao subprocesso desenhado por dentro os eventos armados dele, com o nome do desenho', () => {
    const run = fakeRun({ activations: [], blockBoundaries: [LATE] });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.details.get('review')).toMatchObject({
      name: 'Analisar',
      state: undefined,
      boundaries: [LATE],
    });
  });

  it('diz na etapa e na borda qual evento a pessoa acionou', () => {
    const marks = runMarks({
      run: fakeRun({ activations: [] }),
      timeline: [RAISED],
      steps: STEPS,
      boundaries: new Map([['review:late', 'Passou de dois dias']]),
    });

    const raised = { kind: 'event', detail: 'Passou de dois dias' };
    expect(marks.details.get('review')?.events).toMatchObject([raised]);
    expect(marks.details.get('late')).toMatchObject({
      name: 'Passou de dois dias',
      events: [raised],
    });
    expect(marks.takenExits).toContain('review:late');
  });

  it('só diz que a etapa saiu quando o desenho não traz o evento acionado', () => {
    const marks = runMarks({
      run: fakeRun({ activations: [] }),
      timeline: [RAISED],
      steps: STEPS,
    });

    expect(marks.details.get('review')?.events).toMatchObject([
      { kind: 'step' },
    ]);
    expect(marks.details.has('late')).toBe(false);
  });
});
