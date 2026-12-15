import { render, screen } from '@testing-library/react';

import { RealtimeNote } from './realtime-note';

describe('RealtimeNote', () => {
  it('mostra "Reconectando…" enquanto a conexão tenta voltar', () => {
    render(<RealtimeNote status="reconnecting" />);

    expect(screen.getByRole('status').textContent).toBe('Reconectando…');
  });

  it('avisa quando a conexão fechou de vez', () => {
    render(<RealtimeNote status="closed" />);

    expect(screen.getByRole('status').textContent).toContain(
      'Atualização automática indisponível',
    );
  });

  it.each(['connecting', 'open'] as const)(
    'não mostra nada com a conexão %s',
    (status) => {
      render(<RealtimeNote status={status} />);

      expect(screen.queryByRole('status')).toBeNull();
    },
  );
});
