import type { BlockData } from './blocks';
import { EVENT_DECLARATIONS } from './declarations-test-kit';
import {
  messageChange,
  sendsMessage,
  sentByPlatform,
  withoutInput,
} from './message-tasks';
import { messageOperation } from './operation-refs';
import { STRUCTURED_DECLARATIONS } from './structured-payload-test-kit';

const REASON = { id: 'i-1', key: 'motivo', expression: '"falta"' };
const OLD = { id: 'i-2', key: 'antigo', expression: '1' };

const change = (data: Partial<BlockData>, messageRef?: string) =>
  messageChange({
    node: { type: 'send-message', data: { label: 'Enviar', ...data } },
    messageRef,
    declarations: EVENT_DECLARATIONS,
  });

describe('sendsMessage', () => {
  it.each<[string, string | undefined, boolean]>([
    ['send-message', 'm-pedido', true],
    ['send-message', undefined, false],
    ['receive-task', 'm-pedido', false],
  ])('em %s com a mensagem %s, dá %s', (type, messageRef, expected) => {
    expect(sendsMessage({ type, data: { label: 'A', messageRef } })).toBe(
      expected,
    );
  });
});

describe('sentByPlatform', () => {
  it.each<[string, Partial<BlockData>, boolean]>([
    ['sem operação', { messageRef: 'm-pedido' }, true],
    [
      'com a da plataforma',
      { messageRef: 'm-pedido', operationRef: messageOperation('m-pedido') },
      true,
    ],
    ['com a declarada', { messageRef: 'm-pedido', operationRef: 'o-1' }, false],
    [
      'com a do catálogo',
      { messageRef: 'm-pedido', operationRef: 'email.send.v1' },
      false,
    ],
    ['sem mensagem', { operationRef: messageOperation('m-pedido') }, false],
  ])('%s, dá %s', (_name, data, expected) => {
    const node = { type: 'send-message', data: { label: 'A', ...data } };

    expect(sentByPlatform(node)).toBe(expected);
  });
});

describe('messageChange', () => {
  it('com a operação declarada, só a mensagem muda: a atividade segue chamando o serviço', () => {
    expect(
      change(
        {
          operationRef: 'o-1',
          activityType: 'email.send.v1',
          inputMappings: [OLD],
        },
        'm-pedido',
      ),
    ).toEqual({ messageRef: 'm-pedido' });
  });

  it('a operação da plataforma acompanha a mensagem, e a do catálogo sai com a atividade', () => {
    expect(
      change({ operationRef: messageOperation('m-antiga') }, 'm-pedido')
        .operationRef,
    ).toBe(messageOperation('m-pedido'));
    expect(
      change({ operationRef: messageOperation('m-antiga') }).operationRef,
    ).toBeUndefined();
    expect(
      change(
        { operationRef: 'email.send.v1', activityType: 'email.send.v1' },
        'm-pedido',
      ),
    ).toMatchObject({ operationRef: undefined, activityType: undefined });
  });

  it('troca a atividade pela mensagem e fica só com as expressões que servem a ela', () => {
    expect(
      change(
        {
          activityType: 'email.send.v1',
          connectionId: 'c-1',
          inputMappings: [REASON, OLD],
        },
        'm-pedido',
      ),
    ).toEqual({
      messageRef: 'm-pedido',
      activityType: undefined,
      connectionId: undefined,
      inputMappings: [REASON],
    });
  });

  it('fica com as expressões do objeto e da lista que a mensagem também tem', () => {
    const customer = {
      id: 'i-3',
      key: 'cliente',
      expression: "{'nome': etapas.pedido.nome}",
    };
    const items = {
      id: 'i-4',
      key: 'itens',
      expression: 'etapas.pedido.itens',
    };

    const patch = messageChange({
      node: {
        type: 'send-message',
        data: { label: 'Enviar', inputMappings: [customer, items, OLD] },
      },
      messageRef: 'm-pedido',
      declarations: STRUCTURED_DECLARATIONS,
    });

    expect(patch.inputMappings).toEqual([customer, items]);
  });

  it('tira todas as expressões quando nenhuma serve à mensagem', () => {
    expect(change({ inputMappings: [OLD] }, 'm-pedido')).toMatchObject({
      messageRef: 'm-pedido',
      inputMappings: undefined,
    });
    expect(change({ inputMappings: [REASON] }, 'sumiu')).toMatchObject({
      inputMappings: undefined,
    });
  });

  it('sem mensagem, tira as expressões dela e mantém as da atividade', () => {
    expect(change({ messageRef: 'm-pedido', inputMappings: [REASON] })).toEqual(
      { messageRef: undefined, inputMappings: undefined },
    );
    expect(
      change({ activityType: 'email.send.v1', inputMappings: [OLD] }),
    ).toEqual({ messageRef: undefined, inputMappings: [OLD] });
  });
});

describe('withoutInput', () => {
  it('tira a expressão e o campo inteiro quando ela é a última', () => {
    const data = { label: 'Enviar', inputMappings: [REASON, OLD] };

    expect(withoutInput(data, 'i-2')).toEqual({ inputMappings: [REASON] });
    expect(
      withoutInput({ ...data, inputMappings: [OLD] }, 'i-2').inputMappings,
    ).toBeUndefined();
  });
});
