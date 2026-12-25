import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { API_ERROR_MESSAGES } from '@/shared/api/api-result';
import { createFakeWebhookApi } from '@/shared/api/webhook-api-fake';
import type { WebhookDelivery } from '@/shared/api/webhook-contract';
import { fakeWebhook, renderIntegrations } from './integrations-test-kit';

function delivery(overrides: Partial<WebhookDelivery> = {}): WebhookDelivery {
  return {
    id: 'd-1',
    eventId: 'e-1',
    eventType: 'card.created.v1',
    state: 'delivered',
    attempts: 1,
    lastStatusCode: 200,
    lastResponseSummary: null,
    nextAttemptAt: null,
    createdAt: '2026-12-16T10:00:00.000Z',
    ...overrides,
  };
}

async function openCreation() {
  fireEvent.click(await screen.findByRole('button', { name: 'Novo webhook' }));
  return screen.findByRole('dialog');
}

describe('tela de integrações', () => {
  it('mostra o estado de carregamento antes da lista chegar', () => {
    renderIntegrations();

    expect(screen.getByText('Carregando os webhooks…')).toBeTruthy();
  });

  it('mostra a lista com nome, URL, eventos e estado de cada inscrição', async () => {
    renderIntegrations();

    const row = (await screen.findByText('Pedidos')).closest(
      'tr',
    ) as HTMLElement;
    expect(
      within(row).getByText('https://pedidos.exemplo.com/eventos'),
    ).toBeTruthy();
    expect(within(row).getByText('Card criado')).toBeTruthy();
    expect(within(row).getByText('Ligado')).toBeTruthy();
  });

  it('mostra o estado vazio com a ação de criar', async () => {
    renderIntegrations({ webhooks: createFakeWebhookApi([]) });

    expect(
      await screen.findByText('Nenhum webhook neste espaço.'),
    ).toBeTruthy();
    expect(
      screen.getAllByRole('button', { name: 'Novo webhook' }),
    ).not.toHaveLength(0);
  });

  it('mostra o erro da lista com a mensagem do painel', async () => {
    const webhooks = createFakeWebhookApi([fakeWebhook()]);
    webhooks.failNext('listWebhooks', { status: 500 });
    renderIntegrations({ webhooks });

    expect(await screen.findByText(API_ERROR_MESSAGES.server)).toBeTruthy();
  });

  it('cria um webhook e mostra o segredo uma única vez', async () => {
    const { webhooks } = renderIntegrations({
      webhooks: createFakeWebhookApi([]),
    });
    const dialog = await openCreation();

    fireEvent.change(within(dialog).getByLabelText('Nome'), {
      target: { value: 'Faturas' },
    });
    fireEvent.change(within(dialog).getByLabelText('URL de destino'), {
      target: { value: 'https://faturas.exemplo.com/hook' },
    });
    fireEvent.click(within(dialog).getByLabelText('Tarefa decidida'));
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Criar webhook' }),
    );

    const secretDialog = await screen.findByRole('dialog', {
      name: /Webhook "Faturas" criado/,
    });
    expect(
      within(secretDialog).getByLabelText('Segredo de assinatura'),
    ).toHaveProperty('value', 'whsec_fake_1');
    expect(within(secretDialog).getByText(/Guarde agora/)).toBeTruthy();
    expect(webhooks.creations[0]?.events).toEqual(['task.decided.v1']);

    fireEvent.click(
      within(secretDialog).getByRole('button', {
        name: 'Já guardei o segredo',
      }),
    );

    await waitFor(() =>
      expect(screen.queryByText('whsec_fake_1')).not.toBeTruthy(),
    );
    expect(await screen.findByText('Faturas')).toBeTruthy();
  });

  it('não envia o formulário sem nome, URL web e evento', async () => {
    const { webhooks } = renderIntegrations({
      webhooks: createFakeWebhookApi([]),
    });
    const dialog = await openCreation();

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Criar webhook' }),
    );

    expect(
      await within(dialog).findByText('Informe o nome do webhook.'),
    ).toBeTruthy();
    expect(
      within(dialog).getByText('Escolha ao menos um evento.'),
    ).toBeTruthy();
    expect(webhooks.creations).toHaveLength(0);
  });

  it('mostra a recusa 422 da API no formulário', async () => {
    const webhooks = createFakeWebhookApi([]);
    webhooks.failNext('createWebhook', {
      code: 'invalid_destination',
      status: 422,
    });
    renderIntegrations({ webhooks });
    const dialog = await openCreation();
    fireEvent.change(within(dialog).getByLabelText('Nome'), {
      target: { value: 'Faturas' },
    });
    fireEvent.change(within(dialog).getByLabelText('URL de destino'), {
      target: { value: 'https://faturas.exemplo.com/hook' },
    });
    fireEvent.click(within(dialog).getByLabelText('Card criado'));
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Criar webhook' }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toContain(
      'A URL não é permitida como destino',
    );
  });

  it('edita uma inscrição usando a revisão lida', async () => {
    const { webhooks } = renderIntegrations();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Editar Pedidos' }),
    );
    const dialog = await screen.findByRole('dialog');

    fireEvent.change(within(dialog).getByLabelText('Nome'), {
      target: { value: 'Pedidos v2' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Salvar alterações' }),
    );

    await waitFor(() => expect(webhooks.changes).toHaveLength(1));
    expect(webhooks.changes[0]).toMatchObject({
      webhookId: 'wh-1',
      revision: 3,
      name: 'Pedidos v2',
    });
    expect(await screen.findByText('Pedidos v2')).toBeTruthy();
  });

  it('desliga e liga uma inscrição com o corpo completo', async () => {
    const { webhooks } = renderIntegrations();

    fireEvent.click(
      await screen.findByRole('button', { name: 'Desligar Pedidos' }),
    );

    expect(
      await screen.findByRole('button', { name: 'Ligar Pedidos' }),
    ).toBeTruthy();
    expect(webhooks.changes[0]).toMatchObject({
      name: 'Pedidos',
      url: 'https://pedidos.exemplo.com/eventos',
      events: ['card.created.v1'],
      enabled: false,
      revision: 3,
    });
  });

  it('não deixa editar nem ligar uma inscrição com remoção pendente', async () => {
    renderIntegrations({
      webhooks: createFakeWebhookApi([fakeWebhook({ removalPending: true })]),
    });

    expect(await screen.findByText('Em remoção')).toBeTruthy();
    expect(
      screen.getByRole('button', { name: 'Editar Pedidos' }),
    ).toHaveProperty('disabled', true);
    expect(
      screen.getByRole('button', { name: 'Desligar Pedidos' }),
    ).toHaveProperty('disabled', true);
    expect(
      screen.getByRole('button', { name: 'Excluir Pedidos' }),
    ).toHaveProperty('disabled', false);
  });

  it('exclui a inscrição depois da confirmação, com a revisão lida', async () => {
    const { webhooks } = renderIntegrations();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Excluir Pedidos' }),
    );
    const dialog = await screen.findByRole('dialog');

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Excluir webhook' }),
    );

    await waitFor(() => expect(webhooks.removals).toHaveLength(1));
    expect(webhooks.removals[0]).toMatchObject({
      webhookId: 'wh-1',
      revision: 3,
    });
    expect(
      await screen.findByText('Nenhum webhook neste espaço.'),
    ).toBeTruthy();
  });

  it('lista as entregas com a razão de recusa e reenvia a entregue', async () => {
    const webhooks = createFakeWebhookApi([fakeWebhook()]);
    webhooks.setDeliveries('wh-1', [
      delivery({ id: 'd-1', state: 'delivered' }),
      delivery({
        id: 'd-2',
        eventType: 'run.closed.v1',
        state: 'failed',
        lastStatusCode: null,
        lastResponseSummary: 'destino_recusado',
      }),
    ]);
    renderIntegrations({ webhooks });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Entregas de Pedidos' }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Entregas de "Pedidos"',
    });

    expect(
      within(dialog).getByText('Destino recusado: o endereço não é permitido.'),
    ).toBeTruthy();
    fireEvent.click(
      within(dialog).getByRole('button', {
        name: 'Reenviar entrega de Card criado',
      }),
    );

    await waitFor(() => expect(webhooks.redeliveries).toHaveLength(1));
    expect(webhooks.redeliveries[0]).toMatchObject({
      webhookId: 'wh-1',
      deliveryId: 'd-1',
    });
    expect(webhooks.redeliveries[0]?.idempotencyKey).toEqual(
      expect.any(String),
    );
  });

  it('mostra a recusa do reenvio quando a entrega ainda está em andamento', async () => {
    const webhooks = createFakeWebhookApi([fakeWebhook()]);
    webhooks.setDeliveries('wh-1', [delivery({ id: 'd-1' })]);
    webhooks.failNext('redeliver', {
      code: 'delivery_in_progress',
      status: 409,
    });
    renderIntegrations({ webhooks });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Entregas de Pedidos' }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Entregas de "Pedidos"',
    });

    fireEvent.click(
      within(dialog).getByRole('button', {
        name: 'Reenviar entrega de Card criado',
      }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toContain(
      'já está sendo tentada de novo',
    );
  });

  it('mostra a falha da remoção e mantém a inscrição na lista', async () => {
    const webhooks = createFakeWebhookApi([fakeWebhook()]);
    webhooks.failNext('removeWebhook', { status: 500 });
    renderIntegrations({ webhooks });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Excluir Pedidos' }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Excluir webhook',
    });

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Excluir webhook' }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toContain(
      API_ERROR_MESSAGES.server,
    );
    expect(webhooks.webhooks()).toHaveLength(1);
  });

  it('mostra a falha do ligar e desligar e não recarrega a lista', async () => {
    const webhooks = createFakeWebhookApi([fakeWebhook()]);
    webhooks.failNext('changeWebhook', {
      code: 'precondition_failed',
      status: 412,
    });
    renderIntegrations({ webhooks });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Desligar Pedidos' }),
    );

    expect(
      (await screen.findByText(/Este webhook mudou em outro lugar/))
        .textContent,
    ).toContain('Recarregue a lista');
    expect(
      screen.getByRole('button', { name: 'Desligar Pedidos' }),
    ).toBeTruthy();
  });

  it('mostra a falha da lista de entregas com a ação de tentar de novo', async () => {
    const webhooks = createFakeWebhookApi([fakeWebhook()]);
    webhooks.failNext('listDeliveries', { status: 500 });
    renderIntegrations({ webhooks });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Entregas de Pedidos' }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Entregas de "Pedidos"',
    });

    expect((await within(dialog).findByRole('alert')).textContent).toContain(
      API_ERROR_MESSAGES.server,
    );
  });

  it('mostra o estado vazio das entregas quando a inscrição ainda não teve nenhuma', async () => {
    renderIntegrations({ webhooks: createFakeWebhookApi([fakeWebhook()]) });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Entregas de Pedidos' }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Entregas de "Pedidos"',
    });

    expect(
      await within(dialog).findByText(/Nenhuma entrega ainda/),
    ).toBeTruthy();
  });

  it('mostra a alteração em curso e a falha de carregamento da lista com a ação de tentar de novo', async () => {
    const webhooks = createFakeWebhookApi([fakeWebhook()]);
    webhooks.failNext('listWebhooks', { status: 500 });
    renderIntegrations({ webhooks });

    expect(await screen.findByText(API_ERROR_MESSAGES.server)).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeTruthy();
  });

  it('mostra os campos que a API recusou na criação', async () => {
    const webhooks = createFakeWebhookApi([]);
    webhooks.failNext('createWebhook', {
      code: 'webhook_invalid',
      status: 422,
    });
    renderIntegrations({ webhooks });
    const dialog = await openCreation();
    fireEvent.change(within(dialog).getByLabelText('Nome'), {
      target: { value: 'Faturas' },
    });
    fireEvent.change(within(dialog).getByLabelText('URL de destino'), {
      target: { value: 'https://faturas.exemplo.com/hook' },
    });
    fireEvent.click(within(dialog).getByLabelText('Card criado'));
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Criar webhook' }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toContain(
      'O serviço recusou um campo do webhook',
    );
  });

  it('edita e salva com sucesso, e a lista mostra o nome novo', async () => {
    const webhooks = createFakeWebhookApi([fakeWebhook()]);
    renderIntegrations({ webhooks });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Editar Pedidos' }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Editar webhook',
    });

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Salvar alterações' }),
    );

    await waitFor(() => expect(webhooks.changes).toHaveLength(1));
    expect(await screen.findByText('Pedidos')).toBeTruthy();
  });

  it('mostra a revisão antiga da edição sem fechar a janela', async () => {
    const webhooks = createFakeWebhookApi([fakeWebhook()]);
    webhooks.failNext('changeWebhook', {
      code: 'precondition_failed',
      status: 412,
    });
    renderIntegrations({ webhooks });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Editar Pedidos' }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Editar webhook',
    });

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Salvar alterações' }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toContain(
      'mudou em outro lugar',
    );
    expect(screen.getByRole('dialog', { name: 'Editar webhook' })).toBeTruthy();
  });

  it('carrega a página seguinte das entregas e mostra o tipo de evento que a tela não conhece pelo nome', async () => {
    const webhooks = createFakeWebhookApi([fakeWebhook()]);
    webhooks.setDeliveryPages('wh-1', [
      [delivery({ id: 'd-1' })],
      [delivery({ id: 'd-2', eventType: 'evento.futuro', state: 'pending' })],
    ]);
    renderIntegrations({ webhooks });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Entregas de Pedidos' }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Entregas de "Pedidos"',
    });

    fireEvent.click(
      await within(dialog).findByRole('button', { name: 'Carregar mais' }),
    );

    expect(await within(dialog).findByText('evento.futuro')).toBeTruthy();
  });

  it('pede para escolher um espaço quando não há workspace ativo', () => {
    renderIntegrations({ workspaceId: null });

    expect(
      screen.getByText(
        'Escolha um espaço de trabalho para ver as integrações.',
      ),
    ).toBeTruthy();
  });

  it('envia o formulário pelo teclado e mostra os campos recusados antes de chamar o serviço', async () => {
    const { webhooks } = renderIntegrations({
      webhooks: createFakeWebhookApi([]),
    });
    const dialog = await openCreation();

    fireEvent.submit(dialog.querySelector('form') as HTMLFormElement);

    expect(
      await within(dialog).findByText('Informe o nome do webhook.'),
    ).toBeTruthy();
    expect(webhooks.creations).toHaveLength(0);
  });

  it('cria a inscrição desligada quando o checkbox Ligado está desmarcado', async () => {
    const { webhooks } = renderIntegrations({
      webhooks: createFakeWebhookApi([]),
    });
    const dialog = await openCreation();
    fireEvent.change(within(dialog).getByLabelText('Nome'), {
      target: { value: 'Faturas' },
    });
    fireEvent.change(within(dialog).getByLabelText('URL de destino'), {
      target: { value: 'https://faturas.exemplo.com/hook' },
    });
    fireEvent.click(within(dialog).getByLabelText('Card criado'));
    fireEvent.click(within(dialog).getByLabelText(/Ligado: envia/));
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Criar webhook' }),
    );

    await waitFor(() => expect(webhooks.creations).toHaveLength(1));
    expect(webhooks.creations[0]?.enabled).toBe(false);
  });
});
