import { describe, expect, it } from 'vitest';

import { fakeAutomation, fakeDefinition } from './automation-api-fake';
import {
  toAutomation,
  toAutomations,
  toRunResult,
  toTemplates,
} from './automation-contract';

const RESPONSE = {
  ...fakeAutomation(),
  condition: 'entrada.cartao.pai != ""',
};

describe('toAutomation', () => {
  it('lê a automação do corpo do serviço com a condição e as ações', () => {
    const automation = toAutomation(RESPONSE);

    expect(automation?.id).toBe('aut-1');
    expect(automation?.condition).toBe('entrada.cartao.pai != ""');
    expect(automation?.actions[0]?.target).toEqual({ kind: 'done', id: null });
  });

  it('aceita a condição ausente e as ações sem alvo como nulas', () => {
    const automation = toAutomation({
      ...RESPONSE,
      condition: undefined,
      actions: [{ type: 'set_field', field: 'prazo', value: '3' }],
    });

    expect(automation?.condition).toBeNull();
    expect(automation?.actions[0]).toEqual({
      type: 'set_field',
      subject: null,
      field: 'prazo',
      value: '3',
      target: null,
    });
  });

  it('recusa um corpo que não é objeto', () => {
    expect(toAutomation('texto')).toBeNull();
  });

  it('recusa uma automação sem id ou sem quadro', () => {
    expect(toAutomation({ ...RESPONSE, id: 7 })).toBeNull();
    expect(toAutomation({ ...RESPONSE, boardId: undefined })).toBeNull();
  });

  it('recusa uma definição sem nome, sem o ligado ou sem gatilho', () => {
    expect(toAutomation({ ...RESPONSE, name: 3 })).toBeNull();
    expect(toAutomation({ ...RESPONSE, enabled: 'sim' })).toBeNull();
    expect(toAutomation({ ...RESPONSE, trigger: null })).toBeNull();
  });

  it('recusa uma ação que não é objeto, sem tipo ou com alvo fora da forma', () => {
    expect(toAutomation({ ...RESPONSE, actions: 'x' })).toBeNull();
    expect(toAutomation({ ...RESPONSE, actions: [null] })).toBeNull();
    expect(
      toAutomation({ ...RESPONSE, actions: [{ subject: 'EVENT_CARD' }] }),
    ).toBeNull();
    expect(
      toAutomation({
        ...RESPONSE,
        actions: [{ type: 'move_card', target: 'coluna' }],
      }),
    ).toBeNull();
  });
});

describe('toAutomations', () => {
  it('lê a lista do quadro', () => {
    expect(toAutomations({ items: [RESPONSE] })).toHaveLength(1);
  });

  it('recusa o corpo sem a lista ou com um item fora da forma', () => {
    expect(toAutomations({ items: 'x' })).toBeNull();
    expect(toAutomations({ items: [{ id: 'x' }] })).toBeNull();
    expect(toAutomations(null)).toBeNull();
  });
});

describe('toTemplates', () => {
  const template = {
    key: 'parentFollowsChildren',
    name: 'Pai acompanha os filhos',
    description: 'Move o pai.',
    definition: fakeDefinition(),
  };

  it('lê os modelos com a definição de cada um', () => {
    expect(toTemplates({ items: [template] })?.[0]?.definition.name).toBe(
      'Mover ao concluir',
    );
  });

  it('recusa um modelo sem chave, sem nome, sem descrição ou sem definição válida', () => {
    expect(toTemplates({ items: [{ ...template, key: 1 }] })).toBeNull();
    expect(toTemplates({ items: [{ ...template, name: 1 }] })).toBeNull();
    expect(
      toTemplates({ items: [{ ...template, description: 1 }] }),
    ).toBeNull();
    expect(
      toTemplates({ items: [{ ...template, definition: 'x' }] }),
    ).toBeNull();
    expect(toTemplates({ items: [null] })).toBeNull();
    expect(toTemplates({ items: 'x' })).toBeNull();
  });
});

describe('toRunResult', () => {
  it('lê o resultado do teste com o plano e o motivo', () => {
    const result = toRunResult({
      wouldRun: false,
      reason: 'A automação está desligada.',
      plan: [{ index: 0, kind: 'move_card' }],
    });

    expect(result).toEqual({
      wouldRun: false,
      reason: 'A automação está desligada.',
      plan: [{ index: 0, kind: 'move_card' }],
    });
  });

  it('recusa um resultado sem o indicador, sem plano ou com um passo fora da forma', () => {
    expect(toRunResult({ wouldRun: 'sim', plan: [] })).toBeNull();
    expect(toRunResult({ wouldRun: true })).toBeNull();
    expect(
      toRunResult({ wouldRun: true, plan: [{ index: '0', kind: 'x' }] }),
    ).toBeNull();
    expect(toRunResult({ wouldRun: true, plan: [null] })).toBeNull();
    expect(toRunResult('x')).toBeNull();
  });
});
