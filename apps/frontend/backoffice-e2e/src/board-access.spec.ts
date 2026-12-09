import { expect } from '@playwright/test';

import {
  type BffSessionBody,
  E2E_WORKSPACE,
  test,
} from './support/session-test';
import { menuLink, sideMenu } from './support/side-menu';

/** Quem participa do workspace ativo sem `boards:read` e não administra a plataforma. */
const WITHOUT_BOARDS: BffSessionBody = {
  user: { displayName: 'Bruno Lima', personId: 'person-bruno' },
  platformAdmin: false,
  workspaces: [{ ...E2E_WORKSPACE, permissions: [] }],
};

test.describe('quadro kanban: permissão de leitura', () => {
  test('sem boards:read no workspace ativo, o menu não mostra o Quadro e a rota leva para a página sem acesso', async ({
    page,
    signIn,
  }) => {
    await signIn(WITHOUT_BOARDS);

    await page.goto('/quadro');

    await expect(page).toHaveURL(/\/sem-acesso/);
    await expect(
      page.getByRole('heading', {
        name: 'Esta área não está liberada para você',
      }),
    ).toBeVisible();
    await expect(sideMenu(page)).toBeVisible();
    await expect(menuLink(page, 'Quadro')).toHaveCount(0);
  });
});
