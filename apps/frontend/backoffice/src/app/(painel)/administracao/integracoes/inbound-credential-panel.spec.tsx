import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { InboundCreated } from '@/shared/api/inbound-integration-contract';
import { InboundCredentialPanel } from './inbound-credential-panel';

const CREATED: InboundCreated = {
  integration: {
    id: 'in-1',
    name: 'Pedidos',
    kind: 'CREATE_CARD',
    target: { boardId: 'board-1', columnId: 'col-1' },
    enabled: true,
    removalPending: false,
    clientId: 'client-in-1',
    scope: 'inbound/in-1',
    eventsPath: '/v1/inbound/in-1/events',
    revision: 1,
    createdAt: '2026-12-10T10:00:00Z',
    updatedAt: '2026-12-10T10:00:00Z',
  },
  clientSecret: 'segredo-1',
  tokenUrl: 'https://auth.exemplo.com/token',
};

describe('painel da credencial', () => {
  it('mostra o endereço completo quando a origem está configurada', () => {
    render(
      <InboundCredentialPanel
        created={CREATED}
        onDismiss={vi.fn()}
        origin="https://eventos.exemplo.com"
      />,
    );
    expect(
      screen.getByText('https://eventos.exemplo.com/v1/inbound/in-1/events'),
    ).toBeTruthy();
    expect(screen.queryByText(/Caminho relativo/)).toBeNull();
    expect(screen.getByText('segredo-1')).toBeTruthy();
  });

  it('mostra o caminho relativo e a nota quando não há origem', () => {
    render(
      <InboundCredentialPanel
        created={CREATED}
        onDismiss={vi.fn()}
        origin={null}
      />,
    );
    expect(screen.getByText('/v1/inbound/in-1/events')).toBeTruthy();
    expect(screen.getByText(/Caminho relativo/)).toBeTruthy();
  });

  it('marca o segredo e o endereço do token que a repetição não devolve', () => {
    render(
      <InboundCredentialPanel
        created={{ ...CREATED, clientSecret: null, tokenUrl: null }}
        onDismiss={vi.fn()}
        origin={null}
      />,
    );
    expect(screen.getByText('Não veio nesta resposta.')).toBeTruthy();
    expect(screen.getByText('—')).toBeTruthy();
  });

  it('fecha pelo botão de dispensar', () => {
    const onDismiss = vi.fn();
    render(
      <InboundCredentialPanel
        created={CREATED}
        onDismiss={onDismiss}
        origin={null}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Entendi, fechar' }));
    expect(onDismiss).toHaveBeenCalledTimes(1);
  });

  it('mostra o corpo do tipo no exemplo de uso', () => {
    const { container } = render(
      <InboundCredentialPanel
        created={{
          ...CREATED,
          integration: {
            ...CREATED.integration,
            kind: 'SIGNAL_RUN',
            target: null,
          },
        }}
        onDismiss={vi.fn()}
        origin={null}
      />,
    );
    expect(container.textContent).toContain('"runId":"<id da execução>"');
    expect(container.textContent).not.toContain('"title"');
  });
});
