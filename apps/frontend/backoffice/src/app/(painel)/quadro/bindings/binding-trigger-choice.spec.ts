import type { ProcessStart } from '@/shared/process/process-starts';

import {
  chosenStart,
  isTriggerReady,
  startChoices,
  triggerOf,
  triggerProblem,
} from './binding-trigger-choice';

const STORE: ProcessStart = { nodeId: 'loja', name: 'Loja', events: [] };
const SITE: ProcessStart = { nodeId: 'site', name: 'Site', events: [] };
const ORDER: ProcessStart = {
  nodeId: 'pedido',
  name: 'Pedido chegou',
  events: [{ definitionId: 'd', kind: 'message', eventName: 'pedido' }],
};

const NEW = { startNodeId: '' };

describe('o que começa o processo no vínculo', () => {
  it('sem escolha, segue o que a versão aceita, com a coluna na frente', () => {
    expect(triggerOf({ draft: NEW, starts: [] })).toBe('column');
    expect(triggerOf({ draft: NEW, starts: [STORE, ORDER] })).toBe('column');
    expect(triggerOf({ draft: NEW, starts: [ORDER] })).toBe('event');
  });

  it('não troca em silêncio o gatilho escolhido: diz por que a versão não o aceita', () => {
    const byColumn = { trigger: 'column', startNodeId: '' } as const;
    const byEvent = { trigger: 'event', startNodeId: '' } as const;

    expect(triggerOf({ draft: byColumn, starts: [ORDER] })).toBe('column');
    expect(triggerProblem({ draft: byColumn, starts: [ORDER] })).toBe(
      'Esta versão só começa por evento.',
    );
    expect(triggerProblem({ draft: byEvent, starts: [STORE] })).toMatch(
      /^Esta versão não tem Início por evento/,
    );
    expect(isTriggerReady({ draft: byEvent, starts: [STORE] })).toBe(false);
    expect(triggerProblem({ draft: byEvent, starts: [ORDER] })).toBe(undefined);
    expect(triggerProblem({ draft: byColumn, starts: [] })).toBe(undefined);
  });

  it('pede o Início só com mais de um sem gatilho, e só no vínculo por coluna', () => {
    const starts = [STORE, SITE, ORDER];

    expect(startChoices({ draft: NEW, starts })).toEqual([STORE, SITE]);
    expect(isTriggerReady({ draft: NEW, starts })).toBe(false);
    const chosen = { startNodeId: 'site' };
    expect(chosenStart({ draft: chosen, starts })).toBe(SITE);
    expect(isTriggerReady({ draft: chosen, starts })).toBe(true);
    expect(startChoices({ draft: NEW, starts: [STORE, ORDER] })).toEqual([]);
    expect(
      startChoices({ draft: { ...chosen, trigger: 'event' }, starts }),
    ).toEqual([]);
  });

  it('o Início que a versão não tem conta como falta', () => {
    const draft = { startNodeId: 'sumiu' };

    expect(chosenStart({ draft, starts: [STORE, SITE] })).toBe(undefined);
    expect(isTriggerReady({ draft, starts: [STORE, SITE] })).toBe(false);
  });
});
