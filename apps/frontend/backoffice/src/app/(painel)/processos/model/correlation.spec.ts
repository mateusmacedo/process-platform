import {
  correlationName,
  fieldExpression,
  isCelLanguage,
  keyProperties,
  keyUsage,
  messageFields,
  messageUsage,
  propertyName,
  propertyUsage,
  readField,
  servingFields,
  structureUsage,
  subscriptionName,
  withRenamedStructure,
} from './correlation';
import {
  declarationIds,
  declarationUsage,
  itemUsage,
  renameItem,
} from './declaration-edits';
import {
  type Declarations,
  EMPTY_DECLARATIONS,
  isEmptyDeclarations,
} from './declarations';
import {
  CORRELATION_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from './declarations-test-kit';
import { DOCUMENT_VERSION, type ProcessDocument } from './document';
import { parseDocument, serializeDocument } from './draft';
import { STRUCTURED_DECLARATIONS } from './structured-payload-test-kit';

const NO_GRAPH = { nodes: [], edges: [] };
const [PROPERTY] = CORRELATION_DECLARATIONS.correlationProperties;

/** Os valores simples de dentro do cliente do pedido. */
const INNER_FIELDS = [
  'cliente.nome',
  'cliente.idade',
  'cliente.vip',
  'cliente.endereco.cidade',
];

const STRUCTURED: Declarations = {
  ...CORRELATION_DECLARATIONS,
  correlationProperties: [
    { ...PROPERTY, name: 'Pedido inteiro', type: 'pedido_invalido' },
    { ...PROPERTY, id: 'p-texto', type: 'text' },
  ],
};

describe('nomes e expressões da correlação', () => {
  it.each([
    [{ name: 'Pedido' }, 'Pedido'],
    [{ name: '  ' }, 'k-1'],
    [{}, 'k-1'],
  ])('chama a chave com %o de "%s"', (names, shown) => {
    const key = { id: 'k-1', correlationPropertyRefs: [], ...names };

    expect(correlationName(key)).toBe(shown);
  });

  it.each([
    [' mensagem.valor ', 'valor'],
    ['mensagem', undefined],
    ['mensagem.cliente.codigo', 'cliente.codigo'],
    ['mensagem.', undefined],
    ['mensagem.valor * 2', undefined],
    ['mensagem.itens[0].preco', undefined],
    ['etapas.valor', undefined],
    ['', undefined],
  ])('lê de "%s" o campo %s', (expression, field) => {
    expect(readField(expression)).toBe(field);
  });

  it('escreve a leitura de um campo', () => {
    expect(fieldExpression('valor')).toBe('mensagem.valor');
    expect(fieldExpression('cliente.codigo')).toBe('mensagem.cliente.codigo');
  });

  it.each([
    ['sem tipo', undefined, ['motivo', ...INNER_FIELDS]],
    ['de texto', 'text', ['motivo', 'cliente.nome', 'cliente.endereco.cidade']],
    ['de número', 'number', ['cliente.idade']],
    ['de sim ou não', 'boolean', ['cliente.vip']],
    ['de data', 'date', ['motivo', 'cliente.nome', 'cliente.endereco.cidade']],
    ['de estrutura', 'pedido_invalido', ['cliente', 'cliente.endereco']],
  ])(
    'à propriedade %s servem só os campos do tipo dela',
    (_what, type, paths) => {
      const fields = messageFields({
        messageRef: 'm-pedido',
        declarations: STRUCTURED_DECLARATIONS,
      });

      const serving = servingFields({
        property: { ...PROPERTY, type },
        fields,
      });

      expect(serving.map(({ path }) => path)).toEqual(paths);
    },
  );

  it.each([
    [undefined, true],
    ['cel', true],
    ['urn:process-platform:expression:cel', true],
    ['urn:outra:linguagem', false],
  ])('sabe se a plataforma calcula a linguagem %s (%s)', (language, known) => {
    expect(isCelLanguage(language)).toBe(known);
  });

  it.each([
    ['k-pedido', 'Pedido'],
    ['k-sumiu', 'k-sumiu'],
  ])('chama a assinatura da chave %s de "%s"', (correlationKeyRef, name) => {
    const subscription = { id: 'a-1', correlationKeyRef, bindings: [] };

    expect(
      subscriptionName({ subscription, declarations: SUBSCRIBED_DECLARATIONS }),
    ).toBe(name);
  });

  it('chama a propriedade pelo nome, e a que não existe mais pelo id', () => {
    const [{ id }] = STRUCTURED.correlationProperties;

    expect(propertyName({ declarations: STRUCTURED, id })).toBe(
      'Pedido inteiro',
    );
    expect(propertyName({ declarations: STRUCTURED, id: 'p-sumiu' })).toBe(
      'p-sumiu',
    );
  });

  it('dá as propriedades da chave uma vez cada, e nenhuma da que não existe', () => {
    const declarations: Declarations = {
      ...EMPTY_DECLARATIONS,
      correlationKeys: [
        { id: 'k-1', correlationPropertyRefs: ['p-b', 'p-a', 'p-b'] },
      ],
    };

    expect(keyProperties({ declarations, id: 'k-1' })).toEqual(['p-b', 'p-a']);
    expect(keyProperties({ declarations, id: 'k-sumiu' })).toEqual([]);
  });
});

describe('usos na correlação', () => {
  it('junta os ids das propriedades e das chaves aos das outras definições', () => {
    const ids = declarationIds({
      graph: NO_GRAPH,
      declarations: CORRELATION_DECLARATIONS,
    });

    expect(ids.has('p-valor')).toBe(true);
    expect(ids.has('k-pedido')).toBe(true);
  });

  it('diz a propriedade que usa a mensagem e a estrutura, e a chave que usa a propriedade', () => {
    const usedBy = 'propriedade de correlação "Valor do pedido"';

    expect(
      messageUsage({ declarations: CORRELATION_DECLARATIONS, id: 'm-pedido' }),
    ).toEqual([usedBy]);
    expect(
      declarationUsage({
        graph: NO_GRAPH,
        declarations: CORRELATION_DECLARATIONS,
        type: 'message',
        id: 'm-pedido',
      }),
    ).toEqual([usedBy]);
    expect(
      structureUsage({ declarations: STRUCTURED, id: 'pedido_invalido' }),
    ).toEqual(['propriedade de correlação "Pedido inteiro"']);
    expect(
      itemUsage({
        graph: NO_GRAPH,
        declarations: STRUCTURED,
        itemId: 'pedido_invalido',
      }),
    ).toContain('propriedade de correlação "Pedido inteiro"');
    expect(
      propertyUsage({ declarations: CORRELATION_DECLARATIONS, id: 'p-valor' }),
    ).toEqual(['chave de correlação "Pedido"']);
  });

  it('junta os ids das assinaturas', () => {
    const ids = declarationIds({
      graph: NO_GRAPH,
      declarations: SUBSCRIBED_DECLARATIONS,
    });

    expect(ids.has('a-pedido')).toBe(true);
  });

  it('diz a assinatura que usa a chave e a propriedade', () => {
    const declarations = SUBSCRIBED_DECLARATIONS;

    expect(keyUsage({ declarations, id: 'k-pedido' })).toEqual([
      'assinatura da chave "Pedido"',
    ]);
    expect(keyUsage({ declarations, id: 'k-motivo' })).toEqual([]);
    expect(propertyUsage({ declarations, id: 'p-valor' })).toEqual([
      'chave de correlação "Pedido"',
      'assinatura da chave "Pedido"',
    ]);
  });

  it('leva o id novo da estrutura ao tipo das propriedades', () => {
    const renamed = renameItem({
      declarations: STRUCTURED,
      from: 'pedido_invalido',
      to: 'pedido',
    });

    expect(renamed.correlationProperties.map(({ type }) => type)).toEqual([
      'pedido',
      'text',
    ]);
    expect(renamed.messages[0].itemRef).toBe('pedido');
  });

  it('não confunde a estrutura de nome igual ao de um tipo simples com o tipo', () => {
    const renamed = withRenamedStructure({
      declarations: STRUCTURED,
      from: 'text',
      to: 'texto',
    });

    expect(renamed.correlationProperties[1].type).toBe('text');
  });
});

describe('correlação no rascunho', () => {
  const document = (declarations: Declarations): ProcessDocument => ({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: NO_GRAPH,
    declarations,
  });

  it('grava e lê de volta as propriedades, as chaves e as assinaturas', () => {
    const text = serializeDocument(document(SUBSCRIBED_DECLARATIONS));

    expect(parseDocument(text)).toEqual({
      document: document(SUBSCRIBED_DECLARATIONS),
      adjusted: 0,
    });
  });

  it('grava as assinaturas logo depois das chaves', () => {
    const text = serializeDocument(document(SUBSCRIBED_DECLARATIONS));
    const members = Object.keys(JSON.parse(text).declarations);

    expect(members.indexOf('correlationSubscriptions')).toBe(
      members.indexOf('correlationKeys') + 1,
    );
  });

  it('deixa a correlação vazia fora do texto, que continua o de antes', () => {
    const { messages } = CORRELATION_DECLARATIONS;
    const text = serializeDocument(
      document({ ...EMPTY_DECLARATIONS, messages }),
    );

    expect(text).not.toContain('correlation');
  });

  it('com só uma assinatura, as definições não são vazias', () => {
    const { correlationSubscriptions } = SUBSCRIBED_DECLARATIONS;

    expect(
      isEmptyDeclarations({ ...EMPTY_DECLARATIONS, correlationSubscriptions }),
    ).toBe(false);
  });

  it('com só uma chave, as definições não são vazias', () => {
    const { correlationKeys, correlationProperties } = CORRELATION_DECLARATIONS;

    expect(isEmptyDeclarations(EMPTY_DECLARATIONS)).toBe(true);
    expect(
      isEmptyDeclarations({ ...EMPTY_DECLARATIONS, correlationKeys }),
    ).toBe(false);
    expect(
      isEmptyDeclarations({ ...EMPTY_DECLARATIONS, correlationProperties }),
    ).toBe(false);
  });
});
