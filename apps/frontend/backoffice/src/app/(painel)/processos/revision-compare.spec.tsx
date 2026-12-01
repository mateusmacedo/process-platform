import { fireEvent, render, screen, within } from '@testing-library/react';

import type { ProcessVersion } from '@/shared/process/catalog';

import { DOCUMENT_VERSION } from './model/document';
import { serializeDocument } from './model/draft';
import { block } from './model/test-graph';
import { RevisionCompare } from './revision-compare';

function textWith(label: string): string {
  return serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [block({ id: 'review', type: 'task', data: { label } })],
      edges: [],
    },
  });
}

function versionOf(version: number, documentText: string): ProcessVersion {
  return {
    version,
    publishedAt: '2026-11-28T10:00:00.000Z',
    documentText,
    plan: { startId: 'review', steps: [] },
  };
}

const versions = [
  versionOf(1, textWith('Revisar')),
  versionOf(2, textWith('Revisar')),
];

/** Abre a comparação, que começa recolhida atrás do botão. */
function openCompare() {
  fireEvent.click(screen.getByRole('button', { name: 'Comparar revisões' }));
}

describe('RevisionCompare', () => {
  it('compara a última versão com o rascunho salvo e mostra o que mudou', () => {
    render(
      <RevisionCompare
        versions={versions}
        draftText={textWith('Revisar o contrato')}
      />,
    );
    openCompare();

    expect((screen.getByLabelText('Comparar') as HTMLSelectElement).value).toBe(
      '2',
    );
    expect((screen.getByLabelText('com') as HTMLSelectElement).value).toBe(
      'draft',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Comparar' }));

    const blocks = screen.getByRole('region', { name: 'Blocos (1)' });
    expect(within(blocks).getByText('Alterado')).toBeTruthy();
    expect(within(blocks).getByText('Mudou: título')).toBeTruthy();
  });

  it('diz quando as duas revisões têm o mesmo processo', () => {
    render(<RevisionCompare versions={versions} draftText={null} />);
    openCompare();

    expect((screen.getByLabelText('Comparar') as HTMLSelectElement).value).toBe(
      '1',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Comparar' }));

    expect(screen.getByRole('status').textContent).toContain('mesmo processo');
  });

  it('não deixa comparar a revisão com ela mesma e limpa o resultado ao trocar a escolha', () => {
    render(<RevisionCompare versions={versions} draftText={null} />);
    openCompare();
    fireEvent.click(screen.getByRole('button', { name: 'Comparar' }));

    fireEvent.change(screen.getByLabelText('com'), { target: { value: '1' } });

    expect(screen.queryByRole('status')).toBeNull();
    expect(
      (screen.getByRole('button', { name: 'Comparar' }) as HTMLButtonElement)
        .disabled,
    ).toBe(true);
    fireEvent.change(screen.getByLabelText('Comparar'), {
      target: { value: '2' },
    });
    expect(
      (screen.getByRole('button', { name: 'Comparar' }) as HTMLButtonElement)
        .disabled,
    ).toBe(false);
  });

  it('avisa quando uma das revisões está ilegível', () => {
    render(
      <RevisionCompare
        versions={[versionOf(1, '{quebrado')]}
        draftText={textWith('X')}
      />,
    );
    openCompare();

    fireEvent.click(screen.getByRole('button', { name: 'Comparar' }));

    expect(screen.getByRole('alert').textContent).toBe(
      'Não foi possível ler uma das revisões.',
    );
  });

  it('some quando só existe uma revisão', () => {
    const { container } = render(
      <RevisionCompare
        versions={[versions[0] as ProcessVersion]}
        draftText={null}
      />,
    );

    expect(container.textContent).toBe('');
  });
});
