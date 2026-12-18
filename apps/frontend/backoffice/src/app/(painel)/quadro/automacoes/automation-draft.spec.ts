import { describe, expect, it } from 'vitest';

import {
  fakeAutomation,
  fakeDefinition,
} from '@/shared/api/automation-api-fake';

import {
  type ActionDraft,
  definitionOf,
  draftOf,
  emptyAction,
  emptyDraft,
  intervalSecondsOf,
  TARGET_KINDS_BY_ACTION,
} from './automation-draft';

describe('emptyAction', () => {
  it('começa a ação no primeiro alvo do tipo, com o cartão do evento', () => {
    const action = emptyAction('move_card');

    expect(action).toMatchObject({
      type: 'move_card',
      subject: 'EVENT_CARD',
      targetKind: 'fixed',
      targetId: '',
    });
  });

  it('começa sem alvo quando o tipo não tem alvo', () => {
    expect(emptyAction('set_field')).toMatchObject({
      targetKind: '',
      field: '',
      value: '',
    });
  });

  it('dá uma chave diferente a cada ação nova', () => {
    expect(emptyAction('move_card').key).not.toBe(emptyAction('move_card').key);
  });
});

describe('emptyDraft', () => {
  it('nasce ligada, sem nome e com uma ação de movimento', () => {
    const draft = emptyDraft();

    expect(draft).toMatchObject({
      name: '',
      enabled: true,
      condition: '',
      eventType: 'card.moved',
    });
    expect(draft.actions.map((action) => action.type)).toEqual(['move_card']);
  });
});

describe('draftOf e definitionOf', () => {
  it('ida e volta mantém a definição gravada', () => {
    const definition = fakeDefinition({
      condition: 'entrada.cartao.pai != ""',
      actions: [
        {
          type: 'assign_card',
          subject: 'PARENT_OF_EVENT_CARD',
          field: null,
          value: null,
          target: { kind: 'parent_assignee', id: null },
        },
        {
          type: 'add_label',
          subject: 'EVENT_CARD',
          field: null,
          value: null,
          target: { kind: 'fixed', id: 'lab-1' },
        },
        {
          type: 'set_field',
          subject: 'EVENT_CARD',
          field: 'prazo',
          value: '3',
          target: null,
        },
      ],
    });

    expect(definitionOf(draftOf(definition))).toEqual(definition);
  });

  it('manda a condição sem espaços a mais e ausente quando vazia', () => {
    const draft = { ...draftOf(fakeDefinition()), condition: '   ' };

    expect(definitionOf(draft).condition).toBeNull();
    expect(definitionOf({ ...draft, condition: '  x > 1  ' }).condition).toBe(
      'x > 1',
    );
  });

  it('tira o nome das bordas e monta o gatilho de evento versão 1', () => {
    const definition = definitionOf({
      ...draftOf(fakeDefinition()),
      name: '  Mover  ',
      eventType: 'run.closed',
    });

    expect(definition.name).toBe('Mover');
    expect(definition.trigger).toEqual({
      kind: 'event',
      type: 'run.closed',
      version: 1,
      intervalSeconds: null,
      sourceColumnId: null,
    });
  });

  it('manda o alvo fixo com id e o alvo sem id como nulo', () => {
    const fixed: ActionDraft = {
      ...emptyAction('move_card'),
      targetKind: 'fixed',
      targetId: 'col-2',
    };
    const done: ActionDraft = {
      ...emptyAction('move_card'),
      targetKind: 'done',
      targetId: 'ignorado',
    };

    const [fixedAction, doneAction] = definitionOf({
      ...emptyDraft(),
      actions: [fixed, done],
    }).actions;

    expect(fixedAction?.target).toEqual({ kind: 'fixed', id: 'col-2' });
    expect(doneAction?.target).toEqual({ kind: 'done', id: null });
  });

  it('não manda alvo para alterar campo e manda a chave do vínculo para iniciar processo', () => {
    const field: ActionDraft = {
      ...emptyAction('set_field'),
      field: 'prazo',
      value: '3',
    };
    const process: ActionDraft = {
      ...emptyAction('start_process'),
      type: 'start_process',
      value: 'contrato',
    };

    const [fieldAction, processAction] = definitionOf({
      ...emptyDraft(),
      actions: [field, process],
    }).actions;

    expect(fieldAction).toEqual({
      type: 'set_field',
      subject: 'EVENT_CARD',
      field: 'prazo',
      value: '3',
      target: null,
    });
    expect(processAction).toEqual({
      type: 'start_process',
      subject: null,
      field: null,
      value: 'contrato',
      target: null,
    });
  });

  it('lê o gatilho gravado sem evento como o evento padrão da tela', () => {
    const draft = draftOf(
      fakeAutomation({
        trigger: {
          kind: 'schedule',
          type: null,
          version: null,
          intervalSeconds: 60,
          sourceColumnId: 'c-todo',
        },
      }),
    );

    expect(draft.eventType).toBe('card.moved');
  });

  it('lê a condição e o nome de uma definição sem condição', () => {
    const draft = draftOf(fakeDefinition({ condition: null }));

    expect(draft.condition).toBe('');
  });

  it('lê campo e valor vazios como texto vazio', () => {
    const draft = draftOf(
      fakeDefinition({
        actions: [
          {
            type: 'set_field',
            subject: null,
            field: null,
            value: null,
            target: null,
          },
        ],
      }),
    );

    expect(draft.actions[0]).toMatchObject({
      field: '',
      value: '',
      subject: 'EVENT_CARD',
      targetKind: '',
    });
  });
});

describe('TARGET_KINDS_BY_ACTION', () => {
  it('não oferece alvo para o campo nem para o processo', () => {
    expect(TARGET_KINDS_BY_ACTION.set_field).toEqual([]);
    expect(TARGET_KINDS_BY_ACTION.start_process).toEqual([]);
  });
});

describe('agenda no gatilho', () => {
  it('converte o intervalo digitado na unidade escolhida, em segundos', () => {
    expect(intervalSecondsOf('5', 'minutes')).toBe(300);
    expect(intervalSecondsOf('2', 'hours')).toBe(7200);
    expect(intervalSecondsOf('31', 'days')).toBe(2678400);
  });

  it('recusa o intervalo que não é um inteiro positivo', () => {
    expect(intervalSecondsOf('', 'minutes')).toBeNull();
    expect(intervalSecondsOf('0', 'minutes')).toBeNull();
    expect(intervalSecondsOf('1,5', 'hours')).toBeNull();
  });

  it('manda o gatilho de agenda com o intervalo e a coluna de origem', () => {
    const definition = definitionOf({
      ...emptyDraft(),
      name: 'Varredura',
      triggerKind: 'schedule',
      intervalValue: '15',
      intervalUnit: 'minutes',
      sourceColumnId: 'c-todo',
    });

    expect(definition.trigger).toEqual({
      kind: 'schedule',
      type: null,
      version: null,
      intervalSeconds: 900,
      sourceColumnId: 'c-todo',
    });
  });

  it('manda o intervalo vazio e a coluna ausente como nulo, para o serviço recusar', () => {
    const definition = definitionOf({
      ...emptyDraft(),
      triggerKind: 'schedule',
      intervalValue: '',
      sourceColumnId: '',
    });

    expect(definition.trigger.intervalSeconds).toBeNull();
    expect(definition.trigger.sourceColumnId).toBeNull();
  });

  it('lê a agenda gravada na unidade mais alta que a divide', () => {
    const draft = draftOf(
      fakeAutomation({
        trigger: {
          kind: 'schedule',
          type: null,
          version: null,
          intervalSeconds: 86400,
          sourceColumnId: 'c-todo',
        },
      }),
    );

    expect(draft.triggerKind).toBe('schedule');
    expect(draft.intervalValue).toBe('1');
    expect(draft.intervalUnit).toBe('days');
    expect(draft.sourceColumnId).toBe('c-todo');
  });

  it('lê o intervalo que não é múltiplo de hora em minutos', () => {
    const draft = draftOf(
      fakeAutomation({
        trigger: {
          kind: 'schedule',
          type: null,
          version: null,
          intervalSeconds: 90,
          sourceColumnId: null,
        },
      }),
    );

    expect(draft.intervalValue).toBe('1.5');
    expect(draft.intervalUnit).toBe('minutes');
  });
});
