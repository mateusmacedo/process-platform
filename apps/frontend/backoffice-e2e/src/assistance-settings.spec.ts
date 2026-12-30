import { expect, type Page } from '@playwright/test';

import {
  LEGAL_ADDRESS,
  LEGAL_ID,
  LEGAL_NAME,
  legalWorkspace,
} from './support/access-seeds';
import type { AccessWorld } from './support/access-service/access-world';
import { E2E_PERSON } from './support/board-service/baseline';
import { test } from './support/session-test';

const TURN_OFF_TITLE = 'Desligar a operação assistida';
const SAVED_TOAST = 'Operação assistida atualizada.';
const NEAR_LIMIT = 'Mais de 80% do teto do mês já foi usado.';
const NO_SPEND = 'O teto e o gasto do mês não puderam ser lidos agora.';
const REFUSED = 'Você não tem permissão para isso neste espaço.';
const ON = { enabled: true, provider: 'anthropic' } as const;

function spendOf(spendCommittedMicrosUsd: number) {
  return {
    spendLimitMicrosUsd: 50_000_000,
    spendCommittedMicrosUsd,
    spendMonth: '2026-12',
  };
}

function cardOf(page: Page) {
  const region = page.getByRole('region', {
    name: 'Operação assistida',
    exact: true,
  });
  return {
    region,
    enabled: region.getByRole('checkbox', {
      name: 'Ligar a operação assistida neste espaço',
    }),
    provider: region.getByRole('combobox', { name: 'Fornecedor' }),
    save: region.getByRole('button', { name: 'Salvar' }),
    bar: region.getByRole('progressbar', {
      name: 'Gasto do mês em relação ao teto',
    }),
  };
}

async function openSpace(page: Page, access: AccessWorld): Promise<void> {
  access.seedWorkspace(legalWorkspace());
  await page.goto(LEGAL_ADDRESS);
}

test.describe('operação assistida: ligar, trocar e desligar', () => {
  test('liga, escolhe o fornecedor e grava', async ({
    page,
    access,
    assistance,
  }) => {
    await openSpace(page, access);
    const card = cardOf(page);
    await expect(card.enabled).not.toBeChecked();
    await expect(card.save).toBeDisabled();

    await card.enabled.check();
    await expect(card.save).toBeDisabled();
    await card.provider.selectOption('openai');
    await card.save.click();

    await expect(page.getByText(SAVED_TOAST)).toBeVisible();
    await expect(card.enabled).toBeChecked();
    await expect(card.provider).toHaveValue('openai');
    await expect(card.save).toBeDisabled();
    expect(assistance.writes).toEqual([
      {
        workspaceId: LEGAL_ID,
        enabled: true,
        provider: 'openai',
        revision: 1,
        idempotencyKey: expect.any(String),
      },
    ]);
  });

  test('troca o fornecedor sem pedir confirmação', async ({
    page,
    access,
    assistance,
  }) => {
    assistance.seedSettings(LEGAL_ID, ON);
    assistance.seedPending(LEGAL_ID, ['suggestion-1']);
    await openSpace(page, access);
    const card = cardOf(page);
    await expect(card.provider).toHaveValue('anthropic');

    await card.provider.selectOption('openai');
    await card.save.click();

    await expect
      .poll(() => assistance.settings(LEGAL_ID))
      .toEqual({ enabled: true, provider: 'openai', revision: 2 });
    await expect(page.getByRole('dialog')).toHaveCount(0);
  });

  test('desliga direto quando não há pedido em andamento', async ({
    page,
    access,
    assistance,
  }) => {
    assistance.seedSettings(LEGAL_ID, ON);
    await openSpace(page, access);
    const card = cardOf(page);

    await card.enabled.uncheck();
    await card.save.click();

    await expect
      .poll(() => assistance.settings(LEGAL_ID))
      .toEqual({ enabled: false, provider: 'anthropic', revision: 2 });
    await expect(page.getByRole('dialog')).toHaveCount(0);
  });

  test('confirma antes de desligar com pedidos em andamento, e cancelar não grava', async ({
    page,
    access,
    assistance,
  }) => {
    assistance.seedSettings(LEGAL_ID, ON);
    assistance.seedPending(LEGAL_ID, ['suggestion-1', 'suggestion-2']);
    await openSpace(page, access);
    const card = cardOf(page);
    const dialog = page.getByRole('dialog', { name: TURN_OFF_TITLE });

    await card.enabled.uncheck();
    await card.save.click();
    await expect(dialog).toContainText(
      'Há 2 pedidos em andamento. Desligar encerra o que ainda não tem resposta.',
    );
    await dialog.getByRole('button', { name: 'Cancelar' }).click();

    await expect(dialog).toHaveCount(0);
    expect(assistance.writes).toEqual([]);

    await card.save.click();
    await dialog.getByRole('button', { name: 'Desligar', exact: true }).click();

    await expect(dialog).toHaveCount(0);
    await expect(card.enabled).not.toBeChecked();
    expect(assistance.settings(LEGAL_ID).enabled).toBe(false);
  });

  test('sem conseguir listar os pedidos, avisa e deixa desligar', async ({
    page,
    access,
    assistance,
  }) => {
    assistance.seedSettings(LEGAL_ID, ON);
    assistance.loseSuggestionList(LEGAL_ID);
    await openSpace(page, access);
    const card = cardOf(page);
    const dialog = page.getByRole('dialog', { name: TURN_OFF_TITLE });

    await card.enabled.uncheck();
    await card.save.click();
    await expect(dialog).toContainText(
      'Não foi possível conferir os pedidos em andamento. Pode haver pedidos em andamento, e desligar os encerra.',
    );
    await dialog.getByRole('button', { name: 'Desligar', exact: true }).click();

    await expect(card.enabled).not.toBeChecked();
    expect(assistance.settings(LEGAL_ID).enabled).toBe(false);
  });

  test('a revisão mudada por outra pessoa avisa, relê e a nova tentativa grava', async ({
    page,
    access,
    assistance,
  }) => {
    await openSpace(page, access);
    const card = cardOf(page);
    await expect(card.enabled).not.toBeChecked();
    assistance.changeElsewhere(LEGAL_ID, { enabled: true, provider: 'openai' });

    await card.enabled.check();
    await card.provider.selectOption('anthropic');
    await card.save.click();

    await expect(card.region.getByRole('alert')).toContainText(
      'Outra pessoa mudou a configuração depois que você a abriu.',
    );
    await expect(card.provider).toHaveValue('openai');
    expect(assistance.writes).toEqual([]);

    await card.provider.selectOption('anthropic');
    await card.save.click();

    await expect
      .poll(() => assistance.settings(LEGAL_ID))
      .toEqual({ enabled: true, provider: 'anthropic', revision: 2 });
    await expect(card.region.getByRole('alert')).toHaveCount(0);
  });
});

test.describe('operação assistida: permissão', () => {
  const WITHOUT_MANAGEMENT = [
    { who: 'quem só lê', permissions: ['boards:read', 'processes:read'] },
    { who: 'quem não tem permissão nenhuma', permissions: [] },
  ];

  for (const { who, permissions } of WITHOUT_MANAGEMENT) {
    test(`${who} não vê o cartão, e a tela não pede a configuração`, async ({
      page,
      access,
      assistance,
    }) => {
      access.seedWorkspace(legalWorkspace({ permissions }));
      await page.goto(LEGAL_ADDRESS);

      await expect(
        page.getByRole('heading', { level: 1, name: LEGAL_NAME }),
      ).toBeVisible();
      await expect(page.getByRole('tab', { name: 'Membros' })).toBeVisible();
      await expect(cardOf(page).region).toHaveCount(0);
      expect(assistance.reads).toEqual([]);
    });
  }

  test('a recusa do serviço na leitura aparece no cartão, sem o formulário', async ({
    page,
    access,
    grants,
  }) => {
    grants.revoke({ personId: E2E_PERSON.personId, workspaceId: LEGAL_ID });
    await openSpace(page, access);
    const card = cardOf(page);

    await expect(card.region.getByRole('alert')).toContainText(REFUSED);
    await expect(card.enabled).toHaveCount(0);
  });

  test('quem perdeu a administração não recebe o gasto e tem a gravação recusada', async ({
    page,
    access,
    assistance,
  }) => {
    assistance.revokeManagement(LEGAL_ID);
    await openSpace(page, access);
    const card = cardOf(page);
    await expect(card.region.getByText(NO_SPEND)).toBeVisible();

    await card.enabled.check();
    await card.provider.selectOption('openai');
    await card.save.click();

    await expect(card.region.getByRole('alert')).toContainText(REFUSED);
    expect(assistance.writes).toEqual([]);
  });
});

test.describe('operação assistida: gasto do mês', () => {
  const SPENDS = [
    { committed: 40_000_000, percent: '(80%)', filled: '80', warns: false },
    { committed: 42_500_000, percent: '(85%)', filled: '85', warns: true },
    { committed: 60_000_000, percent: '(120%)', filled: '100', warns: true },
  ];

  for (const { committed, percent, filled, warns } of SPENDS) {
    test(`mostra ${percent} do teto e ${warns ? 'avisa' : 'não avisa'}`, async ({
      page,
      access,
      assistance,
    }) => {
      assistance.seedSpend(LEGAL_ID, spendOf(committed));
      await openSpace(page, access);
      const card = cardOf(page);

      await expect(card.region).toContainText(percent);
      await expect(card.bar).toHaveAttribute('aria-valuenow', filled);
      await expect(card.region.getByText(NEAR_LIMIT)).toHaveCount(
        warns ? 1 : 0,
      );
    });
  }

  test('sem o gasto na resposta, diz que não foi lido e mantém o formulário', async ({
    page,
    access,
    assistance,
  }) => {
    assistance.seedSpend(LEGAL_ID, null);
    await openSpace(page, access);
    const card = cardOf(page);

    await expect(card.region.getByText(NO_SPEND)).toBeVisible();
    await expect(card.bar).toHaveCount(0);
    await expect(card.enabled).toBeEnabled();
  });
});

test.describe('operação assistida: acessibilidade', () => {
  test('a região tem título, gasto e controles com nome', async ({
    page,
    access,
  }) => {
    await openSpace(page, access);
    const card = cardOf(page);
    await expect(card.enabled).toBeVisible();

    await expect(card.region).toMatchAriaSnapshot(`
      - region "Operação assistida":
        - heading "Operação assistida" [level=2]
        - progressbar "Gasto do mês em relação ao teto"
        - checkbox "Ligar a operação assistida neste espaço"
        - combobox "Fornecedor"
        - button "Salvar" [disabled]
    `);
  });

  test('liga e grava pelo teclado, e Escape fecha a confirmação sem gravar', async ({
    page,
    access,
    assistance,
  }) => {
    await openSpace(page, access);
    const card = cardOf(page);

    await card.enabled.press('Space');
    await page.keyboard.press('Tab');
    await expect(card.provider).toBeFocused();
    await card.provider.selectOption('anthropic');
    await page.keyboard.press('Tab');
    await expect(card.save).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(page.getByText(SAVED_TOAST)).toBeVisible();
    expect(assistance.writes).toHaveLength(1);

    assistance.seedPending(LEGAL_ID, ['suggestion-1']);
    await expect(card.enabled).toBeChecked();
    await card.enabled.press('Space');
    await expect(card.save).toBeEnabled();
    await card.save.press('Enter');
    const dialog = page.getByRole('dialog', { name: TURN_OFF_TITLE });
    await expect(dialog).toContainText('Há 1 pedido em andamento.');
    await page.keyboard.press('Escape');

    await expect(dialog).toHaveCount(0);
    expect(assistance.writes).toHaveLength(1);
  });
});
