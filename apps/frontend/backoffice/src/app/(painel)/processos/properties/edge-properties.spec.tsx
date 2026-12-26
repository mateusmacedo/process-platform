import { fireEvent, render, screen, within } from '@testing-library/react';

import type { LinkData } from '../model/blocks';
import { DOCUMENTED_PURCHASE } from '../model/data-object-test-kit';
import { block, link } from '../model/test-graph';
import {
  type ProcessEdge,
  type ProcessGraph,
  toProcessGraph,
} from '../process-graph';
import { EdgeProperties } from './edge-properties';
import { panelCommandsMock } from './panel-commands-test-kit';

const EDGE_ID = 'start-out-check';
const SOURCE_SIDE = 'Lado da saída';
const SOURCE_POSITION = 'Posição da saída (%)';
const TARGET_SIDE = 'Lado da chegada';
const TARGET_POSITION = 'Posição da chegada (%)';

const graph: ProcessGraph = toProcessGraph({
  nodes: [
    block({ id: 'start', type: 'start', data: { label: 'Início' } }),
    block({ id: 'check', type: 'task', data: { label: 'Conferir' } }),
  ],
  edges: [link({ source: 'start', target: 'check' })],
});

/** O painel da conexão de Início para Conferir, com os dados pedidos. */
function renderProperties(data?: LinkData) {
  const updateEdgeAnchor = vi.fn();
  const edge: ProcessEdge = {
    ...link({ source: 'start', target: 'check' }),
    data,
  };
  render(
    <EdgeProperties
      edge={edge}
      graph={graph}
      issues={[]}
      commands={{ ...panelCommandsMock(), updateEdgeAnchor }}
    />,
  );
  return updateEdgeAnchor;
}

function choose(label: string, value: string) {
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
}

describe('EdgeProperties: ligação de dados', () => {
  const documented = toProcessGraph(DOCUMENTED_PURCHASE);

  function renderDataEdge(id: string) {
    render(
      <EdgeProperties
        edge={documented.edges.find((edge) => edge.id === id) as ProcessEdge}
        graph={documented}
        issues={[]}
        commands={panelCommandsMock()}
      />,
    );
  }

  it.each([
    ['order-out-pay', 'Lido por', 'Pagar'],
    ['approve-approved-order', 'Gravado por', 'Aprovar'],
  ])('diz de %s o objeto e quem o usa', (id, title, step) => {
    renderDataEdge(id);

    expect(screen.getByText('Objeto de dados').nextSibling?.textContent).toBe(
      'Pedido',
    );
    expect(screen.getByText(title).nextSibling?.textContent).toBe(step);
  });

  it('não tem transição, rótulo nem inserção, e a ponta solta fica de frente para a outra', () => {
    renderDataEdge('order-out-pay');

    expect(screen.queryByText('Transição')).toBeNull();
    expect(screen.queryByLabelText('Rótulo')).toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Inserir bloco na conexão' }),
    ).toBeNull();
    expect(
      within(screen.getByLabelText(SOURCE_SIDE)).getByRole('option', {
        name: 'De frente para a outra ponta',
      }),
    ).toBeTruthy();
  });
});

describe('EdgeProperties: onde cada ponta toca o bloco', () => {
  it('mostra os dois lados em português, com as pontas nos pontos de ligação', () => {
    renderProperties();

    const group = screen.getByRole('group', { name: 'Lugar nas bordas' });
    const side = within(group).getByLabelText(SOURCE_SIDE);

    expect(
      within(side)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual([
      'Ponto de ligação do bloco',
      'Em cima',
      'À direita',
      'Embaixo',
      'À esquerda',
    ]);
    expect(side).toHaveProperty('value', 'handle');
    expect(screen.getByLabelText(TARGET_SIDE)).toHaveProperty(
      'value',
      'handle',
    );
    expect(screen.queryByLabelText(SOURCE_POSITION)).toBeNull();
    expect(screen.queryByLabelText(TARGET_POSITION)).toBeNull();
  });

  it('prende a ponta no meio do lado escolhido, num passo próprio do desfazer', () => {
    const updateEdgeAnchor = renderProperties();

    choose(SOURCE_SIDE, 'right');

    expect(updateEdgeAnchor).toHaveBeenCalledWith({
      edgeId: EDGE_ID,
      end: 'source',
      anchor: { side: 'right', at: 0.5 },
      discrete: true,
    });
  });

  it('mantém a posição ao trocar de lado e solta a ponta ao voltar ao ponto de ligação', () => {
    const updateEdgeAnchor = renderProperties({
      anchors: { target: { side: 'left', at: 0.25 } },
    });

    choose(TARGET_SIDE, 'top');
    choose(TARGET_SIDE, 'handle');

    expect(updateEdgeAnchor).toHaveBeenNthCalledWith(1, {
      edgeId: EDGE_ID,
      end: 'target',
      anchor: { side: 'top', at: 0.25 },
      discrete: true,
    });
    expect(updateEdgeAnchor).toHaveBeenNthCalledWith(2, {
      edgeId: EDGE_ID,
      end: 'target',
      anchor: undefined,
      discrete: true,
    });
  });

  it('mostra a posição em porcentagem e explica para que lado ela cresce', () => {
    renderProperties({
      anchors: {
        source: { side: 'bottom', at: 0.75 },
        target: { side: 'left', at: 0.25 },
      },
    });

    expect(screen.getByLabelText(SOURCE_POSITION)).toHaveProperty(
      'value',
      '75',
    );
    expect(screen.getByLabelText(TARGET_POSITION)).toHaveProperty(
      'value',
      '25',
    );
    expect(
      screen.getByText('0 é a ponta esquerda do lado, e 100, a direita.'),
    ).toBeTruthy();
    expect(screen.getByText('0 é o alto do lado, e 100, a base.')).toBeTruthy();
  });

  it.each([
    ['0', 0],
    ['30', 0.3],
    ['100', 1],
  ])('move a ponta ao longo do lado com a posição %s', (typed, at) => {
    const updateEdgeAnchor = renderProperties({
      anchors: { target: { side: 'left', at: 0.25 } },
    });

    choose(TARGET_POSITION, typed);

    expect(updateEdgeAnchor).toHaveBeenCalledWith({
      edgeId: EDGE_ID,
      end: 'target',
      anchor: { side: 'left', at },
    });
  });

  it.each(['', '101', '-1', '12.5'])(
    'segura no campo a posição inválida "%s", avisa e volta à gravada ao sair',
    (typed) => {
      const updateEdgeAnchor = renderProperties({
        anchors: { target: { side: 'left', at: 0.25 } },
      });
      const field = screen.getByLabelText(TARGET_POSITION);

      choose(TARGET_POSITION, typed);

      expect(updateEdgeAnchor).not.toHaveBeenCalled();
      expect(
        screen.getByText('Use um número inteiro de 0 a 100.'),
      ).toBeTruthy();

      fireEvent.blur(field);

      expect(field).toHaveProperty('value', '25');
      expect(
        screen.queryByText('Use um número inteiro de 0 a 100.'),
      ).toBeNull();
    },
  );
});

describe('EdgeProperties: volta de um ciclo sem Laço', () => {
  const back = link({ source: 'check', target: 'back' });
  const first = link({ source: 'start', target: 'back' });
  const cycle = toProcessGraph({
    nodes: [
      block({ id: 'start', type: 'start' }),
      block({ id: 'back', type: 'merge' }),
      block({ id: 'check', type: 'human-task' }),
    ],
    edges: [first, link({ source: 'back', target: 'check' }), back],
  });

  it.each([
    ['fecha a volta', back, 1],
    ['só chega à Convergência', first, 0],
  ])('avisa o teto de voltas na conexão que %s', (_case, edge, notes) => {
    render(
      <EdgeProperties
        edge={edge}
        graph={cycle}
        issues={[]}
        commands={panelCommandsMock()}
      />,
    );

    expect(screen.queryAllByText(/A execução aceita 100 voltas/)).toHaveLength(
      notes,
    );
  });
});
