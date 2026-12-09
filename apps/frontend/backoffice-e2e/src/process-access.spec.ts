import { expect } from '@playwright/test';

import { openEditor, toolbar } from './support/process-editor-screen';
import {
  publishButton,
  versionsButton,
} from './support/process-workspace-screen';
import {
  type BffSessionBody,
  BOARD_PERMISSIONS,
  E2E_WORKSPACE,
  test,
} from './support/session-test';

const WITHOUT_PUBLISH: readonly string[] = [
  'processes:read',
  'processes:create',
  'processes:update',
];

function memberWith(permissions: readonly string[]): BffSessionBody {
  return {
    user: { displayName: 'Bruno Lima', personId: 'person-bruno' },
    platformAdmin: false,
    workspaces: [{ ...E2E_WORKSPACE, permissions }],
  };
}

test.describe('editor de processos: permissões', () => {
  test('sem processes:read no workspace ativo, a rota leva para a página sem acesso', async ({
    page,
    signIn,
  }) => {
    await signIn(memberWith(BOARD_PERMISSIONS));

    await page.goto('/processos');

    await expect(page).toHaveURL(/\/sem-acesso/);
    await expect(
      page.getByRole('heading', {
        name: 'Esta área não está liberada para você',
      }),
    ).toBeVisible();
  });

  test('sem processes:publish, o editor abre e não oferece "Publicar versão"', async ({
    page,
    signIn,
  }) => {
    await signIn(memberWith(WITHOUT_PUBLISH));

    await openEditor(page);

    await expect(toolbar(page)).toBeVisible();
    await expect(publishButton(page)).toHaveCount(0);
    await expect(versionsButton(page)).toHaveText('Versões (1)');
  });
});
