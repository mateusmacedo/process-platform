import { render, screen } from '@testing-library/react';
import { ReactFlowProvider } from '@xyflow/react';

import { CanvasActionsProvider } from '../canvas-actions';
import { IssuesProvider } from '../issues-context';
import { mockReactFlow } from '../react-flow-test-setup';
import { BlockNode } from './block-node';
import { symbolClasses } from './symbol-test-kit';

mockReactFlow();

type BlockNodeProps = Parameters<typeof BlockNode>[0];

interface RenderBlockParams {
  readonly type: string;
  readonly data: BlockNodeProps['data'];
}

function renderBlock({ type, data }: RenderBlockParams) {
  const props = { id: 'block', type, data } as unknown as BlockNodeProps;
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
          <BlockNode {...props} />
        </IssuesProvider>
      </CanvasActionsProvider>
    </ReactFlowProvider>,
  );
}

function renderSubprocess(data: BlockNodeProps['data']) {
  return renderBlock({ type: 'subprocess', data });
}

describe('BlockNode do subprocesso', () => {
  it('mostra objetivo, entradas e saídas no bloco', () => {
    renderSubprocess({
      label: 'Cobrança',
      goal: 'Receber o pagamento',
      inputs: 'Pedido aprovado',
      outputs: 'Pagamento confirmado',
    });

    expect(screen.getByText('Receber o pagamento')).toBeTruthy();
    expect(screen.getByText('Entradas').nextElementSibling?.textContent).toBe(
      'Pedido aprovado',
    );
    expect(screen.getByText('Saídas').nextElementSibling?.textContent).toBe(
      'Pagamento confirmado',
    );
  });

  it('não mostra a lista quando entradas e saídas estão vazias', () => {
    renderSubprocess({ label: 'Cobrança', inputs: ' ' });

    expect(screen.queryByText('Entradas')).toBeNull();
  });
});

describe('BlockNode da aprovação', () => {
  it('mostra o aprovador, a entrada e as duas saídas com o nome do parecer', () => {
    renderBlock({
      type: 'approval',
      data: { label: 'Aprovar compra', role: 'Diretoria' },
    });

    expect(screen.getByText('Aprovador: Diretoria')).toBeTruthy();
    expect(screen.getByLabelText('Entrada de Aprovar compra')).toBeTruthy();
    expect(
      screen.getByLabelText('Saída Aprovado de Aprovar compra'),
    ).toBeTruthy();
    expect(
      screen.getByLabelText('Saída Rejeitado de Aprovar compra'),
    ).toBeTruthy();
    expect(screen.queryByLabelText('Saída de Aprovar compra')).toBeNull();
  });
});

describe('BlockNode com prazo de atendimento', () => {
  it('mostra a saída normal e a do prazo expirado na Tarefa humana com prazo', () => {
    renderBlock({
      type: 'human-task',
      data: { label: 'Preencher o pedido', dueIn: { amount: 2, unit: 'days' } },
    });

    expect(screen.getByLabelText('Saída de Preencher o pedido')).toBeTruthy();
    expect(
      screen.getByLabelText('Saída Prazo expirado de Preencher o pedido'),
    ).toBeTruthy();
    expect(screen.getByText('Prazo expirado')).toBeTruthy();
  });

  it('mostra só a saída normal na Tarefa humana sem prazo', () => {
    renderBlock({ type: 'human-task', data: { label: 'Preencher o pedido' } });

    expect(screen.getByLabelText('Saída de Preencher o pedido')).toBeTruthy();
    expect(
      screen.queryByLabelText('Saída Prazo expirado de Preencher o pedido'),
    ).toBeNull();
  });

  it('acrescenta a saída do prazo expirado depois dos pareceres da Aprovação', () => {
    renderBlock({
      type: 'approval',
      data: { label: 'Aprovar compra', dueIn: { amount: 1, unit: 'days' } },
    });

    const outputs = screen
      .getAllByLabelText(/^Saída .* de Aprovar compra$/)
      .map((handle) => handle.getAttribute('aria-label'));
    expect(outputs).toEqual([
      'Saída Aprovado de Aprovar compra',
      'Saída Rejeitado de Aprovar compra',
      'Saída Prazo expirado de Aprovar compra',
    ]);
  });
});

describe('BlockNode na forma da atividade', () => {
  function activityOf(container: HTMLElement): string[] {
    const activity = container.querySelector('.process-activity');
    return [...(activity?.classList ?? [])];
  }

  it.each([
    ['task', 'none'],
    ['human-task', 'corner'],
    ['approval', 'corner'],
    ['automated-task', 'corner'],
    ['send-message', 'corner'],
    ['for-each', 'base'],
  ])('desenha %s como tarefa, com o marcador no lugar %s', (type, place) => {
    const { container } = renderBlock({ type, data: { label: '' } });

    expect(activityOf(container)).toEqual([
      'process-block',
      `process-block--${type}`,
      'process-activity',
      'process-activity--task',
      `process-activity--marker-${place}`,
    ]);
    expect(symbolClasses(container)).toEqual([]);
  });

  it('desenha o subprocesso sem chamada como subprocesso recolhido', () => {
    const { container } = renderSubprocess({ label: 'Cobrança' });

    expect(activityOf(container)).toContain('process-activity--subprocess');
    expect(activityOf(container)).toContain('process-activity--marker-base');
  });

  it('desenha o subprocesso que chama outro processo como atividade de chamada', () => {
    const { container } = renderSubprocess({
      label: 'Cobrança',
      called: { definitionId: 'billing', name: 'Faturamento', version: 2 },
    });

    expect(activityOf(container)).toContain('process-activity--call-activity');
    expect(activityOf(container)).toContain('process-activity--marker-base');
    expect(screen.getByRole('button', { name: 'Abrir Cobrança' })).toBeTruthy();
  });
});
