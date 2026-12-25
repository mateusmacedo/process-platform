import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';
import { expect, type Page } from '@playwright/test';

import { OTHER_PERSON } from './support/board-service/baseline';
import { BANK_ROLE, STATIONERY_COMPANY } from './support/partner-seeds';
import {
  COLLABORATION_PROBLEMS,
  PROBLEMATIC_COLLABORATION,
  PURCHASE_COLLABORATION,
  processWithCollaboration,
  processWithRefusedElements,
  sellingProcess,
  USES_LIMIT_PROBLEM,
} from './support/process-collaboration-sample';
import {
  addMessageFlow,
  addParticipant,
  closeDefinitions,
  collaborationTab,
  definitionsButton,
  definitionsWindow,
  flowCard,
  flowEnd,
  nameField,
  openCollaboration,
  participantCard,
  renameOwnParticipant,
  renameParticipant,
  tabTo,
  typeOver,
} from './support/process-collaboration-screen';
import { EXAMPLE_PROCESS, MAIN_PROCESS_ID } from './support/process-documents';
import { openEditor, properties } from './support/process-editor-screen';
import { readJsonFile } from './support/process-service/files';
import type { IssueBody } from './support/process-service/records';
import { collaborationProblems } from './support/process-service/validation-answers';
import type { ProcessWorld } from './support/process-service/world';
import {
  dialog,
  publish,
  publishButton,
  saveDraft,
  versionsButton,
} from './support/process-workspace-screen';
import { memberSession, test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const COMPANY = STATIONERY_COMPANY.name;
const ROLE = BANK_ROLE.name;
const BORDER = 'Na borda do participante';
const FIRST_STEP = 'Primeira etapa (Etapa)';

function seedPartners(processes: ProcessWorld) {
  processes.partners.seed(STATIONERY_COMPANY);
  processes.partners.seed(BANK_ROLE);
}

function savedCollaboration(processes: ProcessWorld) {
  const saved = JSON.parse(processes.draftText(MAIN_PROCESS_ID));
  return saved.declarations?.collaboration;
}

/** Declara a loja, o fornecedor e o pedido que sai da primeira etapa. */
async function declarePurchase(page: Page) {
  await addParticipant(page, 'Fornecedor');
  await renameOwnParticipant(page, 'Loja');
  await addMessageFlow(page, 'Pedido');
  await flowEnd({ page, flow: 'Pedido', end: 'Origem' })
    .getByLabel('Elemento')
    .selectOption({ label: FIRST_STEP });
}

interface CompareParams {
  readonly page: Page;
  readonly from: number;
  readonly to: number;
}

async function compareVersions({ page, from, to }: CompareParams) {
  const versions = dialog(page, `Versões de ${EXAMPLE_PROCESS}`);
  await versions
    .getByLabel('Comparar', { exact: true })
    .selectOption({ label: `Versão ${from}` });
  await versions
    .getByLabel('com', { exact: true })
    .selectOption({ label: `Versão ${to}` });
  await versions.getByRole('button', { name: 'Comparar', exact: true }).click();
}

test.describe('editor de processos: colaboração', () => {
  test('declara os participantes e o fluxo de mensagem, salva, recarrega e acha tudo igual', async ({
    page,
    processes,
  }) => {
    seedPartners(processes);
    await openEditor(page);
    const window = await openCollaboration(page);
    await expect(
      window.getByText('Este processo não conversa com ninguém.'),
    ).toBeVisible();

    await declarePurchase(page);
    const supplier = participantCard(page, 'Fornecedor');
    await supplier.getByRole('checkbox', { name: COMPANY }).check();
    await supplier.getByRole('checkbox', { name: ROLE }).check();
    await supplier.getByLabel('Documentação').fill('Quem vende o papel');
    await closeDefinitions(page);
    await saveDraft(page);

    const saved = savedCollaboration(processes);
    const [shop, seller] = saved.participants;
    expect(shop).toMatchObject({ name: 'Loja', processRef: { self: true } });
    expect(seller).toMatchObject({
      name: 'Fornecedor',
      partnerEntityRefs: [STATIONERY_COMPANY.partnerId],
      partnerRoleRefs: [BANK_ROLE.partnerId],
      documentation: [{ text: 'Quem vende o papel' }],
    });
    expect(saved.messageFlows).toEqual([
      expect.objectContaining({
        name: 'Pedido',
        sourceRef: { participantRef: shop.id, elementRef: 'task-1' },
        targetRef: { participantRef: seller.id },
      }),
    ]);

    await openEditor(page);
    await openCollaboration(page);
    await expect(nameField(participantCard(page, 'Loja'))).toHaveValue('Loja');
    await expect(
      supplier.getByRole('checkbox', { name: COMPANY }),
    ).toBeChecked();
    await expect(supplier.getByRole('checkbox', { name: ROLE })).toBeChecked();
    await expect(supplier.getByLabel('Documentação')).toHaveValue(
      'Quem vende o papel',
    );
    await expect(
      flowEnd({ page, flow: 'Pedido', end: 'Origem' }).getByLabel('Elemento'),
    ).toHaveValue('task-1');
    expect(savedCollaboration(processes)).toEqual(saved);
  });

  test('declara o participante, a empresa e o fluxo só com o teclado', async ({
    page,
    processes,
  }) => {
    seedPartners(processes);
    await openEditor(page);
    await definitionsButton(page).focus();
    await page.keyboard.press('Enter');
    const window = definitionsWindow(page);
    await tabTo({
      page,
      control: window.getByRole('tab', { name: 'Itens de dados' }),
    });
    await page.keyboard.press('End');
    await expect(collaborationTab(page)).toHaveAttribute(
      'aria-selected',
      'true',
    );

    const create = window.getByRole('button', { name: 'Novo participante' });
    await tabTo({ page, control: create });
    await page.keyboard.press('Enter');
    await expect(create).toBeFocused();
    await tabTo({
      page,
      control: nameField(participantCard(page, 'Participante 1')),
      key: 'Shift+Tab',
    });
    await typeOver(page, 'Fornecedor');
    const company = participantCard(page, 'Fornecedor').getByRole('checkbox', {
      name: COMPANY,
    });
    await tabTo({ page, control: company });
    await page.keyboard.press('Space');
    await expect(company).toBeChecked();

    await tabTo({
      page,
      control: window.getByRole('button', { name: 'Novo fluxo de mensagem' }),
    });
    await page.keyboard.press('Enter');
    const element = flowEnd({
      page,
      flow: 'Fluxo 1',
      end: 'Origem',
    }).getByLabel('Elemento');
    await expect(element.getByRole('option')).toHaveText([
      BORDER,
      FIRST_STEP,
      'Fim (Fim)',
    ]);
    await tabTo({ page, control: element, key: 'Shift+Tab' });
    await page.keyboard.press('ArrowDown');
    await expect(element).toHaveValue('task-1');
    await page.keyboard.press('Escape');
    await expect(window).toBeHidden();
    await page.getByRole('button', { name: 'Salvar rascunho' }).focus();
    await page.keyboard.press('Enter');

    await expect
      .poll(() => savedCollaboration(processes))
      .toMatchObject({
        participants: [
          { processRef: { self: true } },
          {
            name: 'Fornecedor',
            partnerEntityRefs: [STATIONERY_COMPANY.partnerId],
          },
        ],
        messageFlows: [{ sourceRef: { elementRef: 'task-1' } }],
      });
  });

  test('só oferece o que as regras aceitam em cada ponta e diz por que o resto não entra', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithRefusedElements());
    await openEditor(page);
    await openCollaboration(page);
    await declarePurchase(page);
    const source = flowEnd({ page, flow: 'Pedido', end: 'Origem' });
    const participant = source.getByLabel('Participante');

    await expect(participant.getByRole('option')).toHaveText(['Loja']);
    await expect(participant).toHaveAccessibleDescription(
      'Fornecedor está na outra ponta: um fluxo só liga participantes diferentes.',
    );
    await expect(source.getByLabel('Elemento').getByRole('option')).toHaveText([
      BORDER,
      FIRST_STEP,
      'Fim (Fim)',
    ]);
    await source.getByText('3 blocos não podem ser origem').click();
    await expect(source.getByRole('listitem')).toHaveText([
      'Início (Início): só pode ser o destino de um fluxo de mensagem.',
      'Tem estoque? (Decisão exclusiva): só participante, atividade e evento de mensagem se ligam a fluxo de mensagem.',
      'Falar com o fornecedor (Anotação): só participante, atividade e evento de mensagem se ligam a fluxo de mensagem.',
    ]);

    const invert = flowCard(page, 'Pedido').getByRole('button', {
      name: 'Inverter origem e destino do fluxo Pedido',
    });
    await source.getByLabel('Elemento').selectOption({ label: 'Fim (Fim)' });
    await invert.click();
    await expect(flowCard(page, 'Pedido').getByRole('alert')).toHaveText(
      'Não dá para inverter: Fim (Fim) só pode ser a origem de um fluxo de mensagem.',
    );
    await source.getByLabel('Elemento').selectOption({ label: BORDER });
    await invert.click();

    const target = flowEnd({ page, flow: 'Pedido', end: 'Destino' });
    await expect(target.getByLabel('Elemento').getByRole('option')).toHaveText([
      BORDER,
      'Início (Início)',
      FIRST_STEP,
    ]);
  });

  test('recusa o segundo Pool sem contorno e o segundo participante que seria o próprio processo', async ({
    page,
  }) => {
    await openEditor(page);
    await openCollaboration(page);
    await declarePurchase(page);
    const supplier = participantCard(page, 'Fornecedor');
    const outline = supplier.getByRole('checkbox', {
      name: 'Pool com contorno',
    });

    await outline.click();

    await expect(supplier.getByRole('alert')).toHaveText(
      'Só um Pool pode ficar sem contorno, e o de Loja já está assim.',
    );
    await expect(outline).toBeChecked();
    const processField = supplier.getByLabel('Processo', { exact: true });
    await expect(
      processField.getByRole('option', { name: 'Este processo' }),
    ).toHaveCount(0);
    await expect(processField).toHaveAccessibleDescription(
      /Loja já é este processo, e só um participante pode ser\./,
    );
  });

  test('liga o fluxo a um elemento da versão publicada de outro processo', async ({
    page,
    processes,
  }) => {
    processes.seed(sellingProcess());
    await openEditor(page, {
      address: `/processos?processo=${MAIN_PROCESS_ID}`,
    });
    await openCollaboration(page);
    await declarePurchase(page);

    await participantCard(page, 'Fornecedor')
      .getByLabel('Processo', { exact: true })
      .selectOption({ label: 'Vender, versão 1' });
    const target = flowEnd({ page, flow: 'Pedido', end: 'Destino' });
    await expect(target.getByLabel('Elemento').getByRole('option')).toHaveText([
      BORDER,
      'Início (Início)',
      'Separar o pedido (Etapa)',
    ]);
    await target
      .getByLabel('Elemento')
      .selectOption({ label: 'Início (Início)' });
    await closeDefinitions(page);
    await saveDraft(page);

    const saved = savedCollaboration(processes);
    expect(saved.participants[1].processRef).toEqual({
      definitionId: 'process-venda',
      name: 'Vender',
      version: 1,
    });
    expect(saved.messageFlows[0].targetRef).toEqual({
      participantRef: saved.participants[1].id,
      elementRef: 'start',
    });
  });

  test('remover o participante tira os fluxos dele, e desfazer traz os dois de volta', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithCollaboration({ collaboration: PURCHASE_COLLABORATION }),
    );
    await openEditor(page);
    const window = await openCollaboration(page);

    await window
      .getByRole('button', { name: 'Remover o participante Fornecedor' })
      .click();
    const notice = window.getByText(
      'Fornecedor saiu da colaboração, com 1 fluxo de mensagem. Use Desfazer para voltar.',
    );
    await expect(notice).toBeVisible();
    await expect(flowCard(page, 'Pedido')).toHaveCount(0);
    await window.getByRole('button', { name: 'Desfazer' }).click();

    await expect(participantCard(page, 'Fornecedor')).toBeVisible();
    await expect(flowCard(page, 'Pedido')).toBeVisible();
    await expect(notice).toHaveCount(0);
  });
});

test.describe('editor de processos: problemas da colaboração', () => {
  test('mostra o texto de cada problema junto do que ele cita, e ele sai com a correção', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithCollaboration({ collaboration: PROBLEMATIC_COLLABORATION }),
    );
    processes.answerValidation(collaborationProblems(COLLABORATION_PROBLEMS));
    await openEditor(page);
    await expect(definitionsButton(page)).toContainText(
      `${COLLABORATION_PROBLEMS.length} problemas`,
    );
    for (const { message } of COLLABORATION_PROBLEMS) {
      await expect(properties(page).getByText(message)).toBeVisible();
    }

    await properties(page)
      .getByRole('button', { name: COLLABORATION_PROBLEMS[0].message })
      .click();
    await expect(collaborationTab(page)).toHaveAttribute(
      'aria-selected',
      'true',
    );
    const window = definitionsWindow(page);
    for (const { message } of COLLABORATION_PROBLEMS) {
      await expect(window.getByText(message)).toHaveCount(1);
    }
    const refused = flowEnd({ page, flow: 'Resposta', end: 'Origem' });
    await expect(
      refused.getByText(/que só pode ser o destino de um fluxo/),
    ).toBeVisible();
    await expect(refused.getByLabel('Elemento')).toHaveAttribute(
      'aria-invalid',
      'true',
    );

    await window
      .getByRole('button', { name: 'Remover o fluxo de mensagem Interno' })
      .click();
    await expect(flowCard(page, 'Interno')).toHaveCount(0);
    await closeDefinitions(page);
    await expect(definitionsButton(page)).toContainText(
      `${COLLABORATION_PROBLEMS.length - 1} problemas`,
    );
    await expect(publishButton(page)).toBeDisabled();
  });

  test('com problemas em mais de uma aba, o escolhido na lista abre a dele', async ({
    page,
    processes,
  }) => {
    const seed = processWithCollaboration({
      collaboration: PROBLEMATIC_COLLABORATION,
    });
    const errors = [{ id: 'erro-estoque', name: '' }];
    const declarations = { collaboration: PROBLEMATIC_COLLABORATION, errors };
    const [problem] = COLLABORATION_PROBLEMS;
    const errorProblem: IssueBody = {
      key: 'missing-error-name:erro-estoque',
      code: 'missing-error-name',
      severity: 'error',
      itemId: 'erro-estoque',
      message: 'Um erro está sem nome.',
    };
    processes.seed({ ...seed, draft: { ...seed.draft, declarations } });
    processes.answerValidation(() => ({
      issues: [problem, errorProblem],
      levels: [],
    }));
    await openEditor(page);
    const problems = properties(page);
    const window = definitionsWindow(page);

    await problems.getByRole('button', { name: errorProblem.message }).click();
    await expect(window.getByRole('tab', { name: 'Erros' })).toHaveAttribute(
      'aria-selected',
      'true',
    );
    await closeDefinitions(page);
    await problems.getByRole('button', { name: problem.message }).click();

    await expect(collaborationTab(page)).toHaveAttribute(
      'aria-selected',
      'true',
    );
  });

  test('a publicação recusada pelo limite de conexões e parceiros aparece nos problemas e na aba', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithCollaboration({ collaboration: PURCHASE_COLLABORATION }),
    );
    processes.rejectNextPublication([USES_LIMIT_PROBLEM]);
    await openEditor(page);

    await publishButton(page).click();

    await expect(
      properties(page).getByText(USES_LIMIT_PROBLEM.message),
    ).toBeVisible();
    const window = await openCollaboration(page);
    await expect(window.getByText(USES_LIMIT_PROBLEM.message)).toBeVisible();
    expect(processes.versionNumbers(MAIN_PROCESS_ID)).toEqual([1]);
  });

  test('a falha ao ler os parceiros e os elementos diz o motivo e pode ser tentada de novo', async ({
    page,
    processes,
    mockScenario,
  }) => {
    seedPartners(processes);
    processes.seed(
      processWithCollaboration({ collaboration: PURCHASE_COLLABORATION }),
    );
    await openEditor(page);
    await mockScenario.start('error');
    const window = await openCollaboration(page);
    const partners = window
      .getByRole('alert')
      .filter({ hasText: 'Não foi possível ler os parceiros.' });
    const elements = flowEnd({
      page,
      flow: 'Pedido',
      end: 'Origem',
    }).getByRole('alert');
    await expect(partners).toBeVisible();
    await expect(elements).toContainText(
      'Não foi possível ler os elementos do processo.',
    );

    await mockScenario.stop();
    await partners.getByRole('button', { name: 'Tentar de novo' }).click();
    await elements.getByRole('button', { name: 'Tentar de novo' }).click();

    await expect(
      participantCard(page, 'Fornecedor').getByRole('checkbox', {
        name: COMPANY,
      }),
    ).toBeChecked();
    await expect(
      flowEnd({ page, flow: 'Pedido', end: 'Origem' })
        .getByLabel('Elemento')
        .getByRole('option', { name: FIRST_STEP }),
    ).toHaveCount(1);
  });

  test('quem só lê o processo vê a colaboração sem poder mudar', async ({
    page,
    processes,
    signIn,
  }) => {
    await signIn(
      memberSession({ person: OTHER_PERSON, permissions: ['processes:read'] }),
    );
    seedPartners(processes);
    processes.seed(
      processWithCollaboration({ collaboration: PURCHASE_COLLABORATION }),
    );
    await openEditor(page);
    const window = await openCollaboration(page);

    await expect(nameField(participantCard(page, 'Fornecedor'))).toBeDisabled();
    await expect(
      participantCard(page, 'Fornecedor').getByRole('checkbox', {
        name: COMPANY,
      }),
    ).toBeDisabled();
    await expect(
      window.getByRole('button', { name: /^(Novo|Remover|Inverter)/ }),
    ).toHaveCount(0);
  });
});

test.describe('editor de processos: comparação da colaboração', () => {
  test('publica e compara o participante e o fluxo que entraram, saíram e mudaram', async ({
    page,
  }) => {
    await openEditor(page);
    await openCollaboration(page);
    await declarePurchase(page);
    await closeDefinitions(page);
    await publish(page, 2);
    const window = await openCollaboration(page);
    await renameParticipant({ page, from: 'Fornecedor', to: 'Distribuidor' });
    await window
      .getByRole('button', { name: 'Remover o fluxo de mensagem Pedido' })
      .click();
    await closeDefinitions(page);
    await publish(page, 3);

    await versionsButton(page).click();
    const versions = dialog(page, `Versões de ${EXAMPLE_PROCESS}`);
    await versions.getByRole('button', { name: 'Comparar revisões' }).click();
    await compareVersions({ page, from: 1, to: 2 });
    await expect(
      versions
        .getByRole('region', { name: 'Definições (3)' })
        .getByRole('listitem'),
    ).toHaveText([
      /Acrescentado\s*Loja · Participante/,
      /Acrescentado\s*Fornecedor · Participante/,
      /Acrescentado\s*Pedido, de Loja para Fornecedor · Fluxo de mensagem/,
    ]);
    await compareVersions({ page, from: 2, to: 3 });

    await expect(
      versions
        .getByRole('region', { name: 'Definições (2)' })
        .getByRole('listitem'),
    ).toHaveText([
      /Removido\s*Pedido, de Loja para Fornecedor · Fluxo de mensagem/,
      /Alterado\s*Distribuidor · Participante/,
    ]);
  });
});

test.describe('cópia do catálogo de nós do serviço', () => {
  const serviceCatalog = join(
    workspaceRoot,
    'apps/backend/process/src/test/resources/node-types.json',
  );

  test('o catálogo de nós do e2e é igual ao do serviço', () => {
    expect(readJsonFile('node-types.json')).toEqual(
      JSON.parse(readFileSync(serviceCatalog, 'utf8')),
    );
  });
});
