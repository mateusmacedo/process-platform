import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { WebhookDelivery } from '@/shared/api/webhook-contract';
import { deliveryResultText, isRedeliverable } from './webhook-delivery-view';
import { WebhookSecretDialog } from './webhook-secret-dialog';

function delivery(overrides: Partial<WebhookDelivery>): WebhookDelivery {
  return {
    id: 'd-1',
    eventId: 'e-1',
    eventType: 'card.created.v1',
    state: 'failed',
    attempts: 1,
    lastStatusCode: null,
    lastResponseSummary: null,
    nextAttemptAt: null,
    createdAt: '2026-12-16T10:00:00.000Z',
    ...overrides,
  };
}

describe('resultado de uma entrega', () => {
  it('traduz cada razão de recusa do integration', () => {
    expect(
      deliveryResultText(delivery({ lastResponseSummary: 'destino_recusado' })),
    ).toBe('Destino recusado: o endereço não é permitido.');
    expect(
      deliveryResultText(
        delivery({ lastResponseSummary: 'inscricao_desligada' }),
      ),
    ).toBe('Cancelada: a inscrição estava desligada.');
    expect(
      deliveryResultText(
        delivery({ lastResponseSummary: 'inscricao_removida' }),
      ),
    ).toBe('Cancelada: a inscrição foi removida.');
  });

  it('mostra o resumo cru quando não é uma razão conhecida, e um traço sem resumo', () => {
    expect(
      deliveryResultText(
        delivery({ lastResponseSummary: 'timeout após 10 s' }),
      ),
    ).toBe('timeout após 10 s');
    expect(deliveryResultText(delivery({ lastResponseSummary: null }))).toBe(
      '—',
    );
  });

  it('reenvia só a entrega já terminada, entregue ou que falhou', () => {
    expect(isRedeliverable(delivery({ state: 'delivered' }))).toBe(true);
    expect(isRedeliverable(delivery({ state: 'failed' }))).toBe(true);
    expect(isRedeliverable(delivery({ state: 'pending' }))).toBe(false);
    expect(isRedeliverable(delivery({ state: 'in_progress' }))).toBe(false);
  });
});

describe('janela do segredo', () => {
  it('avisa que o segredo não pode ser mostrado de novo quando a repetição não o devolve', () => {
    render(
      <WebhookSecretDialog
        onClose={() => undefined}
        secret={null}
        webhookName="Pedidos"
      />,
    );

    expect(screen.getByRole('alert').textContent).toContain(
      'não pode ser mostrado de novo',
    );
    expect(screen.queryByLabelText('Segredo de assinatura')).toBeNull();
  });

  it('mostra o segredo com o aviso de guardar agora, e copia para a área de transferência', async () => {
    const writeText = vi.fn(async () => undefined);
    Object.defineProperty(navigator, 'clipboard', {
      value: { writeText },
      configurable: true,
    });
    render(
      <WebhookSecretDialog
        onClose={() => undefined}
        secret="whsec_teste"
        webhookName="Pedidos"
      />,
    );

    expect(screen.getByText(/não será mostrado de novo/)).toBeTruthy();
    screen.getByRole('button', { name: 'Copiar' }).click();

    expect(writeText).toHaveBeenCalledWith('whsec_teste');
  });

  it('avisa quando a cópia falha, sem sumir com o segredo', async () => {
    const writeText = vi.fn(async () => {
      throw new Error('negado');
    });
    Object.defineProperty(navigator, 'clipboard', {
      value: { writeText },
      configurable: true,
    });
    render(
      <WebhookSecretDialog
        onClose={() => undefined}
        secret="whsec_teste"
        webhookName="Pedidos"
      />,
    );

    screen.getByRole('button', { name: 'Copiar' }).click();

    expect(await screen.findByText(/Não foi possível copiar/)).toBeTruthy();
    expect(screen.getByLabelText('Segredo de assinatura')).toBeTruthy();
  });
});
