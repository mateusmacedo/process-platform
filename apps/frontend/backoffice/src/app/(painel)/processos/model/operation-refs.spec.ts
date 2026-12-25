import {
  chosenOperation,
  messageOperation,
  operationAfterMessage,
  operationMessage,
  operationOrigin,
} from './operation-refs';

describe('operationOrigin', () => {
  it.each([
    ['http.request.v1', 'catalog'],
    ['email.send.v12', 'catalog'],
    ['platform.message.m-pedido.v1', 'platform'],
    ['platform.message..v1', 'catalog'],
    ['platform.message.m-pedido.v2', 'catalog'],
    ['o-reservar', 'declared'],
    ['reservar.v0', 'declared'],
    ['reservar itens.v1', 'declared'],
  ])('diz que %s é de %s', (ref, origin) => {
    expect(operationOrigin(ref)).toBe(origin);
  });
});

describe('operação da plataforma', () => {
  it('leva o id da mensagem, de ida e de volta', () => {
    const ref = messageOperation('pedido.recebido.v1');

    expect(ref).toBe('platform.message.pedido.recebido.v1.v1');
    expect(operationMessage(ref)).toBe('pedido.recebido.v1');
    expect(operationMessage('http.request.v1')).toBeUndefined();
  });

  it('acompanha a mensagem que a troca escolhe, e sai com ela', () => {
    const operationRef = messageOperation('m-pedido');

    expect(operationAfterMessage({ operationRef, messageRef: 'm-aviso' })).toBe(
      messageOperation('m-aviso'),
    );
    expect(
      operationAfterMessage({ operationRef, messageRef: undefined }),
    ).toBeUndefined();
  });

  it('deixa a operação declarada e a do catálogo como estão', () => {
    for (const operationRef of ['o-reservar', 'http.request.v1', undefined]) {
      expect(
        operationAfterMessage({ operationRef, messageRef: 'm-aviso' }),
      ).toBe(operationRef);
    }
  });
});

describe('chosenOperation', () => {
  it('trata a operação em branco como nenhuma escolha', () => {
    expect(chosenOperation({ operationRef: 'o-1' })).toBe('o-1');
    expect(chosenOperation({ operationRef: ' ' })).toBeUndefined();
    expect(chosenOperation({})).toBeUndefined();
  });
});
