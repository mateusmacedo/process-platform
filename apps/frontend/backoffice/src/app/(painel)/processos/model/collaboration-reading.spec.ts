import type { Collaboration } from './collaboration';
import { readDeclarationsAndCollaboration } from './collaboration-reading';
import { SHOP_COLLABORATION, SHOP_GRAPH } from './collaboration-test-kit';
import { type Declarations, EMPTY_DECLARATIONS } from './declarations';
import { SAMPLE_DECLARATIONS } from './declarations-test-kit';
import type { ProcessDocument } from './document';
import { parseDocument, serializeDocument } from './draft';
import type { Tally } from './draft-declarations';

function read(collaboration: unknown) {
  const tally: Tally = { count: 0 };
  const declarations = readDeclarationsAndCollaboration(
    { collaboration },
    tally,
  );
  return { collaboration: declarations?.collaboration, adjusted: tally.count };
}

function documentWith(declarations?: Declarations): ProcessDocument {
  return { version: 2, lanes: [], graph: SHOP_GRAPH, declarations };
}

/** Tudo o que o contrato aceita: os textos, as extensões, as três formas do processo, os parceiros e o contorno. */
const COMPLETE: Collaboration = {
  id: 'col-compra',
  name: 'Compra com o fornecedor',
  documentation: [{ text: 'Quem participa da compra' }],
  extensionElements: { area: 'compras' },
  participants: [
    {
      id: 'p-loja',
      name: 'Loja',
      processRef: { self: true },
      outlined: true,
      documentation: [{ text: 'Quem compra', textFormat: 'text/plain' }],
    },
    {
      id: 'p-fornecedor',
      name: 'Fornecedor',
      outlined: false,
      partnerEntityRefs: ['pe-acme', 'pe-beta'],
      partnerRoleRefs: ['pr-fornecedor'],
      extensionElements: { nota: 5 },
    },
    {
      id: 'p-entrega',
      processRef: { definitionId: 'process-7', name: 'Entregar', version: 2 },
    },
  ],
  messageFlows: [
    {
      id: 'mf-pedido',
      name: 'Pedido',
      documentation: [{ text: 'O pedido de compra' }],
      extensionElements: { prazo: '2 dias' },
      sourceRef: { participantRef: 'p-loja', elementRef: 'receber/conferir' },
      targetRef: { participantRef: 'p-fornecedor' },
    },
  ],
};

describe('leitura da colaboração', () => {
  it('lê tudo o que o contrato aceita, sem ajuste', () => {
    expect(read(COMPLETE)).toEqual({ collaboration: COMPLETE, adjusted: 0 });
  });

  it('não inventa a colaboração que o documento não traz', () => {
    expect(read(undefined)).toEqual({ collaboration: undefined, adjusted: 0 });
    expect(read(null)).toEqual({ collaboration: undefined, adjusted: 0 });
    expect(
      readDeclarationsAndCollaboration(undefined, { count: 0 }),
    ).toBeUndefined();
  });

  it('tira o contorno que repete o padrão, como o serviço', () => {
    const { collaboration, adjusted } = read({
      id: 'c',
      participants: [
        { id: 'a', processRef: { self: true }, outlined: false },
        { id: 'b', outlined: true },
      ],
    });

    expect(adjusted).toBe(0);
    expect(collaboration?.participants).toEqual([
      { id: 'a', processRef: { self: true } },
      { id: 'b' },
    ]);
  });

  it.each([
    ['na colaboração', { id: 'c', isClosed: true }],
    ['no participante', { id: 'c', participants: [{ id: 'p', tipo: 'x' }] }],
    [
      'no processo do participante',
      {
        id: 'c',
        participants: [{ id: 'p', processRef: { self: true, name: 'x' } }],
      },
    ],
    [
      'na versão citada',
      {
        id: 'c',
        participants: [
          {
            id: 'p',
            processRef: { definitionId: 'd', name: 'x', version: 1, hash: 'h' },
          },
        ],
      },
    ],
    [
      'no fluxo',
      {
        id: 'c',
        messageFlows: [
          {
            id: 'm',
            sourceRef: { participantRef: 'a' },
            targetRef: { participantRef: 'b' },
            messageRef: 'msg',
          },
        ],
      },
    ],
    [
      'na ponta',
      {
        id: 'c',
        messageFlows: [
          {
            id: 'm',
            sourceRef: { participantRef: 'a', laneRef: 'l' },
            targetRef: { participantRef: 'b' },
          },
        ],
      },
    ],
  ])(
    'conta como ajuste o membro desconhecido %s, em vez de descartá-lo em silêncio',
    (_place, value) => {
      const { collaboration, adjusted } = read(value);

      expect(adjusted).toBe(1);
      expect(collaboration?.id).toBe('c');
    },
  );

  it.each([
    ['a colaboração que não é objeto', 'x'],
    ['a colaboração sem id', { participants: [] }],
    ['o participante que não é objeto', { id: 'c', participants: ['p'] }],
    ['o participante sem id', { id: 'c', participants: [{ name: 'X' }] }],
    ['a lista que não é lista', { id: 'c', participants: 'p' }],
    ['o fluxo que não é objeto', { id: 'c', messageFlows: [1] }],
    ['o fluxo sem id', { id: 'c', messageFlows: [{ name: 'X' }] }],
    ['o fluxo sem pontas', { id: 'c', messageFlows: [{ id: 'm' }] }],
    [
      'o processo que não é objeto',
      { id: 'c', participants: [{ id: 'p', processRef: 'x' }] },
    ],
    [
      'o próprio processo negado',
      { id: 'c', participants: [{ id: 'p', processRef: { self: false } }] },
    ],
    [
      'a versão que não é um número positivo',
      {
        id: 'c',
        participants: [
          {
            id: 'p',
            processRef: { definitionId: 'd', name: 'x', version: 0 },
          },
        ],
      },
    ],
    [
      'o parceiro que não é texto',
      { id: 'c', participants: [{ id: 'p', partnerEntityRefs: [1] }] },
    ],
  ])('tira %s e conta como ajuste', (_case, value) => {
    expect(read(value).adjusted).toBe(1);
  });
});

describe('gravação da colaboração', () => {
  it('grava, relê e acha tudo igual', () => {
    const text = serializeDocument(
      documentWith({ ...SAMPLE_DECLARATIONS, collaboration: COMPLETE }),
    );

    const reading = parseDocument(text);

    expect(reading?.adjusted).toBe(0);
    expect(reading?.document.declarations?.collaboration).toEqual(COMPLETE);
    expect(serializeDocument(reading?.document ?? documentWith())).toBe(text);
  });

  it('não muda um byte do rascunho sem colaboração', () => {
    const empty: Collaboration = {
      id: 'c',
      participants: [],
      messageFlows: [],
    };
    const before = serializeDocument(documentWith());
    const declared = serializeDocument(documentWith(SAMPLE_DECLARATIONS));

    expect(before).not.toContain('declarations');
    expect(
      serializeDocument(
        documentWith({ ...EMPTY_DECLARATIONS, collaboration: empty }),
      ),
    ).toBe(before);
    expect(
      serializeDocument(
        documentWith({ ...SAMPLE_DECLARATIONS, collaboration: empty }),
      ),
    ).toBe(declared);
    expect(declared).not.toContain('collaboration');
  });

  it('não perde o membro do processo que só declara participantes', () => {
    const collaboration: Collaboration = {
      id: 'c',
      participants: SHOP_COLLABORATION.participants,
      messageFlows: [],
    };

    const saved = JSON.parse(
      serializeDocument(documentWith({ ...EMPTY_DECLARATIONS, collaboration })),
    );

    expect(saved.declarations.collaboration).toEqual(collaboration);
  });

  it('dá o mesmo texto qualquer que seja a ordem em que os campos foram preenchidos', () => {
    const { name, ...rest } = SHOP_COLLABORATION;
    const textOf = (collaboration: Collaboration) =>
      serializeDocument(documentWith({ ...EMPTY_DECLARATIONS, collaboration }));

    expect(textOf({ ...rest, name })).toBe(textOf(SHOP_COLLABORATION));
  });
});
