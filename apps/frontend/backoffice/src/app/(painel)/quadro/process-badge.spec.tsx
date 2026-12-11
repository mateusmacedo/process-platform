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

  it('não aparece no card sem processo', () => {
    const card = { id: 'c', title: 'C' };
    const { container } = render(<ProcessBadge card={card} />);

    expect(container.textContent).toBe('');
    expect(hasProcessBadge(card)).toBe(false);
  });
});
