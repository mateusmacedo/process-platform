import { expect, type Page } from '@playwright/test';

import { OTHER_PERSON } from './support/board-service/baseline';
import { openFormBuilder, selectField } from './support/form-builder-screen';
import {
  BOARD_STEP,
  DECISION,
  openOrderEditor,
  REQUEST_STEP,
  seedOrderProcess,
} from './support/process-assisted-rules/order-process';
import {
  BRANCH_PART,
  BRANCH_REQUEST,
  BRANCH_UNDERSTANDING,
  CONDITION,
  DEADLINE_PART,
  FIELD_PART,
  UNDERSTANDING_PART,
} from './support/process-assisted-rules/proposals';
import {
  applyRuleButton,
  askBranchRule,
  askRule,
  branchCondition,
  expectExpressions,
  ruleCommand,
  ruleProposal,
} from './support/process-assisted-rules/screen';
import { tabTo } from './support/process-collaboration-screen';
import { waitForRequest } from './support/process-description/screen';
import { nodes, properties, selectNode } from './support/process-editor-screen';
import {
  BOARD_PERMISSIONS,
  E2E_WORKSPACE,
  memberSession,
  test,
} from './support/session-test';

const OBSOLETE = 'O rascunho mudou. A proposta foi descartada.';
const MANUAL_CONDITION = 'etapas.pedido.valor > 500';
const ADVANCED_CONDITION = 'etapas.pedido.valor + etapas.pedido.valor > 1000';

const FAILURES = [
  {
    title: 'recusa do modelo',
    failure: 'model_refused',
    message: 'O modelo se recusou a responder a este pedido.',
  },
  {
    title: 'fornecedor fora do ar',
    failure: 'provider_unavailable',
    message: 'O fornecedor do modelo está fora do ar.',
  },
] as const;

/** WHY: o leitor de tela recebe o mesmo texto num anúncio escondido; o aviso à vista é o `alert`. */
function ruleAlert(page: Page, text: string) {
  return properties(page).getByRole('alert').filter({ hasText: text });
}

function validationAnswer(page: Page) {
  return page.waitForResponse(
    (response) =>
      response.request().method() === 'POST' &&
      response.url().endsWith('/validations'),
  );
}

test.describe('ajuste assistido de regras', () => {
  test.use({ viewport: { width: 1600, height: 1000 } });

  test.beforeEach(({ assistance }) => {
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
  });

  test('ramo: a proposta chega por partes, aplica a condição que a validação aceita e o desfazer e refazer a acompanham', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    seedOrderProcess({ processes });
    await askBranchRule({ page, assistance, realtime });
    const { id, request } = assistance.suggestions.latest();
    expect(request).toMatchObject({
      intent: 'editBranch',
      text: BRANCH_REQUEST,
      selection: { nodeId: 'range', branchId: 'alto' },
    });

    await assistance.suggestions.deliver(UNDERSTANDING_PART);
    await expect(
      page.getByText(UNDERSTANDING_PART.understanding),
    ).toBeVisible();
    await expect(applyRuleButton(page)).toHaveCount(0);

    await assistance.suggestions.deliver(BRANCH_PART);
    await expect(ruleProposal(page)).toContainText(BRANCH_UNDERSTANDING);
    await expect(applyRuleButton(page)).toBeDisabled();
    await assistance.suggestions.finish();

    await expectExpressions(page, ['sem regra', CONDITION]);
    await expect(ruleProposal(page)).toContainText(
      'Valor interpretado: 1.000 (de "acima de mil")',
    );
    await expect(branchCondition(page)).toHaveValue('');
    await expect(applyRuleButton(page)).toBeEnabled();
    const validated = validationAnswer(page);
    await applyRuleButton(page).click();

    const answer = await validated;
    expect(answer.status()).toBe(200);
    expect(await answer.json()).toMatchObject({ issues: [] });
    await expect(branchCondition(page)).toHaveValue(CONDITION);
    await expect
      .poll(() => assistance.suggestions.resolutions())
      .toContainEqual({ suggestionId: id, resolution: 'applied' });

    await page.getByRole('button', { name: 'Desfazer' }).click();
    await expect(branchCondition(page)).toHaveValue('');
    await page.getByRole('button', { name: 'Refazer' }).click();
    await expect(branchCondition(page)).toHaveValue(CONDITION);
  });

  test('campo: aplica a regra de exibição e a obrigatoriedade', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    seedOrderProcess({ processes });
    await openOrderEditor(page);
    await selectNode(page, REQUEST_STEP);
    const builder = await openFormBuilder(page, REQUEST_STEP);
    await selectField(builder, 'Justificativa');
    await askRule({
      page,
      assistance,
      realtime,
      scope: builder,
      text: 'Justificativa obrigatória quando for urgente',
    });
    expect(assistance.suggestions.latest().request).toMatchObject({
      intent: 'editField',
      selection: { nodeId: 'order', fieldId: 'f-justificativa' },
    });

    await assistance.suggestions.deliver(FIELD_PART);
    await assistance.suggestions.finish();

    await expectExpressions(page, ['sem regra', 'formulario.urgente == true']);
    await expect(ruleProposal(page)).toContainText('Passa a ser obrigatório.');
    await applyRuleButton(page).click();

    await expect(
      builder.getByRole('radio', { name: 'Só quando...' }),
    ).toBeChecked();
    await expect(
      builder.getByLabel('Campo Justificativa obrigatório'),
    ).toBeChecked();
    await expect(builder).toContainText('Aparece quando Urgente');
  });

  test('prazo: aplica o prazo proposto à tarefa', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    seedOrderProcess({ processes });
    await openOrderEditor(page);
    await selectNode(page, REQUEST_STEP);
    const panel = properties(page);
    await panel.getByRole('button', { name: 'Descrever o prazo' }).click();
    await panel
      .getByRole('textbox', { name: 'Descreva o prazo' })
      .fill('Informar o pedido em dois dias');
    await panel.getByRole('button', { name: 'Pedir', exact: true }).click();
    await waitForRequest({ assistance, realtime, count: 1 });
    expect(assistance.suggestions.latest().request).toMatchObject({
      intent: 'editDeadline',
      selection: { nodeId: 'order' },
    });

    await assistance.suggestions.deliver(DEADLINE_PART);
    await assistance.suggestions.finish();

    await expect(ruleProposal(page).getByRole('definition')).toHaveText([
      'sem prazo',
      '2 dias',
    ]);
    await applyRuleButton(page).click();

    await expect(
      panel.getByRole('checkbox', {
        name: 'Tem prazo de atendimento (abre a saída Prazo expirado)',
      }),
    ).toBeChecked();
  });

  test('dado de etapa que pode não ter rodado: o aviso aparece antes de aplicar', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    seedOrderProcess({ processes });
    await askBranchRule({ page, assistance, realtime });

    await assistance.suggestions.deliver(BRANCH_PART);
    await assistance.suggestions.finish({
      unguaranteedData: [
        {
          nodeId: 'range',
          branchId: 'alto',
          dataNodeId: 'order',
          dataKey: 'valor',
        },
      ],
    });

    await expect(ruleProposal(page)).toContainText(
      `O bloco ${REQUEST_STEP} pode não ter rodado neste caminho; sem o dado, a escolha fica com uma pessoa`,
    );
    await expect(applyRuleButton(page)).toBeEnabled();
    await expect(branchCondition(page)).toHaveValue('');
  });

  test('expressão avançada: mostra o original e a limitação, sem o comando', async ({
    page,
    assistance,
    processes,
  }) => {
    seedOrderProcess({ processes, condition: ADVANCED_CONDITION });
    await openOrderEditor(page);
    await selectNode(page, DECISION);
    const panel = properties(page);

    await expect(
      panel.getByText(
        'Esta regra foi escrita à mão e a assistência não a altera.',
      ),
    ).toBeVisible();
    await expect(
      panel.getByRole('code').filter({ hasText: ADVANCED_CONDITION }),
    ).toBeVisible();
    await expect(ruleCommand(panel)).toHaveCount(0);
    expect(assistance.suggestions.requests()).toEqual([]);
  });

  test('sem processes:update, o comando não aparece', async ({
    page,
    processes,
    signIn,
  }) => {
    seedOrderProcess({ processes });
    await signIn(
      memberSession({
        person: OTHER_PERSON,
        permissions: [...BOARD_PERMISSIONS, 'processes:read'],
      }),
    );
    await openOrderEditor(page);
    await selectNode(page, DECISION);

    await expect(branchCondition(page)).toBeVisible();
    await expect(ruleCommand(properties(page))).toHaveCount(0);
  });

  for (const { title, failure, message } of FAILURES) {
    test(`${title}: mostra a mensagem, e a edição manual segue`, async ({
      page,
      assistance,
      processes,
      realtime,
    }) => {
      seedOrderProcess({ processes });
      await askBranchRule({ page, assistance, realtime });

      await assistance.suggestions.fail(failure);

      await expect(ruleAlert(page, message)).toBeVisible();
      await expect(applyRuleButton(page)).toHaveCount(0);
      await branchCondition(page).fill(MANUAL_CONDITION);
      await expect(branchCondition(page)).toHaveValue(MANUAL_CONDITION);
    });
  }

  test('dado inexistente: recusa dizendo qual e mostrando os disponíveis, e a regra não muda', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    seedOrderProcess({ processes });
    await askBranchRule({ page, assistance, realtime });
    const { request } = assistance.suggestions.latest();
    const processId = request.base.processId ?? '';
    const before = processes.draftText(processId);
    expect(before).not.toBe('');

    await assistance.suggestions.failByUnknownData('frete');

    const refusal = ruleAlert(
      page,
      'Não há dado anterior para o que você pediu',
    );
    await expect(refusal).toContainText('O dado "frete" não existe.');
    await expect(refusal).toContainText(`Seu pedido: "${BRANCH_REQUEST}"`);
    await expect(refusal).toContainText(/Dados disponíveis: .*Pedido: Valor/);
    await expect(applyRuleButton(page)).toHaveCount(0);
    await expect(branchCondition(page)).toHaveValue('');
    expect(assistance.suggestions.resolutions()).toEqual([]);
    expect(processes.draftText(processId)).toBe(before);
  });

  test('proposta obsoleta: a edição manual a descarta e permanece no rascunho', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    seedOrderProcess({ processes });
    await askBranchRule({ page, assistance, realtime });
    await assistance.suggestions.deliver(BRANCH_PART);
    await assistance.suggestions.finish();
    await expect(applyRuleButton(page)).toBeEnabled();
    const { id } = assistance.suggestions.latest();

    await branchCondition(page).fill(MANUAL_CONDITION);

    await expect(ruleAlert(page, OBSOLETE)).toBeVisible();
    await expect(applyRuleButton(page)).toHaveCount(0);
    await expect(branchCondition(page)).toHaveValue(MANUAL_CONDITION);
    await expect
      .poll(() => assistance.suggestions.resolutions())
      .toContainEqual({ suggestionId: id, resolution: 'obsolete' });
  });

  test('pede, aplica e desfaz só pelo teclado', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    test.slow();
    seedOrderProcess({ processes });
    await openOrderEditor(page);
    await expect(nodes(page).filter({ hasText: BOARD_STEP })).toBeVisible();
    await nodes(page).filter({ hasText: DECISION }).press('Enter');

    await tabTo({ page, control: ruleCommand(properties(page)) });
    await page.keyboard.press('Enter');
    const field = page.getByRole('textbox', { name: 'Descreva a regra' });
    await expect(field).toBeFocused();
    await page.keyboard.type(BRANCH_REQUEST);
    await tabTo({
      page,
      control: page.getByRole('button', { name: 'Pedir', exact: true }),
    });
    await page.keyboard.press('Enter');
    await waitForRequest({ assistance, realtime, count: 1 });
    await assistance.suggestions.deliver(BRANCH_PART);
    await assistance.suggestions.finish();

    await expect(applyRuleButton(page)).toBeEnabled();
    await tabTo({ page, control: applyRuleButton(page) });
    await page.keyboard.press('Enter');

    await expect(branchCondition(page)).toHaveValue(CONDITION);
    await expect(ruleCommand(properties(page))).toBeFocused();
    await page.keyboard.press('ControlOrMeta+z');
    await expect(branchCondition(page)).toHaveValue('');
  });
});
