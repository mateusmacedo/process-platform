import { fireEvent, screen } from '@testing-library/react';

import { MISSING_OPERATION_ACTIVITY } from '../activity-problems';
import { messageOperation } from '../model/operation-refs';
import {
  EMAIL_ID,
  HTTP_ID,
  openBlockFields,
  operationSelect,
} from './block-operation-test-kit';
import type { PanelCommandsMock } from './panel-commands-test-kit';

interface PickParams {
  readonly field: string;
  readonly value: string;
}

const pick = ({ field, value }: PickParams) =>
  fireEvent.change(screen.getByRole('combobox', { name: field }), {
    target: { value },
  });
const choose = (value: string) => pick({ field: 'Operação do serviço', value });
const field = (name: string) =>
  screen.queryByRole<HTMLSelectElement>('combobox', { name });
const messageData = () =>
  screen.queryByRole('group', { name: 'Dados da mensagem' });
const lastPatch = (commands: PanelCommandsMock) =>
  commands.updateBlock.mock.calls.at(-1)?.[0].patch;

describe('BlockOperationField: escolher', () => {
  it('a do catálogo escolhe também a atividade, e tira a conexão que não serve', () => {
    const commands = openBlockFields({
      type: 'automated-task',
      data: { activityType: EMAIL_ID, connectionId: 'c-mail' },
    });

    choose(HTTP_ID);

    expect(lastPatch(commands)).toMatchObject({
      operationRef: HTTP_ID,
      activityType: HTTP_ID,
      connectionId: undefined,
    });
    expect(field('Atividade')?.value).toBe(HTTP_ID);
  });

  it('trocar a atividade troca a operação do catálogo escolhida', () => {
    openBlockFields({
      type: 'automated-task',
      data: { activityType: EMAIL_ID, operationRef: EMAIL_ID },
    });

    pick({ field: 'Atividade', value: HTTP_ID });

    expect(operationSelect().value).toBe(HTTP_ID);
  });

  it('trocar a mensagem leva junto a operação da plataforma', () => {
    openBlockFields({
      type: 'receive-task',
      data: {
        messageRef: 'm-pedido',
        operationRef: messageOperation('m-pedido'),
      },
    });

    pick({ field: 'Mensagem', value: 'm-aviso' });

    expect(operationSelect().value).toBe(messageOperation('m-aviso'));
  });
});

describe('BlockOperationField: escolher no envio de mensagem', () => {
  it('a do catálogo tira a mensagem, que ela não leva', () => {
    const commands = openBlockFields({
      type: 'send-message',
      data: { messageRef: 'm-pedido' },
    });

    choose(EMAIL_ID);

    expect(lastPatch(commands)).toMatchObject({
      operationRef: EMAIL_ID,
      activityType: EMAIL_ID,
      messageRef: undefined,
    });
  });

  it('a declarada traz a mensagem e devolve a atividade no lugar da carga', () => {
    openBlockFields({
      type: 'send-message',
      data: { messageRef: 'm-pedido' },
    });
    expect(field('Atividade')).toBeNull();
    expect(messageData()).toBeTruthy();

    choose('o-avisar');

    expect(field('Mensagem')?.value).toBe('m-aviso');
    expect(messageData()).toBeNull();
    expect(screen.getByText(MISSING_OPERATION_ACTIVITY)).toBeTruthy();
    expect(
      screen.getByText(
        'A atividade do bloco é quem chama o serviço; a mensagem ainda preenche as chaves de correlação.',
      ),
    ).toBeTruthy();
  });

  it('com a declarada, aceita qualquer atividade e mostra a conexão dela', () => {
    openBlockFields({
      type: 'send-message',
      data: { messageRef: 'm-pedido', operationRef: 'o-reservar' },
    });

    pick({ field: 'Atividade', value: HTTP_ID });

    expect(field('Conexão')).not.toBeNull();
    expect(screen.queryByText('Ficar só com a mensagem')).toBeNull();
    expect(screen.queryByText(MISSING_OPERATION_ACTIVITY)).toBeNull();
  });

  it('desfazer a escolha devolve a mensagem à plataforma', () => {
    openBlockFields({
      type: 'send-message',
      data: {
        messageRef: 'm-pedido',
        operationRef: 'o-reservar',
        activityType: HTTP_ID,
      },
    });

    choose('');

    expect(field('Atividade')).toBeNull();
    expect(
      screen.getByText(
        'Sem escolha, vale "pedido.recebido", de "Mensagens da plataforma".',
      ),
    ).toBeTruthy();
  });
});
