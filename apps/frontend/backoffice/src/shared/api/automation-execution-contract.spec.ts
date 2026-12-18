import { describe, expect, it } from 'vitest';

import { toExecution, toExecutionPage } from './automation-execution-contract';

const VALID_EXECUTION = {
  eventId: 'evt-1',
  eventType: 'card.moved',
  depth: 1,
  at: '2026-12-17T12:00:00.000Z',
  status: 'RAN',
  reason: null,
  detail: null,
  actions: [
    { position: 0, kind: 'move_card', outcome: 'APPLIED', reason: null },
  ],
};

describe('toExecution', () => {
  it('lê a execução e os resultados das ações, com o motivo e o detalhe ausentes como null', () => {
    expect(toExecution(VALID_EXECUTION)).toEqual({
      ...VALID_EXECUTION,
      actions: [
        { position: 0, kind: 'move_card', outcome: 'APPLIED', reason: null },
      ],
    });
  });

  it('lê o motivo e o detalhe quando o board os manda como texto', () => {
    const execution = toExecution({
      ...VALID_EXECUTION,
      status: 'SKIPPED',
      reason: 'automation_chain_limit',
      detail: 'profundidade 5',
    });

    expect(execution?.reason).toBe('automation_chain_limit');
    expect(execution?.detail).toBe('profundidade 5');
  });

  it('aceita uma execução sem ações, que é o caso da condição falsa', () => {
    const execution = toExecution({ ...VALID_EXECUTION, actions: undefined });

    expect(execution?.actions).toEqual([]);
  });

  it('recusa quando falta a situação', () => {
    const { status: _status, ...withoutStatus } = VALID_EXECUTION;

    expect(toExecution(withoutStatus)).toBeNull();
  });

  it('recusa quando as ações não são uma lista', () => {
    expect(toExecution({ ...VALID_EXECUTION, actions: 'move' })).toBeNull();
  });

  it('recusa quando uma ação não tem a posição, o tipo ou o resultado', () => {
    const action = { position: 0, kind: 'move_card', outcome: 'APPLIED' };

    expect(
      toExecution({
        ...VALID_EXECUTION,
        actions: [{ ...action, position: '0' }],
      }),
    ).toBeNull();
    expect(
      toExecution({ ...VALID_EXECUTION, actions: [{ ...action, kind: 1 }] }),
    ).toBeNull();
    expect(toExecution({ ...VALID_EXECUTION, actions: [null] })).toBeNull();
  });

  it('recusa o corpo que não é um objeto', () => {
    expect(toExecution('execução')).toBeNull();
  });
});

describe('toExecutionPage', () => {
  it('lê os itens e o cursor da página seguinte', () => {
    expect(
      toExecutionPage({ items: [VALID_EXECUTION], nextCursor: '5' }),
    ).toEqual({
      items: [toExecution(VALID_EXECUTION)],
      nextCursor: '5',
    });
  });

  it('lê a última página com o cursor como null', () => {
    expect(toExecutionPage({ items: [], nextCursor: null })).toEqual({
      items: [],
      nextCursor: null,
    });
  });

  it('recusa a página quando um item não tem a forma do contrato', () => {
    expect(
      toExecutionPage({ items: [{ eventId: 'evt-2' }], nextCursor: null }),
    ).toBeNull();
  });

  it('recusa o corpo que não é uma página', () => {
    expect(toExecutionPage(null)).toBeNull();
  });
});
