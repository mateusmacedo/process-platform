import { expect, type Page } from '@playwright/test';

import {
  LEGAL_ADDRESS,
  LEGAL_ID,
  legalWorkspace,
} from './support/access-seeds';
import type { AgentRecord } from './support/access-service/agent-registry';
import { test } from './support/session-test';

const BUYING_AGENT: AgentRecord = {
  id: 'agent-seed',
  name: 'Triagem de Compras',
  status: 'active',
  profile: {
    name: 'purpose-triage',
    version: 1,
    title: 'Triagem de finalidade',
  },
  reads: ['justification'],
  writes: ['purpose', 'evidence'],
  actions: ['contribute'],
  supervisorId: 'person-ana',
  provider: 'anthropic',
  revision: 1,
};

async function openAgents(page: Page) {
  await page.goto(LEGAL_ADDRESS);
  await page.getByRole('tab', { name: 'Agentes' }).click();
}

test.describe('agentes do espaço', () => {
  test('cadastra pelo teclado, liga a chave e mostra no diretório com IA', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await openAgents(page);
    await expect(page.getByText('Nenhum agente cadastrado.')).toBeVisible();

    await page.getByRole('button', { name: 'Cadastrar agente' }).click();
    const dialog = page.getByRole('dialog');
    await dialog
      .getByRole('button', { name: 'Cadastrar', exact: true })
      .click();
    await expect(
      dialog.getByLabel('Nome do agente', { exact: true }),
    ).toBeFocused();
    await expect(dialog.getByText('Informe o nome do agente.')).toBeVisible();

    await page.keyboard.type('Triagem de Compras');
    await dialog
      .getByLabel('Supervisora', { exact: true })
      .selectOption({ index: 1 });
    await dialog
      .getByLabel('Fornecedor do modelo', { exact: true })
      .selectOption('openai');
    await dialog
      .getByLabel('Perfil', { exact: true })
      .selectOption('purpose-triage@1');
    for (const name of [
      'Justificativa',
      'Finalidade',
      'Evidência',
      'Concluir a tarefa',
    ]) {
      await dialog.getByRole('checkbox', { name, exact: true }).focus();
      await page.keyboard.press('Space');
    }
    await dialog
      .getByRole('button', { name: 'Cadastrar', exact: true })
      .click();

    await expect(
      page.getByText('Agente “Triagem de Compras” cadastrado.'),
    ).toBeVisible();
    await expect(dialog).toHaveCount(0);
    await page
      .getByRole('checkbox', {
        name: 'Ligar os agentes operadores neste espaço',
      })
      .check();
    await page.getByRole('button', { name: 'Salvar chave' }).click();
    await expect(
      page.getByText('Agentes operadores: chave ligada.'),
    ).toBeVisible();

    await page.getByRole('tab', { name: 'Diretório' }).click();
    const directory = page.getByRole('region', { name: 'Agentes' });
    await expect(directory.getByText('Triagem de Compras')).toBeVisible();
    await expect(directory.getByText('IA', { exact: true })).toBeVisible();
  });

  test('a edição sobre o que outra pessoa mudou mostra o valor atual e mantém o digitado', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    access.agents.seed(LEGAL_ID, BUYING_AGENT);
    await openAgents(page);
    await page
      .getByRole('button', { name: 'Editar o agente Triagem de Compras' })
      .click();
    const dialog = page.getByRole('dialog');
    await expect(
      dialog.getByLabel('Nome do agente', { exact: true }),
    ).toHaveValue('Triagem de Compras');
    access.agents.renameElsewhere(LEGAL_ID, 'agent-seed', 'De outra');

    await dialog.getByLabel('Nome do agente', { exact: true }).fill('Meu nome');
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(dialog.getByRole('alert')).toContainText(
      'Valor atual: De outra',
    );
    await expect(
      dialog.getByLabel('Nome do agente', { exact: true }),
    ).toHaveValue('Meu nome');
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();
    await expect(page.getByText('Agente “Meu nome” alterado.')).toBeVisible();
  });

  test('quem supervisiona um agente não é removido, e a recusa diz o que fazer', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    access.agents.seed(LEGAL_ID, BUYING_AGENT);
    await page.goto(LEGAL_ADDRESS);

    await page.getByRole('button', { name: 'Remover Ana Souza' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('button', { name: 'Remover', exact: true }).click();

    await expect(dialog.getByRole('alert')).toContainText('Triagem de Compras');
    await expect(dialog.getByRole('alert')).toContainText(
      'Isso se faz na aba Agentes.',
    );
  });

  test('a supervisora de conta desativada vira aviso na lista', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    access.agents.seed(LEGAL_ID, BUYING_AGENT);
    access.deactivate('person-ana');

    await openAgents(page);

    await expect(
      page.getByRole('list', { name: 'Agentes do espaço' }),
    ).toContainText('A conta da supervisora está desativada.');
  });

  test('quem não tem workspace:manage só vê os agentes e a chave', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(
      legalWorkspace({ permissions: ['members:manage', 'roles:manage'] }),
    );
    access.agents.seed(LEGAL_ID, BUYING_AGENT);

    await openAgents(page);

    await expect(page.getByText('Triagem de Compras')).toBeVisible();
    await expect(
      page.getByText(
        'A chave está desligada. Só quem administra o espaço a altera.',
      ),
    ).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Cadastrar agente' }),
    ).toHaveCount(0);
    await expect(page.getByRole('button', { name: /^Editar o/ })).toHaveCount(
      0,
    );
  });
});
