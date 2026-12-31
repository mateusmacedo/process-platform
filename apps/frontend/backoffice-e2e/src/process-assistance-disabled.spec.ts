import { expect, type Page } from '@playwright/test';

import {
  DECISION,
  openOrderEditor,
  seedOrderProcess,
} from './support/process-assisted-rules/order-process';
import {
  BRANCH_PART,
  CONDITION,
} from './support/process-assisted-rules/proposals';
import {
  applyRuleButton,
  askBranchRule,
  branchCondition,
  ruleCommand,
} from './support/process-assisted-rules/screen';
import { properties, selectNode } from './support/process-editor-screen';
import type { ProcessWorld } from './support/process-service/world';
import { publish, saveDraft } from './support/process-workspace-screen';
import { E2E_WORKSPACE, test } from './support/session-test';

interface StoredContentParams {
  readonly processes: ProcessWorld;
  readonly processId: string;
}

/** O que o `process` simulado guarda do rascunho e das versões, em texto. */
function storedContent({ processes, processId }: StoredContentParams) {
  return {
    draft: processes.draftText(processId),
    versions: JSON.stringify(processes.find(processId)?.versions),
  };
}

/** As gravações que o painel pediu ao `process` a partir de agora. */
function processWrites(page: Page): string[] {
  const writes: string[] = [];
  page.on('request', (request) => {
    const { pathname } = new URL(request.url());
    if (
      request.method() !== 'GET' &&
      pathname.includes('/processes') &&
      !/\/(validations|simulations)$/.test(pathname)
    ) {
      writes.push(`${request.method()} ${pathname}`);
    }
  });
  return writes;
}

test.describe('desligar a operação assistida', () => {
  test.use({ viewport: { width: 1600, height: 1000 } });

  test('o rascunho aceito e a versão publicada continuam iguais', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    test.slow();
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
    seedOrderProcess({ processes });
    await askBranchRule({ page, assistance, realtime });
    const { id, request } = assistance.suggestions.latest();
    const processId = request.base.processId ?? '';
    await assistance.suggestions.deliver(BRANCH_PART);
    await assistance.suggestions.finish();
    await applyRuleButton(page).click();
    await expect(branchCondition(page)).toHaveValue(CONDITION);
    await expect
      .poll(() => assistance.suggestions.resolutions())
      .toContainEqual({ suggestionId: id, resolution: 'applied' });
    await saveDraft(page);
    await publish(page, 1);
    await expect(ruleCommand(properties(page))).toBeVisible();
    const accepted = storedContent({ processes, processId });
    expect(accepted.draft).toContain(CONDITION);
    expect(processes.versionNumbers(processId)).toEqual([1]);

    assistance.changeElsewhere(E2E_WORKSPACE.id, {
      enabled: false,
      provider: 'anthropic',
    });
    const writes = processWrites(page);
    const settingsRead = page.waitForResponse((response) =>
      new URL(response.url()).pathname.endsWith('/assistance/settings'),
    );
    await openOrderEditor(page);
    await settingsRead;
    await selectNode(page, DECISION);

    await expect(branchCondition(page)).toHaveValue(CONDITION);
    await expect(ruleCommand(properties(page))).toHaveCount(0);
    expect(storedContent({ processes, processId })).toEqual(accepted);
    expect(writes).toEqual([]);
  });
});
