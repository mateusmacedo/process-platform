import { EMPTY_DECLARATIONS } from './declarations';
import { SERVICE_DECLARATIONS } from './declarations-test-kit';
import { offeredOperations, operationLabel } from './offered-operations';
import { messageOperation } from './operation-refs';

const HTTP = { id: 'http.request.v1', name: 'Requisição HTTP (versão 1)' };

describe('offeredOperations', () => {
  it('agrupa as declaradas, a do catálogo e a da mensagem', () => {
    expect(
      offeredOperations({
        declarations: SERVICE_DECLARATIONS,
        catalog: [HTTP],
        messageRef: 'm-aviso',
      }),
    ).toEqual([
      {
        id: 'i-estoque',
        name: 'Estoque',
        operations: [
          { id: 'o-reservar', name: 'Reservar itens' },
          { id: 'o-avisar', name: 'Avisar o depósito' },
        ],
      },
      {
        id: 'i-cobranca',
        name: 'Cobrança',
        operations: [{ id: 'o-cobrar', name: 'Cobrar o pedido' }],
      },
      { id: 'catalog', name: 'Atividades do catálogo', operations: [HTTP] },
      {
        id: 'platform',
        name: 'Mensagens da plataforma',
        operations: [{ id: messageOperation('m-aviso'), name: 'aviso' }],
      },
    ]);
  });

  it('deixa de fora a interface sem operação, o catálogo e a mensagem que não valem', () => {
    const declarations = {
      ...EMPTY_DECLARATIONS,
      interfaces: [{ id: 'i-1', name: 'Vazia', operations: [] }],
    };

    expect(offeredOperations({ declarations })).toEqual([]);
    expect(offeredOperations({ declarations, messageRef: 'sumiu' })).toEqual(
      [],
    );
  });
});

describe('operationLabel', () => {
  const label = (operationRef: string) =>
    operationLabel({
      operationRef,
      declarations: {
        ...SERVICE_DECLARATIONS,
        messages: [
          ...SERVICE_DECLARATIONS.messages,
          { id: 'm-sem-nome', name: '' },
        ],
      },
      activityName: (id) => (id === HTTP.id ? HTTP.name : undefined),
    });

  it.each<[string, string | undefined]>([
    ['o-reservar', '"Reservar itens", de "Estoque"'],
    [HTTP.id, '"Requisição HTTP (versão 1)", de "Atividades do catálogo"'],
    ['soap.call.v1', '"soap.call.v1", de "Atividades do catálogo"'],
    [messageOperation('m-aviso'), '"aviso", de "Mensagens da plataforma"'],
    ['o-sumiu', undefined],
    [messageOperation('sumiu'), undefined],
  ])('chama %s de %s', (operationRef, expected) => {
    expect(label(operationRef)).toBe(expected);
  });

  it('usa o texto de mensagem sem nome e o id da operação sem nome', () => {
    expect(label(messageOperation('m-sem-nome'))).toMatch(
      /sem nome.*Mensagens da plataforma/i,
    );
    expect(
      operationLabel({
        operationRef: 'o-1',
        declarations: {
          ...EMPTY_DECLARATIONS,
          interfaces: [
            {
              id: 'i-1',
              name: '',
              operations: [
                { id: 'o-1', name: ' ', inMessageRef: '', errorRefs: [] },
              ],
            },
          ],
        },
      }),
    ).toBe('"o-1", de "i-1"');
  });
});
