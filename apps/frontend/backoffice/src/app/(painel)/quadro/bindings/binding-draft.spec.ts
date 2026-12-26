import type { BindingData } from '@/shared/api/binding-contract';
import type { ProcessStart } from '@/shared/process/process-starts';

import {
  ANY_CARD_TYPE,
  activationOf,
  bindingKeyFor,
  DEFAULT_CARD_TYPE,
  draftOfBinding,
  newBindingDraft,
  withGuard,
  withMilestone,
  withProcess,
} from './binding-draft';

const ON_BOARD = { workspaceId: 'ws-1', boardId: 'b-1' };

function binding(overrides: Partial<BindingData> = {}): BindingData {
  return {
    bindingKey: 'contratos',
    version: 2,
    trigger: {
      kind: 'column',
      columnId: 'todo',
      cardTypeMatch: 'any',
      cardTypeId: null,
    },
    processId: 'p-1',
    processVersion: 3,
    milestones: [{ milestone: 'Em análise', columnId: 'doing' }],
    guardedColumnIds: ['done'],
    manualColumnChangesDuringRun: 'blocked',
    onAutomatedMoveAtCapacity: 'exceed',
    activatedBy: 'person-1',
    activatedAt: '2026-12-10T12:00:00Z',
    ...overrides,
  };
}

describe('bindingKeyFor', () => {
  it('tira acento, passa para minúsculas e troca o resto por hífen', () => {
    expect(bindingKeyFor({ name: 'Revisão de Contrato!', taken: [] })).toBe(
      'revisao-de-contrato',
    );
  });

  it('acrescenta um número quando o quadro já usa a chave', () => {
    expect(
      bindingKeyFor({ name: 'Compras', taken: ['compras', 'compras-2'] }),
    ).toBe('compras-3');
  });

  it('usa "vinculo" quando o nome não tem letra nem número', () => {
    expect(bindingKeyFor({ name: '¿?', taken: [] })).toBe('vinculo');
  });

  it('corta a chave em 64 caracteres, sem hífen no fim', () => {
    const key = bindingKeyFor({ name: `${'a'.repeat(63)} b`, taken: [] });

    expect(key).toBe('a'.repeat(63));
  });
});

describe('draftOfBinding e activationOf', () => {
  it('leva o vínculo em uso de volta à mesma ativação, com a versão lida no If-Match e a opção da coluna cheia mantida', () => {
    const draft = draftOfBinding(binding());

    const activation = activationOf({
      on: ON_BOARD,
      draft,
      bindingKey: 'contratos',
      milestones: ['Em análise', 'Aprovado'],
      starts: [],
      idempotencyKey: 'key-1',
    });

    expect(activation).toEqual({
      ...ON_BOARD,
      bindingKey: 'contratos',
      idempotencyKey: 'key-1',
      revision: 2,
      trigger: 'column',
      triggerColumnId: 'todo',
      cardTypeMatch: 'any',
      processId: 'p-1',
      processVersion: 3,
      milestones: [{ milestone: 'Em análise', columnId: 'doing' }],
      guardedColumnIds: ['done'],
      manualColumnChangesDuringRun: 'blocked',
      onAutomatedMoveAtCapacity: 'exceed',
    });
  });

  it('lê o filtro de tipo do gatilho: padrão e do catálogo', () => {
    const fallback = draftOfBinding(
      binding({
        trigger: {
          kind: 'column',
          columnId: 'todo',
          cardTypeMatch: 'default',
          cardTypeId: null,
        },
      }),
    );
    const typed = draftOfBinding(
      binding({
        trigger: {
          kind: 'column',
          columnId: 'todo',
          cardTypeMatch: 'catalog',
          cardTypeId: 'type-1',
        },
      }),
    );

    expect(fallback.cardType).toBe(DEFAULT_CARD_TYPE);
    expect(typed.cardType).toBe('type-1');
    expect(
      activationOf({
        on: ON_BOARD,
        draft: typed,
        bindingKey: 'contratos',
        milestones: [],
        starts: [],
        idempotencyKey: 'key-1',
      }),
    ).toMatchObject({ cardTypeMatch: 'catalog', cardTypeId: 'type-1' });
    expect(
      activationOf({
        on: ON_BOARD,
        draft: fallback,
        bindingKey: 'contratos',
        milestones: [],
        starts: [],
        idempotencyKey: 'key-1',
      }),
    ).toMatchObject({ cardTypeMatch: 'default' });
  });

  it('guarda o Início escolhido e só o envia quando a versão tem mais de um sem gatilho', () => {
    const draft = draftOfBinding(
      binding({
        trigger: {
          kind: 'column',
          columnId: 'todo',
          cardTypeMatch: 'any',
          cardTypeId: null,
          startNodeId: 'site',
        },
      }),
    );
    const sent = (starts: readonly ProcessStart[]) =>
      activationOf({
        on: ON_BOARD,
        draft,
        bindingKey: 'contratos',
        milestones: [],
        starts,
        idempotencyKey: 'key-1',
      });
    const store = { nodeId: 'loja', name: 'Loja', events: [] };
    const site = { nodeId: 'site', name: 'Site', events: [] };

    expect(sent([store, site]).startNodeId).toBe('site');
    expect(sent([site])).not.toHaveProperty('startNodeId');
  });

  it('o vínculo por evento volta por evento, sem tipo de cartão nem Início', () => {
    const draft = draftOfBinding(
      binding({
        trigger: {
          kind: 'event',
          columnId: 'todo',
          cardTypeMatch: 'default',
          cardTypeId: null,
          starts: [{ nodeId: 's', name: 'Todo mês', kind: 'timer' }],
        },
      }),
    );

    const activation = activationOf({
      on: ON_BOARD,
      draft,
      bindingKey: 'contratos',
      milestones: [],
      starts: [],
      idempotencyKey: 'key-1',
    });

    expect(activation).toMatchObject({
      trigger: 'event',
      triggerColumnId: 'todo',
    });
    expect(activation).not.toHaveProperty('cardTypeMatch');
    expect(activation).not.toHaveProperty('startNodeId');
  });

  it('não envia o marco que a versão não tem, o que ficou sem coluna nem a coluna de início protegida; o vínculo novo espera a vaga', () => {
    const draft = {
      ...newBindingDraft({
        startColumnIds: ['todo', 'doing'],
        processId: 'p-1',
        processVersion: 1,
      }),
      milestoneColumns: { Antigo: 'doing', 'Em análise': '' },
      guardedColumnIds: ['todo', 'done'],
    };

    const activation = activationOf({
      on: ON_BOARD,
      draft,
      bindingKey: 'contratos',
      milestones: ['Em análise'],
      starts: [],
      idempotencyKey: 'key-1',
    });

    expect(activation).toMatchObject({
      revision: 0,
      triggerColumnId: 'todo',
      cardTypeMatch: 'any',
      milestones: [],
      guardedColumnIds: ['done'],
      manualColumnChangesDuringRun: 'allowed',
      onAutomatedMoveAtCapacity: 'wait',
    });
  });
});

describe('mudanças do rascunho', () => {
  it('troca o processo pela versão ativa mais nova e esquece os marcos do anterior', () => {
    const draft = draftOfBinding(binding());

    const next = withProcess({
      draft,
      process: {
        id: 'p-2',
        name: 'Compras',
        versions: [
          {
            number: 4,
            hash: 'h4',
            sourceRevision: 'r4',
            author: 'Ana',
            at: '',
            active: false,
          },
          {
            number: 3,
            hash: 'h3',
            sourceRevision: 'r3',
            author: 'Ana',
            at: '',
            active: true,
          },
        ],
      },
    });

    expect(next).toMatchObject({
      processId: 'p-2',
      processVersion: 3,
      milestoneColumns: {},
    });
  });

  it('escolhe a coluna do marco e liga e desliga a proteção da coluna', () => {
    const draft = newBindingDraft({
      startColumnIds: [],
      processId: 'p-1',
      processVersion: 1,
    });

    const guarded = withGuard({ draft, columnId: 'done', guarded: true });
    const released = withGuard({
      draft: guarded,
      columnId: 'done',
      guarded: false,
    });
    const moved = withMilestone({
      draft,
      milestone: 'Em análise',
      columnId: 'doing',
    });

    expect(draft.triggerColumnId).toBe('');
    expect(draft.cardType).toBe(ANY_CARD_TYPE);
    expect(guarded.guardedColumnIds).toEqual(['done']);
    expect(released.guardedColumnIds).toEqual([]);
    expect(moved.milestoneColumns).toEqual({ 'Em análise': 'doing' });
  });
});
