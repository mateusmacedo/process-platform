import { render, screen } from '@testing-library/react';

import type { BlockData } from '../model/blocks';
import { block, decisionBranches, link } from '../model/test-graph';
import {
  edgeDisplays,
  type ProcessGraph,
  type SequenceFlowMark,
  toProcessGraph,
} from '../process-graph';
import {
  DataLinkLegend,
  DefaultFlowLegend,
  SequenceFlowLine,
} from './sequence-flow-marks';

const PATH = 'M 0 0 L 0 80';

describe('DataLinkLegend', () => {
  it('mostra a linha pontilhada e diz o que ela quer dizer', () => {
    const { container } = render(<DataLinkLegend />);

    expect(
      container.querySelector('.process-flow-symbol__line--data'),
    ).toBeTruthy();
    expect(screen.getByText('Dados')).toBeTruthy();
    expect(
      screen.getByText(
        'quem lê ou grava o objeto; a execução não passa por ela',
      ),
    ).toBeTruthy();
  });
});

interface LineParams {
  readonly mark?: SequenceFlowMark;
}

function line({ mark }: LineParams = {}) {
  return (
    <svg aria-hidden="true">
      <SequenceFlowLine
        id="edge"
        path={PATH}
        markerEnd="url('#arrow')"
        mark={mark}
      />
    </svg>
  );
}

describe('SequenceFlowLine', () => {
  it.each<[string, SequenceFlowMark]>([
    ['a barra do caminho padrão', 'default'],
    ['o losango vazio da condição', 'conditional'],
  ])('começa a linha com %s', (_name, mark) => {
    const { container } = render(line({ mark }));

    const drawn = container.querySelector('.react-flow__edge-path');
    const marker = container.querySelector('marker');
    expect(marker?.querySelector(`.process-flow-mark--${mark}`)).toBeTruthy();
    expect(drawn?.getAttribute('marker-start')).toBe(`url('#${marker?.id}')`);
    expect(drawn?.getAttribute('marker-end')).toBe("url('#arrow')");
  });

  it('começa lisa sem sinal', () => {
    const { container } = render(line());

    const drawn = container.querySelector('.react-flow__edge-path');
    expect(container.querySelector('marker')).toBeNull();
    expect(drawn?.hasAttribute('marker-start')).toBe(false);
  });

  it('mantém o traço da linha antes do desenho do sinal', () => {
    const { container } = render(line({ mark: 'default' }));

    expect(container.querySelector('path')?.getAttribute('d')).toBe(PATH);
  });

  it('dá um marcador a cada desenho da mesma conexão na página', () => {
    const { container } = render(
      <>
        {line({ mark: 'default' })}
        {line({ mark: 'default' })}
      </>,
    );

    const [first, second] = container.querySelectorAll('marker');
    expect(first?.id).toBeTruthy();
    expect(second?.id).not.toBe(first?.id);
  });
});

describe('DefaultFlowLegend', () => {
  it('mostra a linha com a barra, só para quem vê, e diz o que ela é', () => {
    const { container } = render(<DefaultFlowLegend />);

    const symbol = container.querySelector('svg');
    expect(symbol?.getAttribute('aria-hidden')).toBe('true');
    expect(symbol?.querySelector('.process-flow-mark--default')).toBeTruthy();
    expect(screen.getByText('Caminho padrão')).toBeTruthy();
    expect(
      screen.getByText('conexão que segue quando nenhuma condição é atendida'),
    ).toBeTruthy();
  });
});

interface SplitParams {
  readonly type: string;
  readonly data?: Partial<BlockData>;
}

/** Um desvio com os ramos "Sim" e "Não", nesta ordem, cada um ligado a um fim. */
function splitGraph({ type, data }: SplitParams): ProcessGraph {
  return toProcessGraph({
    nodes: [
      block({
        id: 'split',
        type,
        data: { branches: decisionBranches, ...data },
      }),
      block({ id: 'a', type: 'end' }),
      block({ id: 'b', type: 'end' }),
    ],
    edges: [
      link({ source: 'split', target: 'a', sourceHandle: 'yes' }),
      link({ source: 'split', target: 'b', sourceHandle: 'no' }),
    ],
  });
}

function marksOf(graph: ProcessGraph) {
  const displays = edgeDisplays(graph);
  return graph.edges.map((edge) => displays.get(edge.id)?.mark);
}

describe('sinal de cada conexão do desenho', () => {
  it('é a barra só na conexão do ramo padrão', () => {
    const graph = splitGraph({
      type: 'decision',
      data: { defaultBranchId: 'no' },
    });

    expect(marksOf(graph)).toEqual([undefined, 'default']);
  });

  it('não existe na Decisão sem caminho padrão', () => {
    expect(marksOf(splitGraph({ type: 'decision' }))).toEqual([
      undefined,
      undefined,
    ]);
  });

  it('não existe na Abertura paralela, que não tem caminho padrão', () => {
    const graph = splitGraph({
      type: 'parallel-split',
      data: { defaultBranchId: 'no' },
    });

    expect(marksOf(graph)).toEqual([undefined, undefined]);
  });

  it('não existe na conexão cujo bloco de origem saiu', () => {
    const graph = splitGraph({
      type: 'decision',
      data: { defaultBranchId: 'no' },
    });

    expect(marksOf({ ...graph, nodes: [] })).toEqual([undefined, undefined]);
  });
});
