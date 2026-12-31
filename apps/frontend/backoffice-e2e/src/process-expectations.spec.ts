import { expect, type Locator, type Page } from '@playwright/test';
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
} from './support/process-assisted-rules/screen';
import { orderSimulation } from './support/process-assisted-rules/simulation';
import { selectNode } from './support/process-editor-screen';
import { refusedCondition } from './support/process-service/validation-answers';
import { dialog } from './support/process-workspace-screen';
import { E2E_WORKSPACE, test } from './support/session-test';

const FROM_CONDITION = 'etapas.pedido.valor >= 1000';
const BROKEN = 'etapas.pedido.total > 1000';
const UNKNOWN_DATA = 'a condição do ramo Alto cita um dado que não existe';
const REFUSED = 'Recusado no formulário';
const PERSON = 'Fica com uma pessoa';
const SERVER_FAILURE =
  'O servidor encontrou um problema. Tente de novo em instantes.';

/** Os seis casos, com o que a pessoa espera de cada um: ela quer "a partir de" mil na diretoria. */
const CASES = [
  { row: 'Valor 999,99', expected: 'Baixo' },
  { row: 'Valor 1.000,00, urgente com justificativa', expected: 'Alto' },
  { row: 'Valor 1.000,01', expected: 'Alto' },
  { row: 'Urgente sem justificativa', expected: REFUSED },
  { row: 'Valor ausente', expected: REFUSED },
  { row: 'Erro de avaliação', expected: PERSON },
] as const;

const AT_LIMIT = CASES[1].row;

test.use({ viewport: { width: 1600, height: 1000 } });

function simulation(page: Page): Locator {
  return dialog(page, 'Simular o processo');
}

function table(page: Page): Locator {
  return simulation(page).getByRole('region', { name: 'Expectativas' });
}

function rowOf(page: Page, name: string): Locator {
  return table(page).getByRole('row', { name, exact: true });
}

/** A célula "Obtido" da linha: a de "Esperado" traz todas as opções no texto. */
function obtainedOf(page: Page, name: string): Locator {
  return rowOf(page, name).getByRole('cell').nth(1);
}

async function openSimulation(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Simular', exact: true }).click();
  await expect(table(page)).toBeVisible();
}

async function closeSimulation(page: Page): Promise<void> {
  await simulation(page).getByRole('button', { name: 'Fechar' }).click();
  await expect(simulation(page)).toBeHidden();
}

async function expectResults(page: Page): Promise<void> {
  for (const { row, expected } of CASES) {
    await table(page)
      .getByRole('combobox', { name: `Esperado: ${row}` })
      .selectOption({ label: expected });
  }
}

async function runAll(page: Page, command: string): Promise<void> {
  await table(page).getByRole('button', { name: command }).click();
  await expect(table(page)).toContainText('6 de 6');
}

/** As gravações que o painel pediu ao `process`; validar e simular não gravam. */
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

test.describe('diagnóstico e teste comparativo', () => {
  test.beforeEach(({ processes }) => {
    processes.answerSimulation(orderSimulation);
  });

  test('os seis casos: "acima de" diverge no limite, e "a partir de" passa a bater', async ({
    page,
    processes,
  }) => {
    test.slow();
    seedOrderProcess({ processes, condition: CONDITION, urgentReason: true });
    await openOrderEditor(page);
    await openSimulation(page);
    await expect(table(page)).toContainText(
      'Isto é uma simulação. Nada foi gravado nem publicado.',
    );
    await expectResults(page);

    await runAll(page, 'Rodar expectativas');

    await expect(rowOf(page, AT_LIMIT)).toContainText('divergência');
    await expect(obtainedOf(page, AT_LIMIT)).toHaveText('Baixo');
    await expect(table(page).getByText('como esperado')).toHaveCount(5);
    await expect(table(page).getByText('divergência')).toHaveCount(1);

    await closeSimulation(page);
    await selectNode(page, DECISION);
    await branchCondition(page).fill(FROM_CONDITION);
    await openSimulation(page);
    await expect(table(page)).toContainText(
      'Resultado desatualizado: o desenho mudou',
    );
    await runAll(page, 'Simular de novo');

    await expect(table(page).getByText('como esperado')).toHaveCount(6);
    await expect(table(page).getByText('divergência')).toHaveCount(0);
  });

  test('com o serviço de simulação em falha, cada linha diz o motivo e a nova rodada traz os resultados', async ({
    page,
    processes,
    mockScenario,
  }) => {
    test.slow();
    seedOrderProcess({ processes, condition: CONDITION, urgentReason: true });
    await openOrderEditor(page);
    await openSimulation(page);
    await expectResults(page);
    await mockScenario.start('error');

    await runAll(page, 'Rodar expectativas');

    for (const { row } of CASES) {
      await expect(obtainedOf(page, row)).toContainText(SERVER_FAILURE);
    }
    await expect(table(page).getByText('como esperado')).toHaveCount(0);

    await mockScenario.stop();
    await runAll(page, 'Rodar expectativas');

    await expect(table(page).getByText(SERVER_FAILURE)).toHaveCount(0);
    await expect(table(page).getByText('como esperado')).toHaveCount(5);
  });

  test('dado inexistente: propõe Valor, pede confirmação e simula de novo', async ({
    page,
    processes,
  }) => {
    test.slow();
    seedOrderProcess({ processes, condition: BROKEN, urgentReason: true });
    processes.answerValidation(
      refusedCondition({
        nodeId: 'range',
        branchId: 'alto',
        condition: BROKEN,
        message: UNKNOWN_DATA,
      }),
    );
    await openOrderEditor(page);
    await openSimulation(page);
    await expect(table(page)).toContainText(UNKNOWN_DATA);
    await expect(table(page)).toContainText('Trocar pelo dado "Valor"?');
    await expectResults(page);
    await runAll(page, 'Rodar expectativas');
    await expect(obtainedOf(page, CASES[2].row)).toHaveText(PERSON);

    await table(page).getByRole('button', { name: 'Confirmar' }).click();

    await expect(table(page)).not.toContainText(UNKNOWN_DATA);
    await expect(rowOf(page, CASES[2].row)).toContainText('como esperado');
    await expect(table(page).getByText('como esperado')).toHaveCount(5);
    await closeSimulation(page);
    await selectNode(page, DECISION);
    await expect(branchCondition(page)).toHaveValue(CONDITION);
  });

  test('"Testar antes de aplicar" mostra o que muda, sem aplicar nem gravar', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
    seedOrderProcess({ processes, urgentReason: true });
    await askBranchRule({ page, assistance, realtime });
    await assistance.suggestions.deliver(BRANCH_PART);
    await assistance.suggestions.finish();
    await expect(applyRuleButton(page)).toBeEnabled();
    const writes = processWrites(page);

    await page.getByRole('button', { name: 'Testar antes de aplicar' }).click();
    await table(page)
      .getByRole('button', { name: 'Rodar expectativas' })
      .click();

    await expect(rowOf(page, CASES[2].row)).toContainText(
      `muda o percurso: de ${PERSON} para Alto`,
    );
    await closeSimulation(page);
    await expect(branchCondition(page)).toHaveValue('');
    await expect(applyRuleButton(page)).toBeEnabled();
    expect(assistance.suggestions.resolutions()).toEqual([]);
    expect(writes).toEqual([]);
  });
});
