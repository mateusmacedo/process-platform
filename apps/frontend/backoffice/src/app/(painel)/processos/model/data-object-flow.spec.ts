import { exitKey } from '@/shared/process/step-marks';

import { edgeDisplays, toProcessGraph } from '../process-graph';
import { nodeMarks, takenEdgeIds } from '../viewer/run-marks';
import { autoLayout } from './auto-layout';
import type { Graph } from './blocks';
import { connectionProblem } from './connections';
import { offeredSteps, upstreamIds } from './data-catalog';
import {
  DOCUMENTED_PURCHASE as documented,
  PURCHASE_DATA,
  PLAIN_PURCHASE as plain,
} from './data-object-test-kit';
import { outputHandles } from './ports';
import { closesCycleWithoutLoop, returnsWithoutLoop } from './undeclared-cycle';
import { nextBlocks } from './validation-graph';

const stepIds = plain.nodes.map((node) => node.id);

function positionsOf(graph: Graph) {
  return stepIds.map(
    (id) => graph.nodes.find((node) => node.id === id)?.position,
  );
}

/** O motivo da recusa de cada ligação possível entre duas etapas. */
function refusals(graph: Graph) {
  return plain.nodes.flatMap((source) =>
    outputHandles(source).flatMap((sourceHandle) =>
      stepIds.map((target) =>
        connectionProblem({
          graph,
          connection: { source: source.id, sourceHandle, target },
        }),
      ),
    ),
  );
}

// NOTE: cada teste compara a compra com objetos de dados e a mesma compra sem eles: o resultado tem de ser igual.
describe('o objeto de dados fora do fluxo', () => {
  it('não muda por onde o fluxo segue nem o que vem antes de cada etapa', () => {
    const next = nextBlocks(documented);

    for (const id of stepIds) {
      expect(next.get(id)).toEqual(nextBlocks(plain).get(id));
      expect(upstreamIds({ graph: documented, nodeId: id })).toEqual(
        upstreamIds({ graph: plain, nodeId: id }),
      );
    }
    for (const { id } of PURCHASE_DATA.nodes) {
      expect(next.get(id)).toEqual([]);
    }
  });

  it('não muda os dados que as expressões leem', () => {
    expect(offeredSteps({ graph: documented })).toEqual(
      offeredSteps({ graph: plain }),
    );
  });

  it('não fecha ciclo nem esconde o que o fluxo já fecha', () => {
    expect(returnsWithoutLoop({ graph: documented, mergeId: 'merge' })).toBe(
      true,
    );
    for (const edge of plain.edges) {
      expect(closesCycleWithoutLoop({ graph: documented, ...edge })).toBe(
        closesCycleWithoutLoop({ graph: plain, ...edge }),
      );
    }
  });

  it('não ocupa a saída nem a entrada de uma etapa', () => {
    expect(refusals(documented)).toEqual(refusals(plain));
  });

  it('não muda onde as etapas ficam ao organizar', () => {
    expect(
      positionsOf(autoLayout({ graph: documented, lanes: [] }).graph),
    ).toEqual(positionsOf(autoLayout({ graph: plain, lanes: [] }).graph));
  });

  it('não muda o rótulo nem o significado das conexões do fluxo', () => {
    const displays = edgeDisplays(toProcessGraph(documented));

    for (const [id, display] of edgeDisplays(toProcessGraph(plain))) {
      expect(displays.get(id)).toEqual(display);
    }
  });

  it('não ganha marca da execução, nem as ligações dele contam como percorridas', () => {
    const states = new Map(
      documented.nodes.map((node) => [node.id, 'done' as const]),
    );
    const takenExits = new Set(
      documented.nodes.flatMap((node) =>
        ['out', 'approved', 'yes', 'no'].map((exit) =>
          exitKey({ stepRef: node.id, exitId: exit }),
        ),
      ),
    );
    const levelOf = (graph: Graph) => ({
      graph,
      scope: undefined,
      states,
      takenExits,
    });

    expect(nodeMarks(levelOf(documented))).toEqual(nodeMarks(levelOf(plain)));
    expect(takenEdgeIds(levelOf(documented))).toEqual(
      takenEdgeIds(levelOf(plain)),
    );
  });
});
