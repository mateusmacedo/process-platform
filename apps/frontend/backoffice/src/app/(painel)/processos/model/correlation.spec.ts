import {
  correlationName,
  fieldExpression,
  messageUsage,
  propertyUsage,
  readField,
  structureUsage,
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
import { CORRELATION_DECLARATIONS } from './declarations-test-kit';
import { DOCUMENT_VERSION, type ProcessDocument } from './document';
import { parseDocument, serializeDocument } from './draft';

const NO_GRAPH = { nodes: [], edges: [] };
const [PROPERTY] = CORRELATION_DECLARATIONS.correlationProperties;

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
    ['mensagem.a.b', undefined],
    ['etapas.valor', undefined],
    ['', undefined],
  ])('lê de "%s" o campo %s', (expression, field) => {
    expect(readField(expression)).toBe(field);
  });

  it('escreve a leitura de um campo', () => {
    expect(fieldExpression('valor')).toBe('mensagem.valor');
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
      itemUsage({ declarations: STRUCTURED, itemId: 'pedido_invalido' }),
    ).toContain('propriedade de correlação "Pedido inteiro"');
    expect(
      propertyUsage({ declarations: CORRELATION_DECLARATIONS, id: 'p-valor' }),
    ).toEqual(['chave de correlação "Pedido"']);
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

  it('grava e lê de volta as propriedades e as chaves', () => {
    const text = serializeDocument(document(CORRELATION_DECLARATIONS));

    expect(parseDocument(text)).toEqual({
      document: document(CORRELATION_DECLARATIONS),
      adjusted: 0,
    });
  });

  it('deixa a correlação vazia fora do texto, que continua o de antes', () => {
    const { messages } = CORRELATION_DECLARATIONS;
    const text = serializeDocument(
      document({ ...EMPTY_DECLARATIONS, messages }),
    );

    expect(text).not.toContain('correlation');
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
