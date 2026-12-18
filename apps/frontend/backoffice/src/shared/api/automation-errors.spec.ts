import { describe, expect, it } from 'vitest';

import type { ApiError } from './api-result';
import { automationFieldMessages } from './automation-errors';

describe('automationFieldMessages', () => {
  it('põe o motivo de cada campo recusado pelo nome que o board deu', () => {
    const error: ApiError = {
      kind: 'invalid',
      message: 'O servidor recusou os dados enviados.',
      status: 422,
      problem: {
        type: 'automation_invalid',
        title: 'automation_invalid',
        status: 422,
        fields: [
          { name: 'condition', message: 'A condição não compila: sintaxe ' },
          {
            name: 'actions[1].target',
            message: 'Escolha a coluna de destino.',
          },
        ],
      },
    };

    expect(automationFieldMessages(error)).toEqual({
      condition: 'A condição não compila: sintaxe',
      'actions[1].target': 'Escolha a coluna de destino.',
    });
  });

  it('devolve nenhum campo quando o erro não traz fields', () => {
    expect(
      automationFieldMessages({
        kind: 'conflict',
        message: 'Mudou.',
        status: 412,
      }),
    ).toEqual({});
  });
});
