import {
  CORRELATION_DECLARATIONS,
  EVENT_DECLARATIONS,
  SAMPLE_DECLARATIONS,
  SERVICE_DECLARATIONS,
} from './declarations-test-kit';
import { readDeclarations } from './draft-declarations';
import type { Tally } from './draft-members';
import { PURCHASE_ITEM } from './item-structure-test-kit';

function read(value: unknown) {
  const tally: Tally = { count: 0 };
  return { declarations: readDeclarations(value, tally), tally };
}

describe('readDeclarations', () => {
  it('lê as definições sem ajuste, com a documentação e as extensões', () => {
    const value = {
      ...SAMPLE_DECLARATIONS,
      errors: [
        {
          ...SAMPLE_DECLARATIONS.errors[0],
          documentation: [{ text: 'Recusa', textFormat: 'text/plain' }],
          extensionElements: { origem: 'x' },
        },
      ],
    };

    const { declarations, tally } = read(value);

    expect(tally.count).toBe(0);
    expect(declarations).toEqual(value);
  });

  it('lê a estrutura com grupos e listas sem perder nenhum campo de dentro', () => {
    const value = { ...SAMPLE_DECLARATIONS, itemDefinitions: [PURCHASE_ITEM] };

    const { declarations, tally } = read(value);

    expect(tally.count).toBe(0);
    expect(declarations).toEqual(value);
  });

  it('lê a mensagem com a estrutura no itemRef e descarta a que não tem nome', () => {
    const { declarations, tally } = read({
      ...EVENT_DECLARATIONS,
      messages: [
        ...EVENT_DECLARATIONS.messages,
        { id: 'm-2', name: 'aviso', structureRef: 'pedido_invalido' },
        { id: 'm-3' },
      ],
    });

    expect(declarations?.messages).toEqual([
      { id: 'm-pedido', name: 'pedido.recebido', itemRef: 'pedido_invalido' },
      { id: 'm-2', name: 'aviso' },
    ]);
    expect(declarations?.eventDefinitions).toEqual(
      EVENT_DECLARATIONS.eventDefinitions,
    );
    expect(tally.count).toBe(1);
  });

  it('lê o prazo da mensagem, as propriedades e as chaves de correlação', () => {
    const value = {
      ...CORRELATION_DECLARATIONS,
      messages: [{ id: 'm-1', name: 'aviso', retention: 'PT24H' }],
    };

    const { declarations, tally } = read(value);

    expect(tally.count).toBe(0);
    expect(declarations).toEqual(value);
  });

  it('lê a propriedade e a chave só com o obrigatório, e a expressão sem id', () => {
    const documentation = [{ text: 'De onde sai o número.' }];
    const expression = {
      messageRef: 'm-1',
      messagePath: 'mensagem.numero',
      language: 'urn:process-platform:expression:cel',
      documentation,
    };
    const correlationProperties = [
      { id: 'p-1', retrievalExpressions: [expression] },
    ];
    const correlationKeys = [{ id: 'k-1', correlationPropertyRefs: ['p-1'] }];

    const { declarations, tally } = read({
      correlationProperties,
      correlationKeys,
    });

    expect(tally.count).toBe(0);
    expect(declarations?.correlationProperties).toEqual(correlationProperties);
    expect(declarations?.correlationKeys).toEqual(correlationKeys);
    expect(
      declarations?.correlationProperties[0].retrievalExpressions[0],
    ).not.toHaveProperty('id');
  });

  it('lê a assinatura só com o obrigatório, e o vínculo sem id', () => {
    const extensionElements = { 'x:origem': 'erp' };
    const correlationSubscriptions = [
      { id: 'a-1', correlationKeyRef: 'k-1', bindings: [] },
      {
        id: 'a-2',
        correlationKeyRef: 'k-2',
        extensionElements,
        bindings: [
          {
            correlationPropertyRef: 'p-1',
            dataPath: 'etapas.pedido.numero',
            language: 'urn:process-platform:expression:cel',
            documentation: [{ text: 'O número que o ERP devolve.' }],
          },
        ],
      },
    ];

    const { declarations, tally } = read({
      correlationSubscriptions: [
        { id: 'a-1', correlationKeyRef: 'k-1' },
        correlationSubscriptions[1],
      ],
    });

    expect(tally.count).toBe(0);
    expect(declarations?.correlationSubscriptions).toEqual(
      correlationSubscriptions,
    );
    expect(
      declarations?.correlationSubscriptions[1].bindings[0],
    ).not.toHaveProperty('id');
  });

  it('descarta e conta o que a assinatura traz fora do formato', () => {
    const { declarations, tally } = read({
      correlationSubscriptions: [
        'x',
        { correlationKeyRef: 'k-1' },
        { id: 'a-1' },
        {
          id: 'a-2',
          correlationKeyRef: 'k-1',
          bindings: [
            'x',
            { correlationPropertyRef: 'p-1' },
            { dataPath: 'etapas.a.b' },
          ],
        },
      ],
    });

    expect(declarations?.correlationSubscriptions).toEqual([
      { id: 'a-2', correlationKeyRef: 'k-1', bindings: [] },
    ]);
    expect(tally.count).toBe(6);
  });

  it('descarta e conta o que a correlação traz fora do formato', () => {
    const { declarations, tally } = read({
      messages: [{ id: 'm-1', name: 'aviso', retention: 24 }],
      correlationProperties: [
        'x',
        { name: 'sem id' },
        {
          id: 'p-1',
          type: 7,
          retrievalExpressions: [
            'x',
            { messageRef: 'm-1' },
            { messagePath: 'mensagem.a' },
          ],
        },
      ],
      correlationKeys: [
        null,
        { correlationPropertyRefs: [] },
        { id: 'k-1', correlationPropertyRefs: ['p-1', '', 3] },
      ],
    });

    expect(declarations?.messages).toEqual([{ id: 'm-1', name: 'aviso' }]);
    expect(declarations?.correlationProperties).toEqual([
      { id: 'p-1', retrievalExpressions: [] },
    ]);
    expect(declarations?.correlationKeys).toEqual([
      { id: 'k-1', correlationPropertyRefs: ['p-1'] },
    ]);
    expect(tally.count).toBe(11);
  });

  it('lê as interfaces, as operações e as interfaces que o processo oferece', () => {
    const [stock, billing] = SERVICE_DECLARATIONS.interfaces;
    const value = {
      ...SERVICE_DECLARATIONS,
      interfaces: [
        {
          ...stock,
          documentation: [{ text: 'O que o depósito atende.' }],
          operations: [
            {
              ...stock.operations[0],
              documentation: [{ text: 'Separa os itens.' }],
              extensionElements: { 'x:origem': 'erp' },
            },
            stock.operations[1],
          ],
        },
        billing,
        { id: 'i-rascunho', name: '', operations: [] },
      ],
    };

    const { declarations, tally } = read(value);

    expect(tally.count).toBe(0);
    expect(declarations).toEqual(value);
    expect(declarations?.interfaces[0].operations[1]).not.toHaveProperty(
      'outMessageRef',
    );
  });

  it('lê a interface sem operações e a operação sem erros, e descarta o que está fora do formato', () => {
    const { declarations, tally } = read({
      interfaces: [
        'x',
        { name: 'sem id', operations: [] },
        { id: 'i-0' },
        { id: 'i-1', name: 'Só o nome' },
        {
          id: 'i-2',
          name: 'Estoque',
          operations: [
            'x',
            { id: 'o-0', name: 'sem entrada' },
            { id: 'o-1', inMessageRef: 'm-1' },
            {
              id: 'o-2',
              name: 'Reservar',
              inMessageRef: 'm-1',
              outMessageRef: 7,
              errorRefs: ['e-1', '', 3],
            },
          ],
        },
      ],
      supportedInterfaceRefs: ['i-2', '', 5],
    });

    expect(declarations?.interfaces).toEqual([
      { id: 'i-1', name: 'Só o nome', operations: [] },
      {
        id: 'i-2',
        name: 'Estoque',
        operations: [
          {
            id: 'o-2',
            name: 'Reservar',
            inMessageRef: 'm-1',
            errorRefs: ['e-1'],
          },
        ],
      },
    ]);
    expect(declarations?.supportedInterfaceRefs).toEqual(['i-2']);
    expect(tally.count).toBe(11);
  });

  it('lê a operação só na definição de mensagem', () => {
    const { declarations, tally } = read({
      eventDefinitions: [
        {
          id: 'd-1',
          type: 'message',
          messageRef: 'm-1',
          operationRef: 'o-1',
        },
        { id: 'd-2', type: 'signal', signalRef: 's-1', operationRef: 'o-1' },
        { id: 'd-3', type: 'message', operationRef: 7 },
      ],
    });

    expect(declarations?.eventDefinitions).toEqual([
      { id: 'd-1', type: 'message', messageRef: 'm-1', operationRef: 'o-1' },
      { id: 'd-2', type: 'signal', signalRef: 's-1' },
      { id: 'd-3', type: 'message' },
    ]);
    expect(tally.count).toBe(1);
  });

  it('não dá definições quando o documento não as traz ou não as lê', () => {
    expect(read(undefined).declarations).toBeUndefined();

    const broken = read('x');

    expect(broken.declarations).toBeUndefined();
    expect(broken.tally.count).toBe(1);
  });

  it('descarta o que está fora do formato e conta cada ajuste', () => {
    const { declarations, tally } = read({
      itemDefinitions: [
        1,
        { id: '' },
        {
          id: 'i',
          kind: 'outro',
          collection: 'sim',
          structure: {
            type: 'object',
            $schema: 'outro',
            additionalProperties: true,
            properties: {
              ' ': { type: 'string' },
              ok: { type: 'string', format: 'email', enum: [], title: 1 },
              ruim: { type: 'array' },
            },
            required: ['ok', 'sumiu'],
          },
        },
        { id: 'j', structure: { type: 'string' } },
        { id: 'k', structure: { type: 'object', properties: 'x' } },
      ],
      errors: [{ id: 'e' }, { id: 'f', name: 'F', documentation: [{}] }],
      eventDefinitions: [{ id: 'd', type: 'outro' }, 'x'],
    });

    expect(declarations?.itemDefinitions.map((item) => item.id)).toEqual([
      'i',
      'j',
      'k',
    ]);
    expect(declarations?.itemDefinitions[0].structure).toEqual({
      type: 'object',
      properties: { ok: { type: 'string' } },
      required: ['ok'],
    });
    expect(declarations?.errors).toEqual([{ id: 'f', name: 'F' }]);
    expect(declarations?.eventDefinitions).toEqual([]);
    expect(tally.count).toBeGreaterThan(8);
  });

  it('conta como ajuste a lista que não é lista', () => {
    const { declarations, tally } = read({ errors: 'x' });

    expect(declarations?.errors).toEqual([]);
    expect(tally.count).toBe(1);
  });
});
