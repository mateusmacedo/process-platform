import type { BindingActivation } from '@/shared/api/binding-api';

import { refusalsOf } from './binding-refusals';

const ACTIVATION: BindingActivation = {
  workspaceId: 'ws-1',
  boardId: 'b-1',
  bindingKey: 'contratos',
  idempotencyKey: 'key-1',
  revision: 0,
  trigger: 'column',
  triggerColumnId: 'done',
  cardTypeMatch: 'catalog',
  cardTypeId: 'type-x',
  processId: 'p-1',
  processVersion: 3,
  milestones: [
    { milestone: 'Em análise', columnId: 'doing' },
    { milestone: 'Aprovado', columnId: 'gone' },
  ],
  guardedColumnIds: ['review', 'gone'],
  manualColumnChangesDuringRun: 'allowed',
  onAutomatedMoveAtCapacity: 'wait',
};

describe('refusalsOf', () => {
  it('põe cada motivo do binding_invalid no campo da tela a que ele se refere', () => {
    const refusals = refusalsOf({
      activation: ACTIVATION,
      fields: [
        { name: 'triggerColumnId', message: 'Não pode ser a de conclusão.' },
        { name: 'cardTypeId', message: 'O tipo precisa ser do catálogo.' },
        { name: 'processVersion', message: 'A versão 3 foi desativada.' },
        { name: 'milestones[1].columnId', message: 'A coluna do marco sumiu.' },
        { name: 'guardedColumnIds[1]', message: 'A coluna sumiu.' },
        { name: 'bindingKey', message: 'Chave recusada.' },
        { name: 'onAutomatedMoveAtCapacity', message: 'Opção inválida.' },
      ],
    });

    expect(refusals).toEqual({
      trigger: 'Não pode ser a de conclusão.',
      cardType: 'O tipo precisa ser do catálogo.',
      processVersion: 'A versão 3 foi desativada.',
      atCapacity: 'Opção inválida.',
      milestones: { Aprovado: 'A coluna do marco sumiu.' },
      guarded: { gone: 'A coluna sumiu.' },
      other: ['Chave recusada.'],
    });
  });

  it('deixa entre os demais o motivo cujo índice não está na ativação enviada', () => {
    const refusals = refusalsOf({
      activation: ACTIVATION,
      fields: [
        { name: 'milestones[5].milestone', message: 'Marco a mais.' },
        { name: 'guardedColumnIds[9]', message: 'Coluna a mais.' },
        { name: 'constructor', message: 'Campo estranho.' },
      ],
    });

    expect(refusals.milestones).toEqual({});
    expect(refusals.guarded).toEqual({});
    expect(refusals.other).toEqual([
      'Marco a mais.',
      'Coluna a mais.',
      'Campo estranho.',
    ]);
  });

  it('põe a recusa do Início escolhido no campo dele', () => {
    const message = 'O início escolhido começa por evento.';

    expect(
      refusalsOf({
        activation: ACTIVATION,
        fields: [{ name: 'startNodeId', message }],
      }).start,
    ).toBe(message);
  });
});
