import {
  type Collaboration,
  collaborationIds,
  isEmptyCollaboration,
  isOutlined,
  messageFlowName,
  participantName,
} from './collaboration';
import { SHOP_COLLABORATION } from './collaboration-test-kit';

const EMPTY: Collaboration = { id: 'c', participants: [], messageFlows: [] };

describe('isEmptyCollaboration', () => {
  it('é vazia sem colaboração ou só com o id', () => {
    expect(isEmptyCollaboration(undefined)).toBe(true);
    expect(isEmptyCollaboration(EMPTY)).toBe(true);
    expect(
      isEmptyCollaboration({
        ...EMPTY,
        documentation: [],
        extensionElements: {},
      }),
    ).toBe(true);
  });

  it.each([
    ['um participante', { participants: [{ id: 'p' }] }],
    ['um fluxo', { messageFlows: SHOP_COLLABORATION.messageFlows }],
    ['o nome', { name: 'Compra' }],
    ['a documentação', { documentation: [{ text: 'Quem compra' }] }],
    ['uma extensão', { extensionElements: { area: 'compras' } }],
  ])('tem conteúdo com %s', (_case, content) => {
    expect(isEmptyCollaboration({ ...EMPTY, ...content })).toBe(false);
  });
});

describe('isOutlined', () => {
  it('nasce sem contorno no próprio processo e com contorno nos outros', () => {
    expect(isOutlined({ id: 'p', processRef: { self: true } })).toBe(false);
    expect(isOutlined({ id: 'p' })).toBe(true);
    expect(
      isOutlined({
        id: 'p',
        processRef: { definitionId: 'd', name: 'Vender', version: 2 },
      }),
    ).toBe(true);
  });

  it('segue o que o participante diz', () => {
    expect(isOutlined({ id: 'p', outlined: false })).toBe(false);
    expect(
      isOutlined({ id: 'p', processRef: { self: true }, outlined: true }),
    ).toBe(true);
  });
});

describe('nomes e ids', () => {
  it('rotula o participante e o fluxo sem nome', () => {
    expect(participantName({ name: ' Loja ' })).toBe('Loja');
    expect(participantName({})).toBe('Participante sem nome');
    expect(messageFlowName({ name: 'Pedido' })).toBe('Pedido');
    expect(messageFlowName({ name: '  ' })).toBe('Fluxo sem nome');
  });

  it('junta os ids da colaboração, dos participantes e dos fluxos', () => {
    expect(collaborationIds(undefined)).toEqual([]);
    expect(collaborationIds(SHOP_COLLABORATION)).toEqual([
      'col-compra',
      'p-loja',
      'p-fornecedor',
      'mf-pedido',
    ]);
  });
});
