import { expect, type Locator, type Page } from '@playwright/test';
import { tabTo } from './support/process-collaboration-screen';
import {
  D01_BLOCKS,
  D01_FIRST_ROUND,
  D01_REFUSAL_ANSWER,
  D01_SECOND_ROUND,
  D01_TEXT,
  D01_THRESHOLD_ANSWER,
  D01_WHOLE_PROCESS,
} from './support/process-description/d01-parts';
import {
  applyButton,
  DESCRIBED_PROCESS,
  deliverRound,
  describeButton,
  describePanel,
  descriptionField,
  waitForRequest,
} from './support/process-description/screen';
import { nodes } from './support/process-editor-screen';
import { E2E_WORKSPACE, test } from './support/session-test';

interface Press {
  readonly page: Page;
  readonly control: Locator;
}

async function pressByKeyboard({ page, control }: Press) {
  await expect(control).toBeEnabled();
  await tabTo({ page, control });
  await page.keyboard.press('Enter');
}

/** O campo da pergunta recebe o foco sozinho; o Tab só entra quando ele ficou em outro lugar. */
async function answerByKeyboard(page: Page, answer: string) {
  const field = page.getByLabel('Outra resposta');
  await tabTo({ page, control: field });
  await page.keyboard.type(answer);
  await page.keyboard.press('Enter');
}

test('descrever processo, do começo ao fim, só pelo teclado', async ({
  page,
  assistance,
  realtime,
}) => {
  test.slow();
  assistance.seedSettings(E2E_WORKSPACE.id, {
    enabled: true,
    provider: 'anthropic',
  });
  await page.goto('/processos');
  await pressByKeyboard({ page, control: describeButton(page) });
  await tabTo({ page, control: page.getByLabel('Nome do processo') });
  await page.keyboard.type(DESCRIBED_PROCESS);
  await page.keyboard.press('Enter');

  await expect(descriptionField(page)).toBeVisible();
  await tabTo({ page, control: descriptionField(page) });
  await page.keyboard.type(D01_TEXT);
  await pressByKeyboard({
    page,
    control: page.getByRole('button', { name: 'Gerar proposta' }),
  });

  await waitForRequest({ assistance, realtime, count: 1 });
  await deliverRound({ page, assistance, parts: D01_FIRST_ROUND });
  await answerByKeyboard(page, D01_THRESHOLD_ANSWER);
  await waitForRequest({ assistance, realtime, count: 2 });
  await deliverRound({
    page,
    assistance,
    parts: D01_SECOND_ROUND,
    previous: D01_FIRST_ROUND,
  });
  await answerByKeyboard(page, D01_REFUSAL_ANSWER);
  await waitForRequest({ assistance, realtime, count: 3 });
  await deliverRound({
    page,
    assistance,
    parts: D01_WHOLE_PROCESS,
    previous: D01_SECOND_ROUND,
  });

  await pressByKeyboard({ page, control: applyButton(page) });
  await expect(describePanel(page)).toHaveCount(0);
  await expect(nodes(page)).toHaveCount(D01_BLOCKS);

  await page.keyboard.press('ControlOrMeta+z');
  await expect(nodes(page)).toHaveCount(0);
});
