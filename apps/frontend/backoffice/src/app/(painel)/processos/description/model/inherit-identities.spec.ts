import type {
  SuggestionOperation,
  SuggestionPart,
} from '@/shared/api/assistance-contract';
import { inheritIdentities } from './inherit-identities';
import { itemKey } from './item-ref';
import type { ItemOrigin, Materialization } from './materialize';

function addStep(id: string, kind: string, label: string): SuggestionOperation {
  return {
    type: 'addStep',
    id,
    nodeId: '',
    port: '',
    targetId: '',
    edgeId: '',
    branchId: '',
    fieldId: '',
    kind,
    label,
    source: '',
    fieldType: '',
    key: '',
    required: false,
    options: [],
    dataNodeId: '',
    dataKey: '',
    operator: '',
    value: '',
    assignee: '',
  };
}

function parts(
  ...operations: readonly SuggestionOperation[]
): readonly SuggestionPart[] {
  return operations.map((added, index) => ({
    seq: index + 1,
    kind: 'operation',
    understanding: '',
    sourceExcerpt: '',
    replaces: 0,
    reason: '',
    explained: false,
    content: { operations: [added], openQuestions: [] },
  }));
}

function origin(
  temporary: string,
  id: string,
  kind: string,
  label: string,
): ItemOrigin {
  return { ref: { nodeId: temporary }, id, kind, label, sourceExcerpt: '' };
}

const ASK = origin('n2', 'id-7', 'human-task', 'Informar pedido');
const BOARD = origin('n4', 'id-9', 'approval', 'Diretoria');

function previousRound(): Materialization {
  return {
    document: { version: 2, lanes: [], graph: { nodes: [], edges: [] } },
    identities: new Map([
      [itemKey(ASK.ref), ASK.id],
      [itemKey(BOARD.ref), BOARD.id],
    ]),
    positions: new Map([
      [ASK.id, { x: 0, y: 128 }],
      [BOARD.id, { x: 0, y: 256 }],
    ]),
    pending: [],
    origins: [ASK, BOARD],
  };
}

describe('inheritIdentities', () => {
  it('herda identificador e posição pelo tipo e nome normalizado', () => {
    const inherited = inheritIdentities({
      previous: previousRound(),
      parts: parts(addStep('x9', 'human-task', ' informar  PEDIDO ')),
    });

    expect(inherited.identities.get(itemKey({ nodeId: 'x9' }))).toBe('id-7');
    expect(inherited.positions.get('id-7')).toEqual({ x: 0, y: 128 });
    expect(inherited.removed).toEqual([BOARD]);
  });

  it('não herda de bloco de outro tipo com o mesmo nome', () => {
    const inherited = inheritIdentities({
      previous: previousRound(),
      parts: parts(addStep('x9', 'approval', 'Informar pedido')),
    });

    expect(inherited.identities.has(itemKey({ nodeId: 'x9' }))).toBe(false);
    expect(inherited.removed).toEqual([ASK, BOARD]);
  });

  it('não dá o mesmo identificador a dois blocos de mesmo nome', () => {
    const inherited = inheritIdentities({
      previous: previousRound(),
      parts: parts(
        addStep('x1', 'human-task', 'Informar pedido'),
        addStep('x2', 'human-task', 'Informar pedido'),
      ),
    });

    expect(inherited.identities.get(itemKey({ nodeId: 'x1' }))).toBe('id-7');
    expect(inherited.identities.get(itemKey({ nodeId: 'x2' }))).not.toBe(
      'id-7',
    );
  });
});
