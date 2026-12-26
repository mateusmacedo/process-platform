import { fakeTimelineEntry } from '@/shared/api/run-api-fake';

import {
  decisionRecords,
  exitsOf,
  isDecision,
  runTimelineText,
} from './run-decisions';

const BOUNDARIES = new Map([['sub/review:late', 'Passou de dois dias']]);

const decided = (body: Readonly<Record<string, unknown>>) =>
  fakeTimelineEntry({
    type: 'run.step-decided.v1',
    body: { step: 'sub/review', ...body },
  });

describe('etapa resolvida', () => {
  it('reconhece o fato e lê as saídas dele', () => {
    expect(isDecision(decided({}))).toBe(true);
    expect(isDecision(fakeTimelineEntry({ type: 'run.started.v1' }))).toBe(
      false,
    );
    expect(exitsOf(decided({ exits: ['out', '', 7] }))).toEqual(['out']);
    expect(exitsOf(decided({ exits: 'out' }))).toEqual([]);
  });

  it.each([
    [['out'], 'step'],
    [['a', 'b'], 'choice'],
  ])('registra na etapa a resolução pelas saídas %o', (exits, kind) => {
    const records = decisionRecords({
      entry: decided({ exits }),
      boundaries: BOUNDARIES,
    });

    expect(records).toMatchObject([
      { stepRef: 'sub/review', name: 'sub/review', event: { kind } },
    ]);
  });

  it('registra na etapa e no evento de borda o acionamento por uma pessoa', () => {
    const records = decisionRecords({
      entry: decided({ stepName: 'Analisar', exits: ['late'] }),
      boundaries: BOUNDARIES,
    });

    const event = { kind: 'event', detail: 'Passou de dois dias' };
    expect(records).toMatchObject([
      { stepRef: 'sub/review', name: 'Analisar', event },
      { stepRef: 'sub/late', name: 'Passou de dois dias', event },
    ]);
  });
});

describe('runTimelineText', () => {
  it('diz o evento de borda que a pessoa acionou, pelo nome da etapa ou pelo endereço dela', () => {
    const textOf = (body: Readonly<Record<string, unknown>>) =>
      runTimelineText({ entry: decided(body), boundaries: BOUNDARIES });

    expect(textOf({ stepName: 'Analisar', exits: ['late'] })).toBe(
      'Borda "Passou de dois dias" acionada por uma pessoa na etapa "Analisar", interrompendo a atividade',
    );
    expect(textOf({ exits: ['late'] })).toContain('na etapa "sub/review"');
  });

  it('mantém o texto comum dos outros fatos e da saída que não é um evento de borda', () => {
    const paused = fakeTimelineEntry({ type: 'run.paused.v1', body: {} });

    expect(
      runTimelineText({
        entry: decided({ stepName: 'Analisar', exits: ['out'] }),
        boundaries: BOUNDARIES,
      }),
    ).toBe('Etapa "Analisar" resolvida');
    expect(runTimelineText({ entry: paused, boundaries: BOUNDARIES })).toBe(
      'Processo pausado',
    );
  });
});
