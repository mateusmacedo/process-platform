import { fireEvent, render, screen } from '@testing-library/react';

import { BoardSaveNotice } from './board-save-notice';
import type { SaveActions } from './board-storage';

function actions(): SaveActions {
  return { retry: vi.fn() };
}

describe('BoardSaveNotice', () => {
  it('não mostra nada com tudo gravado ou com a gravação em andamento', () => {
    const { container, rerender } = render(
      <BoardSaveNotice save={{ kind: 'saved' }} actions={actions()} />,
    );
    rerender(
      <BoardSaveNotice save={{ kind: 'pending' }} actions={actions()} />,
    );

    expect(container.textContent).toBe('');
  });

  it('sem a saída, mostra o motivo da falha sem a nova tentativa', () => {
    render(
      <BoardSaveNotice
        save={{ kind: 'failed', message: 'Sem rede.', busy: false }}
      />,
    );

    expect(screen.getByRole('alert').textContent).toContain('Sem rede.');
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('mostra a falha com a nova tentativa', () => {
    const exits = actions();
    render(
      <BoardSaveNotice
        save={{ kind: 'failed', message: 'Sem rede.', busy: false }}
        actions={exits}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(screen.getByRole('alert').textContent).toContain(
      'só valem enquanto esta página estiver aberta. Sem rede.',
    );
    expect(exits.retry).toHaveBeenCalledTimes(1);
  });

  it('trava a nova tentativa enquanto ela corre', () => {
    render(
      <BoardSaveNotice
        save={{ kind: 'failed', message: 'Sem rede.', busy: true }}
        actions={actions()}
      />,
    );

    expect(
      screen.getByRole('button', { name: 'Tentar de novo' }),
    ).toHaveProperty('disabled', true);
  });
});
