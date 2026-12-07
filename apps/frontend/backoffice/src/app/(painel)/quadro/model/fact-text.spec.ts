import type { UnknownRecord } from '@/shared/process/stored-values';

import { type FactNames, factText } from './fact-text';

const LANES: Readonly<Record<string, string>> = {
  todo: 'A fazer',
  done: 'Concluído',
};

const NAMES: FactNames = {
  lane: (columnId) => LANES[columnId],
  cardType: (typeId) => (typeId === 't-order' ? 'Pedido' : undefined),
  person: (personId) => (personId === 'p-2' ? 'Bia' : undefined),
  field: (name) => (name === 'nota_fiscal' ? 'Nota fiscal' : undefined),
};

function textOf(type: string, body: UnknownRecord = {}): string {
  return factText({ type, body, names: NAMES });
}

describe('factText', () => {
  it.each([
    ['criado', 'card.created.v1', { columnId: 'todo' }, 'Criado em A fazer.'],
    [
      'criado em coluna removida',
      'card.created.v1',
      { columnId: 'c-9' },
      'Criado em uma coluna removida.',
    ],
    [
      'título alterado',
      'card.retitled.v1',
      { title: 'Papel A4' },
      'Título alterado para "Papel A4".',
    ],
    [
      'descrição alterada',
      'card.description-changed.v1',
      {},
      'Descrição alterada.',
    ],
    [
      'movido de uma coluna para outra',
      'card.moved.v1',
      { fromColumnId: 'todo', toColumnId: 'done' },
      'Movido de A fazer para Concluído.',
    ],
    [
      'movido dentro da mesma coluna',
      'card.moved.v1',
      { fromColumnId: 'todo', toColumnId: 'todo' },
      'Mudou de lugar em A fazer.',
    ],
    [
      'movido entre colunas removidas',
      'card.moved.v1',
      { fromColumnId: 'c-8', toColumnId: 'c-9' },
      'Movido de uma coluna removida para uma coluna removida.',
    ],
    [
      'entrada acima do limite',
      'card.wip-limit-exceeded.v1',
      { columnId: 'todo', occupancy: 4, limit: 3 },
      'Entrou em A fazer acima do limite da coluna (4 de 3).',
    ],
    [
      'entrada acima do limite sem os números',
      'card.wip-limit-exceeded.v1',
      { columnId: 'todo' },
      'Entrou em A fazer acima do limite da coluna (0 de 0).',
    ],
    [
      'tipo alterado',
      'card.type-changed.v1',
      { typeId: 't-order' },
      'Tipo alterado para Pedido.',
    ],
    [
      'tipo alterado para um tipo removido',
      'card.type-changed.v1',
      { typeId: 't-9' },
      'Tipo alterado para um tipo removido.',
    ],
    ['tipo tirado', 'card.type-cleared.v1', {}, 'Tipo alterado para Cartão.'],
    [
      'um campo alterado',
      'card.fields-changed.v1',
      { fields: [{ name: 'valor' }] },
      'Campo alterado: valor.',
    ],
    [
      'vários campos alterados',
      'card.fields-changed.v1',
      { fields: ['valor', 'nota'] },
      'Campos alterados: valor, nota.',
    ],
    [
      'campos alterados com o rótulo do tipo, quando a tela o conhece',
      'card.fields-changed.v1',
      { fields: ['nota_fiscal', 'valor'] },
      'Campos alterados: Nota fiscal, valor.',
    ],
    [
      'campos alterados sem nomes',
      'card.fields-changed.v1',
      {},
      'Campos alterados.',
    ],
    [
      'etiquetas incluídas e removidas',
      'card.labels-changed.v1',
      {
        added: [{ name: 'Urgente' }],
        removed: ['Antiga', { name: 'Outra' }],
      },
      'Etiqueta incluída: Urgente. Etiquetas removidas: Antiga, Outra.',
    ],
    [
      'várias etiquetas incluídas',
      'card.labels-changed.v1',
      { added: [{ name: 'A' }, { name: 'B' }] },
      'Etiquetas incluídas: A, B.',
    ],
    [
      'uma etiqueta removida',
      'card.labels-changed.v1',
      { removed: [{ name: 'X' }] },
      'Etiqueta removida: X.',
    ],
    [
      'prazo definido',
      'card.due-changed.v1',
      { due: '2026-12-10' },
      'Prazo definido para 10/12/2026.',
    ],
    ['prazo retirado', 'card.due-cleared.v1', {}, 'Prazo retirado.'],
    [
      'prazo cumprido',
      'card.due-completed.v1',
      {},
      'Prazo marcado como cumprido.',
    ],
    [
      'prazo reaberto',
      'card.due-reopened.v1',
      {},
      'Prazo marcado como não cumprido.',
    ],
    [
      'responsável pelo membro do espaço',
      'card.assigned.v1',
      { personId: 'p-2' },
      'Responsável: Bia.',
    ],
    [
      'responsável pelo nome que o fato guardou',
      'card.assigned.v1',
      { personId: 'p-9', name: 'Carla' },
      'Responsável: Carla.',
    ],
    [
      'responsável que ninguém conhece',
      'card.assigned.v1',
      { personId: 'p-9' },
      'Responsável definido.',
    ],
    ['responsável retirado', 'card.unassigned.v1', {}, 'Responsável retirado.'],
    [
      'checklist com itens feitos',
      'card.checklist-changed.v1',
      { total: 3, done: 1 },
      'Checklist com 1 de 3 itens feitos.',
    ],
    [
      'checklist esvaziado',
      'card.checklist-changed.v1',
      { total: 0, done: 0 },
      'Checklist esvaziado.',
    ],
    [
      'item convertido em filho',
      'card.checklist-item-converted.v1',
      { text: 'Cotar' },
      'Item "Cotar" do checklist convertido em card filho.',
    ],
    [
      'anexo adicionado',
      'card.attachment-added.v1',
      { name: 'plano.pdf' },
      'Anexo plano.pdf adicionado.',
    ],
    [
      'anexo removido',
      'card.attachment-removed.v1',
      { name: 'plano.pdf' },
      'Anexo plano.pdf removido.',
    ],
    [
      'pai trocado',
      'card.parent-changed.v1',
      { from: { title: 'A' }, to: { title: 'B' } },
      'Card pai trocado de A para B.',
    ],
    [
      'ligado a um pai',
      'card.parent-changed.v1',
      { to: { title: 'B' } },
      'Ligado ao card pai B.',
    ],
    [
      'desligado do pai conhecido',
      'card.parent-changed.v1',
      { from: { title: 'A' } },
      'Desligado do card pai A.',
    ],
    [
      'desligado do pai sem título',
      'card.parent-changed.v1',
      {},
      'Desligado do card pai.',
    ],
    [
      'bloqueio incluído',
      'card.blocker-added.v1',
      { blocker: { title: 'Toner' } },
      'Passou a ser bloqueado por Toner.',
    ],
    [
      'bloqueio incluído por card sem título',
      'card.blocker-added.v1',
      {},
      'Passou a ser bloqueado por um card.',
    ],
    [
      'bloqueio removido',
      'card.blocker-removed.v1',
      { blocker: { title: 'Toner' } },
      'Deixou de ser bloqueado por Toner.',
    ],
    [
      'bloqueio removido de card sem título',
      'card.blocker-removed.v1',
      {},
      'Deixou de ser bloqueado por um card.',
    ],
    [
      'relação incluída com o quadro',
      'card.relation-added.v1',
      {
        related: { code: 'OP-5', title: 'Pedido', boardName: 'Operação' },
      },
      'Passou a se relacionar com OP-5 Pedido (Operação).',
    ],
    [
      'relação incluída sem o quadro',
      'card.relation-added.v1',
      { related: { code: 'OP-5', title: 'Pedido' } },
      'Passou a se relacionar com OP-5 Pedido.',
    ],
    [
      'relação removida',
      'card.relation-removed.v1',
      { related: { code: 'OP-5', title: 'Pedido', boardName: 'Operação' } },
      'Deixou de se relacionar com OP-5 Pedido (Operação).',
    ],
    [
      'arquivado junto com outro card',
      'card.archived.v1',
      { with: { title: 'Pai' } },
      'Arquivado junto com Pai.',
    ],
    ['arquivado sozinho', 'card.archived.v1', {}, 'Arquivado.'],
    [
      'restaurado junto com outro card',
      'card.restored.v1',
      { columnId: 'todo', with: { title: 'Pai' } },
      'Restaurado em A fazer junto com Pai.',
    ],
    [
      'restaurado sozinho',
      'card.restored.v1',
      { columnId: 'todo' },
      'Restaurado em A fazer.',
    ],
    [
      'duplicado de um card',
      'card.copied.v1',
      { fromCode: 'CP-1', from: { title: 'Papel' } },
      'Duplicado de CP-1 Papel.',
    ],
    [
      'duplicado de um card sem título',
      'card.copied.v1',
      { fromCode: 'CP-1' },
      'Duplicado de CP-1.',
    ],
    [
      'duplicado sem o card de origem',
      'card.copied.v1',
      {},
      'Duplicado de outro card.',
    ],
    [
      'etiquetas alteradas sem os nomes',
      'card.labels-changed.v1',
      {},
      'Etiquetas alteradas.',
    ],
  ])('escreve o fato %s', (_caso, type, body, expected) => {
    expect(textOf(type, body)).toBe(expected);
  });

  it.each([
    ['um fato que o painel não conhece', 'card.misterioso.v1'],
    ['um nome herdado do objeto', 'toString'],
    ['um tipo vazio', ''],
  ])('escreve a frase neutra para %s', (_caso, type) => {
    expect(textOf(type)).toBe('Mudança registrada.');
  });
});
