import { screen, within } from '@testing-library/react';

import { readyChoices } from '../activity-choices-test-kit';
import type { BlockData } from '../model/blocks';
import {
  HTTP_ID,
  openBlockFields,
  operationSelect,
} from './block-operation-test-kit';

const described = (description: string) =>
  screen.getByRole('combobox', { name: 'Operação do serviço', description });
const groups = () =>
  within(operationSelect())
    .getAllByRole('group')
    .map((group) => group.getAttribute('label'));

const DECLARED = ['Estoque', 'Cobrança'];

describe('BlockOperationField: o que cada bloco oferece', () => {
  it.each<[string, string, Partial<BlockData>, readonly string[]]>([
    [
      'na automatizada, as declaradas e as do catálogo',
      'automated-task',
      {},
      [...DECLARED, 'Atividades do catálogo'],
    ],
    [
      'no envio com mensagem, também a da plataforma',
      'send-message',
      { messageRef: 'm-pedido' },
      [...DECLARED, 'Atividades do catálogo', 'Mensagens da plataforma'],
    ],
    [
      'no recebimento, as declaradas e a da plataforma',
      'receive-task',
      { messageRef: 'm-pedido' },
      [...DECLARED, 'Mensagens da plataforma'],
    ],
    [
      'no recebimento sem mensagem, só as declaradas',
      'receive-task',
      {},
      DECLARED,
    ],
  ])('%s', (_name, type, data, expected) => {
    openBlockFields({ type, data });

    expect(groups()).toEqual(expected);
  });

  it('no envio, o catálogo só tem as atividades de mensagem', () => {
    openBlockFields({ type: 'send-message' });

    const catalog = within(operationSelect()).getByRole('group', {
      name: 'Atividades do catálogo',
    });
    expect(within(catalog).getAllByRole('option')).toHaveLength(1);
    expect(
      within(catalog).getByRole('option', { name: 'Enviar e-mail (versão 1)' }),
    ).toBeTruthy();
  });

  it('não aparece no bloco que não chama operação', () => {
    openBlockFields({ type: 'task' });

    expect(
      screen.queryByRole('combobox', { name: 'Operação do serviço' }),
    ).toBeNull();
  });
});

describe('BlockOperationField: qual vale', () => {
  it.each<[string, string, Partial<BlockData>, string]>([
    [
      'a da atividade',
      'automated-task',
      { activityType: HTTP_ID },
      'Sem escolha, vale "Requisição HTTP (versão 2)", de "Atividades do catálogo".',
    ],
    [
      'a da mensagem',
      'send-message',
      { messageRef: 'm-aviso' },
      'Sem escolha, vale "aviso", de "Mensagens da plataforma".',
    ],
    [
      'a da mensagem no recebimento',
      'receive-task',
      { messageRef: 'm-aviso' },
      'Sem escolha, vale "aviso", de "Mensagens da plataforma".',
    ],
    [
      'a que virá da atividade',
      'automated-task',
      {},
      'Sem escolha, vale a operação da atividade do bloco.',
    ],
    [
      'a que virá da mensagem ou da atividade',
      'send-message',
      {},
      'Sem escolha, vale a operação da mensagem ou a da atividade do bloco.',
    ],
    [
      'a que virá da mensagem',
      'receive-task',
      {},
      'Sem escolha, vale a operação da plataforma para a mensagem.',
    ],
  ])('sem escolha, diz %s', (_name, type, data, text) => {
    openBlockFields({ type, data });

    expect(operationSelect().value).toBe('');
    expect(described(text)).toBeTruthy();
  });

  it('com escolha, deixa de dizer a embutida e explica quem chama o serviço', () => {
    openBlockFields({
      type: 'automated-task',
      data: { activityType: HTTP_ID, operationRef: 'o-reservar' },
    });

    expect(operationSelect().selectedOptions[0]?.text).toBe('Reservar itens');
    expect(screen.queryByText(/Sem escolha, vale/)).toBeNull();
    expect(
      screen.getByText('A atividade do bloco é quem chama o serviço.'),
    ).toBeTruthy();
  });

  it('mantém à vista a operação que não existe, com o problema dela', () => {
    const message = 'Pedido: a operação escolhida não existe.';
    openBlockFields({
      type: 'automated-task',
      data: { operationRef: 'o-sumiu' },
      issues: [
        {
          key: 'unknown-operation:n',
          severity: 'error',
          nodeId: 'n',
          message,
        },
      ],
    });

    expect(operationSelect().selectedOptions[0]?.text).toBe(
      'Operação que não existe',
    );
    expect(operationSelect().getAttribute('aria-invalid')).toBe('true');
    expect(described(message)).toBeTruthy();
  });

  it('enquanto o catálogo não chega, mostra a atividade escolhida pelo id', () => {
    openBlockFields({
      type: 'automated-task',
      data: { activityType: HTTP_ID, operationRef: HTTP_ID },
      choices: { ...readyChoices(), activities: { kind: 'loading' } },
    });

    expect(groups()).toEqual(DECLARED);
    expect(operationSelect().selectedOptions[0]?.text).toBe(
      `"${HTTP_ID}", de "Atividades do catálogo"`,
    );
  });
});
