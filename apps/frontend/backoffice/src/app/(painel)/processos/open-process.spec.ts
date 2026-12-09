import type { ProcessSummary } from '@/shared/api/process-contract';

import {
  neighborDefinition,
  openDefinition,
  resolveAddressRequest,
} from './open-process';

function summary(id: string, name: string): ProcessSummary {
  return {
    id,
    name,
    description: null,
    archived: false,
    draftRevision: { id: 'r-1', number: 1 },
    lastVersion: null,
    updatedAt: '2026-12-01T10:00:00.000Z',
    revision: 1,
  };
}

const first = summary('p-1', 'Primeiro');
const second = summary('p-2', 'Segundo');
const third = summary('p-3', 'Terceiro');
const old = { ...summary('p-9', 'Antigo'), archived: true };

describe('resolveAddressRequest', () => {
  const lists = { live: [first, second], archived: [old] };

  it('não pede nada quando o endereço não traz processo', () => {
    expect(resolveAddressRequest({ ...lists, requestedId: null })).toEqual({});
  });

  it('abre o processo em uso que o endereço pede', () => {
    expect(resolveAddressRequest({ ...lists, requestedId: 'p-2' })).toEqual({
      definitionId: 'p-2',
    });
  });

  it('avisa que o processo arquivado precisa ser restaurado para abrir', () => {
    expect(resolveAddressRequest({ ...lists, requestedId: 'p-9' })).toEqual({
      notice:
        'O processo Antigo está arquivado. Restaure-o em "Arquivados" para abrir.',
    });
  });

  it('avisa que o processo pedido não existe no espaço', () => {
    expect(resolveAddressRequest({ ...lists, requestedId: 'x' })).toEqual({
      notice:
        'O processo pedido no endereço não existe neste espaço. Outro processo foi aberto no lugar.',
    });
  });
});

describe('openDefinition', () => {
  const live = [first, second, third];

  it('abre o primeiro candidato que está em uso', () => {
    expect(
      openDefinition({ live, candidates: [undefined, 'x', 'p-3', 'p-2'] }),
    ).toBe(third);
  });

  it('abre o primeiro da lista quando nenhum candidato serve', () => {
    expect(openDefinition({ live, candidates: [null, 'p-9'] })).toBe(first);
  });

  it('não abre nada quando não há processo em uso', () => {
    expect(openDefinition({ live: [], candidates: ['p-1'] })).toBeUndefined();
  });
});

describe('neighborDefinition', () => {
  const live = [first, second, third];

  it('escolhe o seguinte e, no fim da lista, o anterior', () => {
    expect(neighborDefinition({ live, definitionId: 'p-1' })).toBe(second);
    expect(neighborDefinition({ live, definitionId: 'p-3' })).toBe(second);
  });

  it('não acha vizinho para o processo que não está na lista ou está sozinho', () => {
    expect(neighborDefinition({ live, definitionId: 'x' })).toBeUndefined();
    expect(
      neighborDefinition({ live: [first], definitionId: 'p-1' }),
    ).toBeUndefined();
  });
});
