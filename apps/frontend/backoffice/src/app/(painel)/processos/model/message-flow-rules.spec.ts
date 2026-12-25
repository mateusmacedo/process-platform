import table from '@org/contracts/conformance/message-flow-table.json';

import type { MessageFlowEnd } from './collaboration';
import {
  nodeTypesWithSides,
  SHOP_COLLABORATION,
  SHOP_GRAPH,
} from './collaboration-test-kit';
import {
  elementsOf,
  endChoices,
  participantsForEnd,
  refusalOfKind,
  sidesOfNodeTypes,
} from './message-flow-rules';

const POOL = 'pool';
const NOT_CONNECTABLE =
  'só participante, atividade e evento de mensagem se ligam a fluxo de mensagem';

const sides = sidesOfNodeTypes(nodeTypesWithSides());

/** O tipo como a regra o recebe: o participante, na borda, não tem tipo de nó. */
function kindOfCell(name: string): string | undefined {
  return name === POOL ? undefined : name;
}

describe('Tabela 7.4 do BPMN', () => {
  it('traz as 36 células e todos os tipos do catálogo, mais a raia', () => {
    const kinds = table.kinds.map(({ kind }) => kind);

    expect(table.cells).toHaveLength(36);
    expect(new Set(kinds)).toEqual(new Set([...sides.keys(), 'lane']));
  });

  it.each(table.cells)(
    'de $from para $to: $allowed',
    ({ from, to, allowed }) => {
      const source = refusalOfKind({
        sides,
        kind: kindOfCell(from),
        member: 'sourceRef',
      });
      const target = refusalOfKind({
        sides,
        kind: kindOfCell(to),
        member: 'targetRef',
      });

      expect(source === undefined && target === undefined).toBe(allowed);
    },
  );

  it.each(table.kinds)(
    '$kind: origem $source, destino $target',
    ({ kind, source, target }) => {
      const refusal = {
        source: refusalOfKind({ sides, kind, member: 'sourceRef' }),
        target: refusalOfKind({ sides, kind, member: 'targetRef' }),
      };

      expect(refusal.source === undefined).toBe(source);
      expect(refusal.target === undefined).toBe(target);
    },
  );
});

describe('refusalOfKind', () => {
  it('diz por que o Início não é origem e o Fim não é destino', () => {
    expect(refusalOfKind({ sides, kind: 'start', member: 'sourceRef' })).toBe(
      'só pode ser o destino de um fluxo de mensagem',
    );
    expect(refusalOfKind({ sides, kind: 'end', member: 'targetRef' })).toBe(
      'só pode ser a origem de um fluxo de mensagem',
    );
  });

  it.each(['decision', 'annotation', 'timer', 'lane', 'desconhecido'])(
    'recusa %s nas duas pontas, porque o tipo não se liga a fluxo de mensagem',
    (kind) => {
      expect(refusalOfKind({ sides, kind, member: 'sourceRef' })).toBe(
        NOT_CONNECTABLE,
      );
      expect(refusalOfKind({ sides, kind, member: 'targetRef' })).toBe(
        NOT_CONNECTABLE,
      );
    },
  );

  it('trata como sem lado o tipo que o catálogo não diz', () => {
    const [type] = nodeTypesWithSides();
    const silent = sidesOfNodeTypes([{ ...type, messageFlowSide: undefined }]);

    expect(
      refusalOfKind({ sides: silent, kind: type.kind, member: 'targetRef' }),
    ).toBe(NOT_CONNECTABLE);
  });
});

describe('elementsOf e endChoices', () => {
  it('dá o endereço de cada elemento, com os de dentro do subprocesso depois dele', () => {
    expect(elementsOf(SHOP_GRAPH).map(({ ref, name }) => [ref, name])).toEqual([
      ['inicio', 'Pedido chegou (Início)'],
      ['enviar', 'Enviar pedido (Etapa)'],
      ['decidir', 'Tem estoque? (Decisão exclusiva)'],
      ['receber', 'Receber (Subprocesso)'],
      ['receber/conferir', 'Receber › Conferir (Etapa)'],
      ['fim', 'Comprado (Fim)'],
    ]);
  });

  it('separa o que cada ponta aceita do que ela recusa, com o motivo', () => {
    const elements = elementsOf(SHOP_GRAPH);
    const refs = (items: readonly { readonly ref: string }[]) =>
      items.map(({ ref }) => ref);

    const source = endChoices({ elements, sides, member: 'sourceRef' });
    const target = endChoices({ elements, sides, member: 'targetRef' });

    expect(refs(source.accepted)).toEqual([
      'enviar',
      'receber',
      'receber/conferir',
      'fim',
    ]);
    expect(source.refused.map(({ ref, reason }) => [ref, reason])).toEqual([
      ['inicio', 'só pode ser o destino de um fluxo de mensagem'],
      ['decidir', NOT_CONNECTABLE],
    ]);
    expect(refs(target.accepted)).toEqual([
      'inicio',
      'enviar',
      'receber',
      'receber/conferir',
    ]);
    expect(refs(target.refused)).toEqual(['decidir', 'fim']);
  });
});

describe('participantsForEnd', () => {
  const offered = (end: MessageFlowEnd, opposite: MessageFlowEnd) =>
    participantsForEnd({
      collaboration: SHOP_COLLABORATION,
      end,
      opposite,
    }).map(({ id }) => id);

  it('não oferece o participante da outra ponta', () => {
    const { sourceRef, targetRef } = SHOP_COLLABORATION.messageFlows[0];

    expect(offered(sourceRef, targetRef)).toEqual(['p-loja']);
    expect(offered(targetRef, sourceRef)).toEqual(['p-fornecedor']);
  });

  it('mantém à vista o participante repetido que já estava gravado', () => {
    const end = { participantRef: 'p-loja' };

    expect(offered(end, end)).toEqual(['p-loja', 'p-fornecedor']);
  });
});
