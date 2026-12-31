import { expect } from '@playwright/test';

import { OTHER_PERSON } from './support/board-service/baseline';
import { describeButton } from './support/process-description/screen';
import { openEditor, toolbar } from './support/process-editor-screen';
import {
  BOARD_PERMISSIONS,
  E2E_WORKSPACE,
  memberSession,
  test,
} from './support/session-test';

const WITHOUT_CREATE = [
  ...BOARD_PERMISSIONS,
  'processes:read',
  'processes:update',
];

test.describe('descrever processo: quem não vê a opção', () => {
  test('com a operação assistida desligada no espaço, a opção não aparece', async ({
    page,
    assistance,
  }) => {
    await openEditor(page);

    await expect.poll(() => assistance.reads).toContain(E2E_WORKSPACE.id);
    await expect(toolbar(page)).toBeVisible();
    await expect(describeButton(page)).toHaveCount(0);
  });

  test('sem processes:create, a opção não aparece mesmo com a operação ligada', async ({
    page,
    assistance,
    signIn,
  }) => {
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
    await signIn(
      memberSession({ person: OTHER_PERSON, permissions: WITHOUT_CREATE }),
    );

    await openEditor(page);

    await expect(toolbar(page)).toBeVisible();
    await expect(describeButton(page)).toHaveCount(0);
  });
});
