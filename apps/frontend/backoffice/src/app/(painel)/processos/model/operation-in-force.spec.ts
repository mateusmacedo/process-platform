import type { BlockData } from './blocks';
import {
  definitionOperation,
  hasOperationOf,
  operationInForce,
} from './operation-in-force';
import { messageOperation } from './operation-refs';

const node = (type: string, data: Partial<BlockData> = {}) => ({
  type,
  data: { label: 'Bloco', ...data },
});

const HTTP = 'http.request.v1';
const ORDER = messageOperation('m-pedido');

describe('operationInForce', () => {
  it.each<[string, string, Partial<BlockData>, string | undefined, boolean]>([
    [
      'a escolhida',
      'automated-task',
      { operationRef: 'o-1', activityType: HTTP },
      'o-1',
      true,
    ],
    ['a da atividade', 'automated-task', { activityType: HTTP }, HTTP, false],
    [
      'a da atividade, sem mensagem na automatizada',
      'automated-task',
      { activityType: HTTP, messageRef: 'm-pedido' },
      HTTP,
      false,
    ],
    [
      'a da plataforma no envio',
      'send-message',
      { messageRef: 'm-pedido', activityType: HTTP },
      ORDER,
      false,
    ],
    [
      'a da atividade no envio sem mensagem',
      'send-message',
      { activityType: HTTP },
      HTTP,
      false,
    ],
    [
      'a da plataforma no recebimento',
      'receive-task',
      { messageRef: 'm-pedido', operationRef: ' ' },
      ORDER,
      false,
    ],
  ])('vale %s', (_name, type, data, operationRef, chosen) => {
    expect(operationInForce(node(type, data))).toEqual({
      operationRef,
      chosen,
    });
  });

  it.each<[string, Partial<BlockData>]>([
    ['automated-task', {}],
    ['automated-task', { activityType: ' ' }],
    ['receive-task', { messageRef: '' }],
    ['receive-task', { activityType: HTTP }],
    ['task', { operationRef: 'o-1', messageRef: 'm-pedido' }],
  ])('em %s com %o, nenhuma vale', (type, data) => {
    expect(operationInForce(node(type, data))).toBeUndefined();
  });
});

describe('hasOperationOf', () => {
  it('compara a origem só da operação escolhida', () => {
    const declared = node('send-message', { operationRef: 'o-1' });
    const embedded = node('send-message', { activityType: HTTP });

    expect(hasOperationOf({ node: declared, origin: 'declared' })).toBe(true);
    expect(hasOperationOf({ node: declared, origin: 'catalog' })).toBe(false);
    expect(hasOperationOf({ node: embedded, origin: 'catalog' })).toBe(false);
  });
});

describe('definitionOperation', () => {
  const definition = { id: 'd-1', type: 'message' } as const;

  it('é a escolhida, a da plataforma para a mensagem ou nenhuma', () => {
    expect(
      definitionOperation({
        ...definition,
        messageRef: 'm-pedido',
        operationRef: 'o-1',
      }),
    ).toEqual({ operationRef: 'o-1', chosen: true });
    expect(
      definitionOperation({ ...definition, messageRef: 'm-pedido' }),
    ).toEqual({ operationRef: ORDER, chosen: false });
    expect(definitionOperation(definition)).toBeUndefined();
  });
});
