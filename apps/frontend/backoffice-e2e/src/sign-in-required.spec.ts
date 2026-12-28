import { expect } from '@playwright/test';
import { test } from './support/session-test';

const TEMPORARY_REDIRECT = 307;
const PANEL_PATH = '/processos?aba=execucoes';
const SIGN_IN_PATH = '/entrar?returnTo=%2Fprocessos%3Faba%3Dexecucoes';

test.describe('login obrigatório no servidor', () => {
  test('sem cookie de sessão, o servidor redireciona a tela para a página de entrar', async ({
    page,
    signIn,
  }) => {
    await signIn(null);

    const landing = await page.goto(PANEL_PATH);

    const firstRequest = landing?.request().redirectedFrom();
    expect(firstRequest?.url()).toMatch(/\/processos\?aba=execucoes$/);
    const redirect = await firstRequest?.response();
    expect(redirect?.status()).toBe(TEMPORARY_REDIRECT);
    expect(redirect?.headers().location).toContain(SIGN_IN_PATH);
    await expect(page).toHaveURL(SIGN_IN_PATH);
    await expect(page.getByRole('button', { name: 'Entrar' })).toBeVisible();
  });

  test('sem cookie de sessão, a página de entrar abre sem redirecionar', async ({
    page,
    signIn,
  }) => {
    await signIn(null);

    const response = await page.request.get('/entrar', { maxRedirects: 0 });

    expect(response.status()).toBe(200);
  });

  test('com cookie de sessão, o servidor entrega a tela', async ({ page }) => {
    const response = await page.request.get(PANEL_PATH, { maxRedirects: 0 });

    expect(response.status()).toBe(200);
  });
});
