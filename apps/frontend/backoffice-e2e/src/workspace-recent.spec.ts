import { expect } from '@playwright/test';
import { legalWorkspace } from './support/access-seeds';
import { E2E_PERSON } from './support/board-service/baseline';
import {
  BOARD_PERMISSIONS,
  E2E_WORKSPACE,
  memberSession,
  test,
} from './support/session-test';
import {
  expectActiveWorkspace,
  SECOND_WORKSPACE,
  switchWorkspace,
  withSecondWorkspace,
} from './support/workspaces';

const IN_TWO_WORKSPACES = withSecondWorkspace(
  memberSession({ person: E2E_PERSON, permissions: [...BOARD_PERMISSIONS] }),
  [...BOARD_PERMISSIONS],
);

test.describe('último espaço por pessoa', () => {
  test('em outro navegador, o painel abre no último espaço usado', async ({
    page,
    access,
    signIn,
  }) => {
    for (const { id, name } of [E2E_WORKSPACE, SECOND_WORKSPACE]) {
      access.seedWorkspace(legalWorkspace({ id, name }));
    }
    await signIn(IN_TWO_WORKSPACES);
    await page.goto('/quadro');
    await expectActiveWorkspace(page, E2E_WORKSPACE.name);

    await switchWorkspace(page, SECOND_WORKSPACE.name);
    await expect
      .poll(() => access.recentWorkspaceIds())
      .toEqual([SECOND_WORKSPACE.id, E2E_WORKSPACE.id]);

    await signIn({
      ...IN_TWO_WORKSPACES,
      recentWorkspaceIds: access.recentWorkspaceIds(),
    });
    await page.evaluate(() => {
      sessionStorage.clear();
      localStorage.clear();
    });
    await page.goto('/quadro');

    await expectActiveWorkspace(page, SECOND_WORKSPACE.name);
  });
});
