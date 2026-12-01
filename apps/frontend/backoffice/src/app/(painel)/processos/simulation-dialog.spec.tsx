import { fireEvent, render, screen, within } from '@testing-library/react';

import { DOCUMENT_VERSION, type ProcessDocument } from './model/document';
import { block, link } from './model/test-graph';
import { mockReactFlow } from './react-flow-test-setup';
import { SimulationDialog } from './simulation-dialog';

mockReactFlow();

const document: ProcessDocument = {
  version: DOCUMENT_VERSION,
  lanes: [],
  graph: {
    nodes: [
      block({ id: 'start', type: 'start', data: { label: 'Início' } }),
      block({
        id: 'review',
        type: 'task',
        data: {
          label: 'Revisar',
          fields: [
            { id: 'f1', label: 'Parecer', type: 'text', required: true },
          ],
        },
      }),
      block({
        id: 'choice',
        type: 'decision',
        data: {
          label: 'Aprovado?',
          branches: [
            { id: 'yes', label: 'Sim' },
            { id: 'no', label: 'Não' },
          ],
        },
      }),
      block({ id: 'ok', type: 'end', data: { label: 'Aprovado' } }),
      block({ id: 'nok', type: 'end', data: { label: 'Recusado' } }),
    ],
    edges: [
      link({ source: 'start', target: 'review' }),
      link({ source: 'review', target: 'choice' }),
      link({ source: 'choice', target: 'ok', sourceHandle: 'yes' }),
      link({ source: 'choice', target: 'nok', sourceHandle: 'no' }),
    ],
  },
};

function steps(): HTMLElement {
  return screen.getByRole('list', { name: 'Etapas ativas' });
}

describe('SimulationDialog', () => {
  it('ensaia o processo etapa por etapa, com a recusa do motor e o fim', () => {
    render(<SimulationDialog document={document} onClose={vi.fn()} />);

    expect(screen.getByRole('status').textContent).toContain('em andamento');
    fireEvent.click(within(steps()).getByRole('button', { name: 'Concluir' }));
    expect(screen.getByRole('alert')).toBeTruthy();

    fireEvent.change(within(steps()).getByLabelText('Parecer (obrigatório)'), {
      target: { value: 'ok' },
    });
    fireEvent.click(within(steps()).getByRole('button', { name: 'Concluir' }));
    expect(screen.queryByRole('alert')).toBeNull();
    fireEvent.click(
      within(steps()).getByRole('button', { name: 'Seguir: Sim' }),
    );

    expect(screen.getByRole('status').textContent).toContain('Fim do processo');
    expect(screen.queryByRole('list', { name: 'Etapas ativas' })).toBeNull();
  });

  it('recomeça do Início e fecha', () => {
    const onClose = vi.fn();
    render(<SimulationDialog document={document} onClose={onClose} />);
    fireEvent.change(within(steps()).getByLabelText('Parecer (obrigatório)'), {
      target: { value: 'ok' },
    });
    fireEvent.click(within(steps()).getByRole('button', { name: 'Concluir' }));

    fireEvent.click(screen.getByRole('button', { name: 'Recomeçar' }));
    expect(
      within(steps()).getByRole('heading', { name: 'Revisar' }),
    ).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Fechar' }));
    expect(onClose).toHaveBeenCalled();
  });

  it('mostra a recusa quando o desenho não tem Início', () => {
    const empty: ProcessDocument = {
      ...document,
      graph: { nodes: [], edges: [] },
    };

    render(<SimulationDialog document={empty} onClose={vi.fn()} />);

    expect(screen.getByRole('alert').textContent).toBe(
      'O processo não tem um Início válido.',
    );
  });
});
