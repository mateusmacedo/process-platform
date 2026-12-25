import type { BlockData } from './blocks';
import { EVENT_DECLARATIONS } from './declarations-test-kit';
import { messageChange, sendsMessage, withoutInput } from './message-tasks';

const REASON = { id: 'i-1', key: 'motivo', expression: '"falta"' };
const OLD = { id: 'i-2', key: 'antigo', expression: '1' };

const change = (data: Partial<BlockData>, messageRef?: string) =>
  messageChange({
    data: { label: 'Enviar', ...data },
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

describe('messageChange', () => {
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
