import { setTimeout as delay } from 'node:timers/promises';

import { expect, type Page } from '@playwright/test';

import {
  E2E_ACCOUNT,
  E2E_NEW_PASSWORD,
  E2E_PASSWORD,
  E2E_RESET_CODE,
  E2E_TEMPORARY_PASSWORD,
} from './support/auth-service/fake-auth-service';
import { test } from './support/session-test';
import { openUserMenuItem } from './support/user-menu';
import { inWorkspace } from './support/workspaces';

async function signInWith(page: Page, password: string): Promise<void> {
  await page.getByLabel('Usuário ou e-mail').fill(E2E_ACCOUNT);
  await page.getByLabel('Senha', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Entrar' }).click();
}

const SLOW_SCRIPT_MS = 1_000;

/** Como numa rede lenta: o HTML chega antes de a página ficar ativa. */
async function slowScripts(page: Page): Promise<void> {
  await page.route('**/_next/static/**/*.js*', async (route) => {
    await delay(SLOW_SCRIPT_MS);
    await route.continue();
  });
}

async function fillNewPassword(page: Page): Promise<void> {
  await page.getByLabel('Senha nova', { exact: true }).fill(E2E_NEW_PASSWORD);
  await page
    .getByLabel('Repita a senha nova', { exact: true })
    .fill(E2E_NEW_PASSWORD);
}

test.beforeEach(async ({ signIn }) => {
  await signIn(null);
});

test.describe('entrar pela tela do painel', () => {
  test('entra e volta para o caminho pedido', async ({ page }) => {
    await page.goto('/processos?aba=execucoes');

    await signInWith(page, E2E_PASSWORD);

    await expect(page).toHaveURL(
      /\/processos\?aba=execucoes&(.*&)?espaco=ws-e2e(&|$)/,
    );
  });

  test('entra mesmo quando a página demora a ficar ativa', async ({ page }) => {
    await slowScripts(page);
    await page.goto('/entrar', { waitUntil: 'commit' });

    await signInWith(page, E2E_PASSWORD);

    await expect(page).toHaveURL(inWorkspace('/'));
  });

  test('a senha errada mantém o usuário e leva o foco ao erro', async ({
    page,
  }) => {
    await page.goto('/entrar');

    await signInWith(page, 'errada');

    const alert = page.getByRole('alert').filter({ hasText: 'incorretos' });
    await expect(alert).toBeFocused();
    await expect(page.getByLabel('Usuário ou e-mail')).toHaveValue(E2E_ACCOUNT);
    await expect(page.getByLabel('Senha', { exact: true })).toHaveValue('');
  });

  test('a recusa do provedor tem texto próprio', async ({ page, auth }) => {
    auth.refuseNext({
      status: 429,
      code: 'too_many_attempts',
      message: 'Recusado.',
    });
    await page.goto('/entrar');

    await signInWith(page, E2E_PASSWORD);

    await expect(page.getByText('Houve tentativas demais.')).toBeVisible();
  });

  test('tudo se faz pelo teclado', async ({ page }) => {
    await page.goto('/entrar');
    await expect(page.getByLabel('Usuário ou e-mail')).toBeFocused();

    await page.keyboard.type(E2E_ACCOUNT);
    await page.keyboard.press('Tab');
    await page.keyboard.type(E2E_PASSWORD);
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(inWorkspace('/'));
  });

  test('o usuário e a senha só saem no corpo do pedido de entrar', async ({
    page,
  }) => {
    const leaks: string[] = [];
    page.on('request', (request) => {
      const signingIn = new URL(request.url()).pathname === '/auth/sign-in';
      const sent = `${request.url()} ${signingIn ? '' : request.postData()}`;
      if (sent.includes(E2E_PASSWORD) || sent.includes(E2E_ACCOUNT)) {
        leaks.push(sent);
      }
    });
    page.on('console', (message) => {
      if (message.text().includes(E2E_PASSWORD)) {
        leaks.push(message.text());
      }
    });
    await page.goto('/entrar');

    await signInWith(page, E2E_PASSWORD);
    await expect(page).toHaveURL(inWorkspace('/'));

    const stored = await page.evaluate(() => JSON.stringify(localStorage));
    expect(stored).not.toContain(E2E_PASSWORD);
    expect(stored).not.toContain(E2E_ACCOUNT);
    expect(leaks).toEqual([]);
  });
});

test.describe('primeiro acesso', () => {
  test('nenhuma tela abre antes da troca da senha temporária', async ({
    page,
    auth,
  }) => {
    auth.useTemporaryPassword();
    await page.goto('/entrar?returnTo=%2Fquadro');
    await signInWith(page, E2E_TEMPORARY_PASSWORD);
    await expect(page).toHaveURL('/entrar/nova-senha?returnTo=%2Fquadro');

    await page.goto('/quadro');

    await expect(page).toHaveURL('/entrar?returnTo=%2Fquadro');
  });

  test('troca a senha temporária e entra', async ({ page, auth }) => {
    auth.useTemporaryPassword();
    await page.goto('/entrar?returnTo=%2Fquadro');
    await signInWith(page, E2E_TEMPORARY_PASSWORD);

    await fillNewPassword(page);
    await page
      .getByRole('button', { name: 'Definir a senha e entrar' })
      .click();

    await expect(page).toHaveURL(/\/quadro\?(.*&)?espaco=ws-e2e(&|$)/);
  });

  test('o passo vencido diz para entrar de novo', async ({ page }) => {
    await page.goto('/entrar/nova-senha');

    await fillNewPassword(page);
    await page
      .getByRole('button', { name: 'Definir a senha e entrar' })
      .click();

    await expect(
      page.getByText('entre de novo com a senha temporária'),
    ).toBeVisible();
  });
});

test.describe('recuperar a senha', () => {
  async function askCode(page: Page): Promise<void> {
    await page.getByRole('link', { name: 'Esqueci a senha' }).click();
    await page.getByLabel('Usuário ou e-mail').fill(E2E_ACCOUNT);
    await page.getByRole('button', { name: 'Enviar o código' }).click();
  }

  test('pede o código, troca a senha e entra com a nova', async ({
    page,
    auth,
  }) => {
    await page.goto('/entrar');
    await askCode(page);
    await page.getByRole('button', { name: 'Reenviar o código' }).click();
    await expect(page.getByText('Pedimos um novo código.')).toBeVisible();

    await page.getByLabel('Código', { exact: true }).fill(E2E_RESET_CODE);
    await fillNewPassword(page);
    await page.getByRole('button', { name: 'Trocar a senha' }).click();

    await expect(
      page.getByText('as outras sessões foram encerradas'),
    ).toBeVisible();
    await expect(page).toHaveURL('/entrar/recuperar-senha');
    const stored = await page.evaluate(() => JSON.stringify(localStorage));
    expect(stored).not.toContain(E2E_RESET_CODE);
    expect(stored).not.toContain(E2E_NEW_PASSWORD);
    expect(auth.codeRequests).toBe(2);
    await page.getByRole('link', { name: 'Entrar com a senha nova' }).click();
    await signInWith(page, E2E_NEW_PASSWORD);
    await expect(page).toHaveURL(inWorkspace('/'));
  });

  test('o código errado fica na tela para conferir', async ({ page }) => {
    await page.goto('/entrar');
    await askCode(page);

    await page.getByLabel('Código', { exact: true }).fill('000000');
    await fillNewPassword(page);
    await page.getByRole('button', { name: 'Trocar a senha' }).click();

    await expect(page.getByText('O código não confere.')).toBeVisible();
    await expect(page.getByLabel('Código', { exact: true })).toHaveValue(
      '000000',
    );
  });
});

test.describe('sair', () => {
  test('encerra a sessão no BFF e leva à tela de entrar', async ({ page }) => {
    await page.goto('/entrar');
    await signInWith(page, E2E_PASSWORD);
    await expect(page).toHaveURL(inWorkspace('/'));

    const signOut = page.waitForRequest('**/auth/logout');

    await openUserMenuItem(page, 'Sair');

    expect((await signOut).method()).toBe('POST');
    await expect(page).toHaveURL('/entrar');
    await page.goto('/quadro');
    await expect(page).toHaveURL('/entrar?returnTo=%2Fquadro');
  });
});
