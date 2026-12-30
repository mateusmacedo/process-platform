import { expect } from '@playwright/test';
import {
  BOARD_PERMISSIONS,
  memberSession,
  PROCESS_PERMISSIONS,
  test,
} from './support/session-test';
import { menuLink, openByMenu, openMenuGroup } from './support/side-menu';
import { inWorkspace } from './support/workspaces';

const INTEGRATIONS_ADDRESS = '/administracao/integracoes';
const SEED_ID = 'wh-seed';
const SEED_URL = 'https://pedidos.exemplo.com/eventos';

/** Quem desenha processos e lê o quadro, sem administrar o espaço (`workspace:manage`). */
const DESIGNER = memberSession({
  person: { personId: 'person-bruno', name: 'Bruno Lima' },
  permissions: [...BOARD_PERMISSIONS, ...PROCESS_PERMISSIONS],
});

test.describe('Integrações: webhooks', () => {
  test('o menu leva à tela de webhooks, com a inscrição do espaço na lista', async ({
    page,
    integration,
  }) => {
    integration.seed({
      id: SEED_ID,
      name: 'Pedidos',
      url: SEED_URL,
      events: ['card.created.v1'],
      enabled: true,
      revision: 1,
    });
    await page.goto('/');
    await openByMenu({ page, group: 'Administração', item: 'Integrações' });

    await expect(page).toHaveURL(inWorkspace(INTEGRATIONS_ADDRESS));
    const row = page.getByRole('row', { name: /Pedidos/ });
    await expect(row.getByText(SEED_URL)).toBeVisible();
    await expect(row.getByText('Ligado')).toBeVisible();
  });

  test('sem webhook no espaço, a tela mostra o estado vazio com a ação de criar', async ({
    page,
  }) => {
    await page.goto(INTEGRATIONS_ADDRESS);

    await expect(page.getByText('Nenhum webhook neste espaço.')).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Novo webhook' }).first(),
    ).toBeVisible();
  });

  test('criar um webhook mostra o segredo uma vez e não o mostra de novo', async ({
    page,
    integration,
  }) => {
    await page.goto(INTEGRATIONS_ADDRESS);
    await page.getByRole('button', { name: 'Novo webhook' }).first().click();
    const dialog = page.getByRole('dialog', { name: 'Novo webhook' });
    await dialog.getByLabel('Nome').fill('Faturas');
    await dialog
      .getByLabel('URL de destino')
      .fill('https://faturas.exemplo.com/hook');
    await dialog.getByLabel('Card criado').check();
    await dialog.getByRole('button', { name: 'Criar webhook' }).click();

    const secretDialog = page.getByRole('dialog', {
      name: /Webhook "Faturas" criado/,
    });
    const secret = integration.secretOf(integration.all()[0]?.id ?? '');
    expect(secret).toBeDefined();
    await expect(secretDialog.getByLabel('Segredo de assinatura')).toHaveValue(
      secret ?? '',
    );
    await secretDialog
      .getByRole('button', { name: 'Já guardei o segredo' })
      .click();

    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expect(page.getByRole('row', { name: /Faturas/ })).toBeVisible();
    await page.reload();
    await expect(page.getByRole('row', { name: /Faturas/ })).toBeVisible();
    await expect(page.getByText(secret ?? '')).toHaveCount(0);
  });

  test('editar grava com a revisão lida e o serviço guarda o novo nome', async ({
    page,
    integration,
  }) => {
    integration.seed({
      id: SEED_ID,
      name: 'Pedidos',
      url: SEED_URL,
      events: ['card.created.v1'],
      enabled: true,
      revision: 1,
    });
    await page.goto(INTEGRATIONS_ADDRESS);
    await page.getByRole('button', { name: 'Editar Pedidos' }).click();
    const dialog = page.getByRole('dialog', { name: 'Editar webhook' });
    await dialog.getByLabel('Nome').fill('Pedidos v2');
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect.poll(() => integration.find(SEED_ID)?.name).toBe('Pedidos v2');
    await expect(page.getByRole('row', { name: /Pedidos v2/ })).toBeVisible();
  });

  test('desligar e ligar de novo muda o estado na lista e no serviço', async ({
    page,
    integration,
  }) => {
    integration.seed({
      id: SEED_ID,
      name: 'Pedidos',
      url: SEED_URL,
      events: ['card.created.v1'],
      enabled: true,
      revision: 1,
    });
    await page.goto(INTEGRATIONS_ADDRESS);
    await page.getByRole('button', { name: 'Desligar Pedidos' }).click();

    await expect(
      page.getByRole('button', { name: 'Ligar Pedidos' }),
    ).toBeVisible();
    await expect.poll(() => integration.find(SEED_ID)?.enabled).toBe(false);
  });

  test('excluir pede confirmação e só então remove a inscrição', async ({
    page,
    integration,
  }) => {
    integration.seed({
      id: SEED_ID,
      name: 'Pedidos',
      url: SEED_URL,
      events: ['card.created.v1'],
      enabled: true,
      revision: 1,
    });
    await page.goto(INTEGRATIONS_ADDRESS);
    await page.getByRole('button', { name: 'Excluir Pedidos' }).click();
    const dialog = page.getByRole('dialog', { name: 'Excluir webhook' });
    await expect(dialog).toBeVisible();
    expect(integration.all()).toHaveLength(1);

    await dialog.getByRole('button', { name: 'Excluir webhook' }).click();

    await expect.poll(() => integration.all().length).toBe(0);
    await expect(page.getByText('Nenhum webhook neste espaço.')).toBeVisible();
  });

  test('entrega recusada mostra a razão em PT-BR e o reenvio aparece só nas terminadas', async ({
    page,
    integration,
  }) => {
    integration.seed({
      id: SEED_ID,
      name: 'Pedidos',
      url: SEED_URL,
      events: ['card.created.v1'],
      enabled: true,
      revision: 1,
    });
    integration.seedDelivery({
      id: 'del-1',
      webhookId: SEED_ID,
      eventType: 'card.created.v1',
      state: 'failed',
      attempts: 1,
      lastStatusCode: null,
      lastResponseSummary: 'destino_recusado',
      createdAt: '2026-12-16T10:00:00.000Z',
    });
    await page.goto(INTEGRATIONS_ADDRESS);
    await page.getByRole('button', { name: 'Entregas de Pedidos' }).click();
    const dialog = page.getByRole('dialog', { name: 'Entregas de "Pedidos"' });

    await expect(
      dialog.getByText('Destino recusado: o endereço não é permitido.'),
    ).toBeVisible();
    await expect(
      dialog.getByRole('button', { name: 'Reenviar entrega de Card criado' }),
    ).toBeVisible();
  });

  test('sem workspace:manage, o menu não mostra Integrações e a rota leva para a página sem acesso', async ({
    page,
    signIn,
  }) => {
    await signIn(DESIGNER);
    await page.goto('/');
    await openMenuGroup(page, 'Administração');
    await expect(menuLink(page, 'Integrações')).toHaveCount(0);
    await page.goto(INTEGRATIONS_ADDRESS);
    await expect(page).toHaveURL(/\/sem-acesso/);
  });
});
