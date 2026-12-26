import type { ProcessStart } from '@/shared/process/process-starts';

import { needsVersionStarts, startLines } from './binding-start-lines';
import { inUse } from './process-bindings-test-kit';

const NOW = new Date('2026-12-26T12:00:00Z');
const COLUMN = {
  kind: 'column',
  columnId: 'todo',
  cardTypeMatch: 'any',
  cardTypeId: null,
} as const;
const EVENT = {
  kind: 'event',
  columnId: 'todo',
  cardTypeMatch: 'default',
  cardTypeId: null,
} as const;
const STARTS: readonly ProcessStart[] = [
  { nodeId: 'loja', name: 'Loja', events: [] },
  {
    nodeId: 'mes',
    name: 'Todo mês',
    events: [
      {
        definitionId: 'd',
        kind: 'timer',
        timer: {
          timeCycle: 'R/2027-01-05T08:00/P1M',
          timeZone: 'America/Sao_Paulo',
        },
      },
      { definitionId: 'e', kind: 'signal', eventName: 'fechou' },
    ],
  },
];

describe('o que o desenho diz do começo do vínculo', () => {
  it('só precisa do desenho com o Início escolhido ou com um Início por tempo', () => {
    const timer = { nodeId: 'mes', name: 'Todo mês', kind: 'timer' } as const;
    const signal = { nodeId: 'x', name: 'X', kind: 'signal' } as const;

    expect(needsVersionStarts(inUse())).toBe(false);
    expect(
      needsVersionStarts(inUse({ trigger: { ...COLUMN, startNodeId: 'a' } })),
    ).toBe(true);
    expect(
      needsVersionStarts(inUse({ trigger: { ...EVENT, starts: [timer] } })),
    ).toBe(true);
    expect(
      needsVersionStarts(inUse({ trigger: { ...EVENT, starts: [signal] } })),
    ).toBe(false);
  });

  it('diz o nome do Início escolhido, e nada quando a versão não o tem', () => {
    const lines = (startNodeId: string) =>
      startLines({
        binding: inUse({ trigger: { ...COLUMN, startNodeId } }),
        starts: STARTS,
        now: NOW,
      });

    expect(lines('loja')).toEqual(['Começa pelo Início "Loja".']);
    expect(lines('sumiu')).toEqual([]);
  });

  it('diz a próxima vez de cada Início por tempo, no fuso do desenho', () => {
    expect(
      startLines({
        binding: inUse({ trigger: EVENT }),
        starts: STARTS,
        now: NOW,
      }),
    ).toEqual([
      'Todo mês: próxima vez prevista em 05/01/2027 às 08:00 (America/Sao_Paulo).',
    ]);
  });
});
