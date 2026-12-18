import { expect } from '@playwright/test';
import {
  INBOUND_LIMIT,
  type StoredReception,
} from './support/integration-service/inbound-world';
import {
  BOARD_PERMISSIONS,
  memberSession,
  PROCESS_PERMISSIONS,
  test,
} from './support/session-test';
import { menuLink, openMenuGroup } from './support/side-menu';

const INTEGRATIONS_ADDRESS = '/administracao/integracoes';
const SEED_ID = 'in-seed';
const SEED_NAME = 'Pedidos';
const MAIN_BOARD = 'Quadro principal';

/** Quem desenha processos e lê o quadro, sem administrar o espaço (`workspace:manage`). */
const DESIGNER = memberSession({
  person: { personId: 'person-bruno', name: 'Bruno Lima' },
  permissions: [...BOARD_PERMISSIONS, ...PROCESS_PERMISSIONS],
});

/** Uma recepção de teste; a lista do serviço vai da mais recente para a mais antiga. */
function reception(
  index: number,
  overrides: Partial<StoredReception> = {},
): StoredReception {
  return {
    receivedAt: `2026-12-18T09:${String(index).padStart(2, '0')}:00.000Z`,
    senderKey: 'erp',
    outcome: 'ACCEPTED',
    reason: null,
    kind: 'CREATE_CARD',
    summary: `Pedido ${index}`,
    ...overrides,
  };
}

async function openEntries(
  page: import('@playwright/test').Page,
): Promise<void> {
  await page.goto(INTEGRATIONS_ADDRESS);
  await page.getByRole('tab', { name: 'Entradas' }).click();
}

test.describe('Integrações: entradas', () => {
  test('a aba lista as integrações com o destino pelo nome do quadro e da coluna', async ({
    page,
    integration,
  }) => {
    integration.inbound.seed({
      id: SEED_ID,
      name: SEED_NAME,
      kind: 'CREATE_CARD',
      target: { boardId: 'board-1', columnId: 'doing' },
      enabled: true,
    });
    await openEntries(page);
    const row = page.getByRole('row', { name: /Pedidos/ });
    await expect(row.getByText('Cria cartão')).toBeVisible();
    await expect(row.getByText(`${MAIN_BOARD} / Em andamento`)).toBeVisible();
    await expect(row.getByText('Ligada')).toBeVisible();
  });

  test('criar um cartão mostra a credencial uma vez e não a mostra depois de fechar', async ({
    page,
    integration,
  }) => {
    await openEntries(page);
    await page.getByRole('button', { name: 'Nova integração' }).click();
    const dialog = page.getByRole('dialog', {
      name: 'Nova integração de entrada',
    });
    await dialog.getByLabel('Nome').fill('Pedidos do site');
    await dialog.getByLabel('Quadro').selectOption('board-1');
    await dialog.getByLabel('Coluna').selectOption('todo');
    await dialog.getByRole('button', { name: 'Criar integração' }).click();

    const credential = page.getByRole('region', {
      name: 'Credencial de "Pedidos do site"',
    });
    await expect(credential).toBeVisible();
    const secret = integration.inbound.secretOf(
      integration.inbound.all()[0]?.id ?? '',
    );
    expect(secret).toBeDefined();
    await expect(
      credential.getByText(secret ?? '', { exact: true }),
    ).toBeVisible();
    await expect(
      credential.getByText('Caminho relativo', { exact: false }),
    ).toBeVisible();

    await credential.getByRole('button', { name: 'Entendi, fechar' }).click();
    await expect(
      page.getByRole('region', { name: /Credencial de/ }),
    ).toHaveCount(0);
    await page.reload();
    await page.getByRole('tab', { name: 'Entradas' }).click();
    await expect(
      page.getByRole('row', { name: /Pedidos do site/ }),
    ).toBeVisible();
    await expect(page.getByText(secret ?? '')).toHaveCount(0);
  });

  test('sinal de execução não pede quadro e não leva alvo ao serviço', async ({
    page,
    integration,
  }) => {
    await openEntries(page);
    await page.getByRole('button', { name: 'Nova integração' }).click();
    const dialog = page.getByRole('dialog', {
      name: 'Nova integração de entrada',
    });
    await dialog.getByLabel('Nome').fill('Aprovação');
    await dialog.getByLabel('Tipo').selectOption('SIGNAL_RUN');
    await expect(dialog.getByLabel('Quadro')).toHaveCount(0);
    await dialog.getByRole('button', { name: 'Criar integração' }).click();
    await expect(
      page.getByRole('region', { name: 'Credencial de "Aprovação"' }),
    ).toBeVisible();
    expect(integration.inbound.all()[0]).toMatchObject({
      kind: 'SIGNAL_RUN',
      target: null,
    });
  });

  test('desligar e ligar de novo muda o estado na lista e no serviço', async ({
    page,
    integration,
  }) => {
    integration.inbound.seed({
      id: SEED_ID,
      name: SEED_NAME,
      kind: 'CREATE_CARD',
      target: { boardId: 'board-1', columnId: 'todo' },
      enabled: true,
    });
    await openEntries(page);
    await page
      .getByRole('button', { name: 'Desligar integração Pedidos' })
      .click();
    await expect(
      page.getByRole('button', { name: 'Ligar integração Pedidos' }),
    ).toBeVisible();
    await expect
      .poll(() => integration.inbound.find(SEED_ID)?.enabled)
      .toBe(false);
    await page
      .getByRole('button', { name: 'Ligar integração Pedidos' })
      .click();
    await expect
      .poll(() => integration.inbound.find(SEED_ID)?.enabled)
      .toBe(true);
  });

  test('revogar pede confirmação e só então tira a integração', async ({
    page,
    integration,
  }) => {
    integration.inbound.seed({
      id: SEED_ID,
      name: SEED_NAME,
      kind: 'CREATE_CARD',
      target: { boardId: 'board-1', columnId: 'todo' },
      enabled: true,
    });
    await openEntries(page);
    await page
      .getByRole('button', { name: 'Revogar integração Pedidos' })
      .click();
    const dialog = page.getByRole('dialog', { name: 'Revogar integração' });
    await expect(
      dialog.getByText('Os eventos já aceitos continuam aceitos.'),
    ).toBeVisible();
    expect(integration.inbound.all()).toHaveLength(1);
    await dialog.getByRole('button', { name: 'Revogar integração' }).click();
    await expect.poll(() => integration.inbound.all().length).toBe(0);
    await expect(
      page.getByText('Nenhuma integração de entrada neste espaço.'),
    ).toBeVisible();
  });

  test('o limite de integrações desabilita a criação e explica o motivo', async ({
    page,
    integration,
  }) => {
    for (let index = 0; index < INBOUND_LIMIT; index += 1) {
      integration.inbound.seed({
        id: `in-limit-${index}`,
        name: `Integração ${index}`,
        kind: 'SIGNAL_RUN',
        target: null,
        enabled: true,
      });
    }
    await openEntries(page);
    await expect(
      page.getByRole('button', { name: 'Nova integração' }),
    ).toBeDisabled();
    await expect(page.getByText(/o limite/)).toBeVisible();
  });

  test('as recepções vêm da mais recente e "Carregar mais" traz a página seguinte', async ({
    page,
    integration,
  }) => {
    integration.inbound.seed({
      id: SEED_ID,
      name: SEED_NAME,
      kind: 'CREATE_CARD',
      target: { boardId: 'board-1', columnId: 'todo' },
      enabled: true,
    });
    // NOTE: a página do serviço tem 20 itens; o vigésimo primeiro só aparece com "Carregar mais".
    const items = Array.from({ length: INBOUND_LIMIT + 1 }, (_, index) =>
      index === INBOUND_LIMIT
        ? reception(index, {
            outcome: 'REJECTED',
            reason: 'sem espera',
            kind: 'SIGNAL_RUN',
            summary: null,
          })
        : reception(index),
    );
    integration.inbound.seedReceptions(SEED_ID, items);
    await openEntries(page);
    await page
      .getByRole('button', { name: 'Ver recepções de Pedidos' })
      .click();
    const dialog = page.getByRole('dialog', { name: 'Recepções de "Pedidos"' });
    await expect(dialog.locator('tbody tr')).toHaveCount(INBOUND_LIMIT);
    await expect(dialog.getByText('sem espera')).toHaveCount(0);
    await dialog.getByRole('button', { name: 'Carregar mais' }).click();
    await expect(dialog.locator('tbody tr')).toHaveCount(INBOUND_LIMIT + 1);
    await expect(dialog.getByText('sem espera')).toBeVisible();
    await expect(dialog.getByText('Recusada')).toBeVisible();
    await expect(
      dialog.getByRole('cell', { name: 'Sinaliza execução' }),
    ).toBeVisible();
  });

  test('a recusa do serviço na criação aparece na janela com o texto em PT-BR', async ({
    page,
    integration,
  }) => {
    integration.inbound.refuseNext('create', {
      status: 422,
      code: 'inbound_integration_invalid',
      message: 'nome inválido',
    });
    await openEntries(page);
    await page.getByRole('button', { name: 'Nova integração' }).click();
    const dialog = page.getByRole('dialog', {
      name: 'Nova integração de entrada',
    });
    await dialog.getByLabel('Nome').fill('Pedidos');
    await dialog.getByLabel('Quadro').selectOption('board-1');
    await dialog.getByLabel('Coluna').selectOption('todo');
    await dialog.getByRole('button', { name: 'Criar integração' }).click();
    await expect(
      dialog.getByText(
        'O serviço recusou um campo da integração. Confira o nome e o alvo.',
      ),
    ).toBeVisible();
    expect(integration.inbound.all()).toHaveLength(0);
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
