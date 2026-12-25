import { render, screen } from '@testing-library/react';
import { ReactFlowProvider } from '@xyflow/react';

import { CanvasActionsProvider } from '../canvas-actions';
import { IssuesProvider } from '../issues-context';
import { mockReactFlow } from '../react-flow-test-setup';
import { flatSheet, pageStylesheet } from '../stylesheet-test-kit';
import { GatewayNode } from './gateway-node';
import { symbolClasses } from './symbol-test-kit';

mockReactFlow();

type GatewayNodeProps = Parameters<typeof GatewayNode>[0];

interface RenderGatewayParams {
  readonly type: string;
  readonly data: GatewayNodeProps['data'];
}

function renderGateway({ type, data }: RenderGatewayParams) {
  const props = { id: 'gateway', type, data } as unknown as GatewayNodeProps;
  return render(
    <ReactFlowProvider>
      <CanvasActionsProvider
        value={{
          openSubprocess: vi.fn(),
          requestInsertOnEdge: vi.fn(),
          explainConnection: () => null,
        }}
      >
        <IssuesProvider value={new Map()}>
          <GatewayNode {...props} />
        </IssuesProvider>
      </CanvasActionsProvider>
    </ReactFlowProvider>,
  );
}

describe('GatewayNode', () => {
  it.each([
    ['decision', 'exclusive'],
    ['merge', 'exclusive'],
    ['inclusive-split', 'inclusive'],
    ['inclusive-join', 'inclusive'],
    ['parallel-split', 'parallel'],
    ['parallel-join', 'parallel'],
    ['loop', 'loop'],
  ])('desenha %s no losango, com o marcador %s', (type, marker) => {
    const { container } = renderGateway({ type, data: { label: '' } });

    expect(symbolClasses(container)).toEqual([
      'process-symbol',
      'process-symbol--gateway',
      `process-symbol--marker-${marker}`,
    ]);
  });

  it.each(['merge', 'inclusive-join', 'parallel-join'])(
    'marca o bloco da reunião %s',
    (type) => {
      const { container } = renderGateway({ type, data: { label: '' } });

      expect(container.querySelector('.process-gateway--join')).toBeTruthy();
      expect(container.querySelector('.process-gateway--split')).toBeNull();
    },
  );

  it.each(['decision', 'inclusive-split', 'parallel-split', 'loop'])(
    'não marca %s como reunião',
    (type) => {
      const { container } = renderGateway({ type, data: { label: '' } });

      expect(container.querySelector('.process-gateway--split')).toBeTruthy();
      expect(container.querySelector('.process-gateway--join')).toBeNull();
    },
  );

  it('mostra o tipo, o nome e uma saída para cada ramo', () => {
    renderGateway({
      type: 'decision',
      data: {
        label: 'Aprovado?',
        branches: [
          { id: 'yes', label: 'Sim' },
          { id: 'no', label: 'Não' },
        ],
      },
    });

    expect(screen.getByText('Decisão exclusiva')).toBeTruthy();
    expect(screen.getByText('Aprovado?')).toBeTruthy();
    expect(screen.getByLabelText('Ramo Sim de Aprovado?')).toBeTruthy();
    expect(screen.getByLabelText('Ramo Não de Aprovado?')).toBeTruthy();
  });
});

describe('GatewayNode: borda', () => {
  const notation = flatSheet('_process-notation.scss');
  const shapes = flatSheet('_process-shapes.scss');
  let stylesheet: HTMLStyleElement;

  beforeEach(() => {
    stylesheet = pageStylesheet({ rules: [notation] });
    document.head.append(stylesheet);
  });

  afterEach(() => {
    stylesheet.remove();
  });

  it.each([
    'decision',
    'merge',
    'inclusive-split',
    'inclusive-join',
    'parallel-split',
    'parallel-join',
    'loop',
  ])('desenha o losango de %s com uma linha fina nos quatro lados', (type) => {
    const { container } = renderGateway({ type, data: { label: '' } });
    const diamond = container.querySelector(
      '.process-gateway .process-symbol__diamond',
    ) as HTMLElement;

    const style = getComputedStyle(diamond);

    expect([
      style.borderTopStyle,
      style.borderRightStyle,
      style.borderBottomStyle,
      style.borderLeftStyle,
    ]).toEqual(['solid', 'solid', 'solid', 'solid']);
    expect([
      style.borderTopWidth,
      style.borderRightWidth,
      style.borderBottomWidth,
      style.borderLeftWidth,
    ]).toEqual(['1px', '1px', '1px', '1px']);
  });

  it('não tem na folha de estilo uma borda própria para as reuniões', () => {
    const joinRules = shapes.match(/\.process-gateway--join[^}]*\}/g) ?? [];

    expect(joinRules).toHaveLength(1);
    expect(joinRules[0]).not.toContain('border');
  });
});
