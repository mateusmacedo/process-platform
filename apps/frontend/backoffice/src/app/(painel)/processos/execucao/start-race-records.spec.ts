import { fakeRun, fakeTimelineEntry } from '@/shared/api/run-api-fake';

import { runTimelineText } from './run-decisions';
import { runMarks } from './run-step-states';
import { startRaceRecords } from './start-race-records';

const TAKEN = fakeTimelineEntry({
  eventId: 'e-1',
  type: 'run.start-taken.v1',
  body: {
    step: 'pedido',
    stepName: 'Pedido chegou',
    trigger: 'message',
    eventName: 'pedido',
  },
});

const DECIDED = fakeTimelineEntry({
  eventId: 'e-2',
  type: 'run.event-race-decided.v1',
  body: {
    step: 'esperar',
    stepName: 'Resposta ou prazo',
    winner: {
      step: 'resposta',
      stepName: 'Resposta chegou',
      trigger: 'message',
    },
    lost: [{ step: 'prazo', stepName: 'Prazo' }],
  },
});

describe('começo e Decisão por evento no diagrama da execução', () => {
  it('põe no Início o evento que começou a execução', () => {
    const records = startRaceRecords(TAKEN);

    expect(records).toHaveLength(1);
    expect(records[0]).toMatchObject({
      stepRef: 'pedido',
      name: 'Pedido chegou',
      event: { kind: 'started', detail: 'Mensagem pedido' },
    });
  });

  it('o Início sem gatilho escolhido no vínculo não diz evento', () => {
    const entry = fakeTimelineEntry({
      type: 'run.start-taken.v1',
      body: { step: 'loja', stepName: 'Loja' },
    });

    const [record] = startRaceRecords(entry);
    expect(record?.name).toBe('Loja');
    expect(record?.event.detail).toBeUndefined();
  });

  it('não dá registro a outro fato', () => {
    const started = fakeTimelineEntry({
      type: 'run.started.v1',
      body: { trigger: 'manual' },
    });

    expect(startRaceRecords(started)).toEqual([]);
  });

  it('marca a Decisão com o que ocorreu primeiro e cada espera que saiu', () => {
    const { details } = runMarks({
      run: fakeRun({ activations: [], stepStates: null }),
      timeline: [DECIDED, TAKEN],
      steps: [],
    });

    expect(details.get('esperar')?.events).toMatchObject([
      { kind: 'race-won', detail: 'Resposta chegou' },
    ]);
    expect(details.get('prazo')?.events).toMatchObject([
      { kind: 'race-lost', detail: 'Resposta chegou ocorreu primeiro' },
    ]);
    expect(details.get('pedido')?.events).toMatchObject([
      { kind: 'started', detail: 'Mensagem pedido' },
    ]);
  });

  it('a execução migrada continua dizendo de onde veio', () => {
    const entry = fakeTimelineEntry({
      type: 'run.started.v1',
      body: { trigger: 'event', migratedFrom: 'run-0' },
    });

    expect(runTimelineText({ entry, boundaries: new Map() })).toBe(
      'Iniciada por migração da execução run-0',
    );
  });
});
