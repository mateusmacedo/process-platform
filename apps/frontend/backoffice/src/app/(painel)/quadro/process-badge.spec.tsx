import { render, screen } from '@testing-library/react';

import { hasProcessBadge, ProcessBadge } from './process-badge';

describe('ProcessBadge', () => {
  it('diz o processo em curso, o início pendente e a etapa delegada', () => {
    const { rerender } = render(
      <ProcessBadge
        card={{ id: 'a', title: 'A', run: { runId: 'r', startPending: false } }}
      />,
    );
    expect(screen.getByText('Processo em curso')).toBeTruthy();

    rerender(
      <ProcessBadge
        card={{ id: 'a', title: 'A', run: { runId: 'r', startPending: true } }}
      />,
    );
    expect(screen.getByText('Início do processo pendente')).toBeTruthy();

    rerender(
      <ProcessBadge card={{ id: 'b', title: 'B', delegatedTaskId: 'r.a-1' }} />,
    );
    expect(screen.getByText('Etapa delegada')).toBeTruthy();
  });

  it('diz a espera por vaga no lugar do processo em curso, e o prazo vencido', () => {
    const wait = {
      columnId: 'doing',
      milestone: 'Em análise',
      runId: 'r',
      since: '2026-12-12T10:00:00Z',
      deadline: '2026-12-13T10:00:00Z',
      state: 'waiting' as const,
    };
    const run = { runId: 'r', startPending: false };
    const { rerender } = render(
      <ProcessBadge card={{ id: 'a', title: 'A', run, capacityWait: wait }} />,
    );
    expect(screen.getByText('Aguardando vaga')).toBeTruthy();
    expect(screen.queryByText('Processo em curso')).toBeNull();

    rerender(
      <ProcessBadge
        card={{
          id: 'a',
          title: 'A',
          run,
          capacityWait: { ...wait, state: 'expired' },
        }}
      />,
    );
    expect(screen.getByText('Vaga não abriu no prazo')).toBeTruthy();
  });

  it('não aparece no card sem processo', () => {
    const card = { id: 'c', title: 'C' };
    const { container } = render(<ProcessBadge card={card} />);

    expect(container.textContent).toBe('');
    expect(hasProcessBadge(card)).toBe(false);
  });
});
