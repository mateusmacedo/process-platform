import type { BlockData } from './blocks';
import type { MessageEventDefinition } from './declarations';
import { SERVICE_DECLARATIONS } from './declarations-test-kit';
import {
  catalogOperationChange,
  chooseDefinitionOperation,
  operationChange,
  withMessageOperation,
} from './operation-choice';
import { messageOperation } from './operation-refs';

const REASON = { id: 'i-1', key: 'motivo', expression: '"falta"' };
const URL = { id: 'i-2', key: 'url', expression: '"https://x"' };
const HTTP = 'http.request.v1';

interface ChangeParams {
  readonly type: string;
  readonly data?: Partial<BlockData>;
  readonly operationRef: string | undefined;
}

const change = ({ type, data, operationRef }: ChangeParams) =>
  operationChange({
    node: { type, data: { label: 'Bloco', ...data } },
    operationRef,
    declarations: SERVICE_DECLARATIONS,
  });

describe('operationChange', () => {
  it('na tarefa automatizada, só a operação muda', () => {
    const data = { activityType: HTTP };

    expect(
      change({ type: 'automated-task', data, operationRef: 'o-reservar' }),
    ).toEqual({ operationRef: 'o-reservar' });
    expect(
      change({
        type: 'automated-task',
        data: { ...data, operationRef: 'o-reservar' },
        operationRef: undefined,
      }),
    ).toEqual({ operationRef: undefined });
  });

  it('no envio, a declarada traz a mensagem que ela recebe e deixa a atividade', () => {
    expect(
      change({
        type: 'send-message',
        data: { activityType: HTTP, messageRef: 'm-aviso' },
        operationRef: 'o-reservar',
      }),
    ).toEqual({ operationRef: 'o-reservar', messageRef: 'm-pedido' });
  });

  it('no envio, deixar a declarada devolve a mensagem à plataforma, sem a atividade', () => {
    expect(
      change({
        type: 'send-message',
        data: {
          activityType: HTTP,
          connectionId: 'c-1',
          messageRef: 'm-pedido',
          operationRef: 'o-reservar',
          inputMappings: [REASON, URL],
        },
        operationRef: undefined,
      }),
    ).toEqual({
      operationRef: undefined,
      activityType: undefined,
      connectionId: undefined,
      inputMappings: [REASON],
    });
  });

  it('no envio que a plataforma já publica, escolher a operação dela não toca na carga', () => {
    const operationRef = messageOperation('m-pedido');

    expect(
      change({
        type: 'send-message',
        data: { messageRef: 'm-pedido', inputMappings: [REASON] },
        operationRef,
      }),
    ).toEqual({ operationRef });
  });

  it('no recebimento, a que só recebe traz a mensagem, e a que também responde deixa a escolhida', () => {
    const data = { messageRef: 'm-reserva' };

    expect(
      change({ type: 'receive-task', data, operationRef: 'o-avisar' }),
    ).toEqual({ operationRef: 'o-avisar', messageRef: 'm-aviso' });
    expect(
      change({ type: 'receive-task', data, operationRef: 'o-reservar' }),
    ).toEqual({ operationRef: 'o-reservar', messageRef: 'm-reserva' });
  });

  it('com a operação que não existe, a mensagem fica', () => {
    expect(
      change({
        type: 'send-message',
        data: { messageRef: 'm-aviso' },
        operationRef: 'o-sumiu',
      }),
    ).toEqual({ operationRef: 'o-sumiu', messageRef: 'm-aviso' });
  });
});

describe('catalogOperationChange', () => {
  it('escolhe a atividade da operação e tira a mensagem, que ela não leva', () => {
    expect(
      catalogOperationChange({ activityType: HTTP, connectionId: undefined }),
    ).toEqual({
      activityType: HTTP,
      connectionId: undefined,
      operationRef: HTTP,
      messageRef: undefined,
    });
  });
});

describe('withMessageOperation', () => {
  const definition: MessageEventDefinition = {
    id: 'd-1',
    type: 'message',
    messageRef: 'm-reserva',
  };
  const choose = (operationRef: string | undefined, sends: boolean) =>
    withMessageOperation({
      definition,
      operationRef,
      sends,
      declarations: SERVICE_DECLARATIONS,
    });

  it('ao lançar, a mensagem é a de entrada da operação; ao capturar, a que já estava', () => {
    expect(choose('o-reservar', true).messageRef).toBe('m-pedido');
    expect(choose('o-reservar', false)).toEqual({
      ...definition,
      operationRef: 'o-reservar',
    });
  });

  it('sem escolha, não grava o membro', () => {
    expect(choose(undefined, false)).toEqual(definition);
  });

  it('numa definição que ainda não tem mensagem, a operação sem escolha não cria nenhuma', () => {
    const empty: MessageEventDefinition = { id: 'd-1', type: 'message' };

    expect(
      withMessageOperation({
        definition: empty,
        operationRef: undefined,
        sends: false,
        declarations: SERVICE_DECLARATIONS,
      }),
    ).toEqual(empty);
  });
});

describe('chooseDefinitionOperation', () => {
  it('muda só a definição de mensagem escolhida no evento', () => {
    const patch = chooseDefinitionOperation({
      data: {
        eventDefinitions: [
          { id: 'd-1', type: 'message' },
          { id: 'd-2', type: 'signal', signalRef: 's-1' },
        ],
      },
      declarations: SERVICE_DECLARATIONS,
      definitionId: 'd-1',
      operationRef: 'o-avisar',
      role: 'catch',
    });

    expect(patch.eventDefinitions).toEqual([
      {
        id: 'd-1',
        type: 'message',
        messageRef: 'm-aviso',
        operationRef: 'o-avisar',
      },
      { id: 'd-2', type: 'signal', signalRef: 's-1' },
    ]);
  });
});
