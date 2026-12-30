import { expect, type Locator, type Page } from '@playwright/test';

import { ERP_CONNECTION, NOTICES_CONNECTION } from './support/connection-seeds';
import { copyOfInitialProcess } from './support/process-drafts';
import {
  draftStatus,
  openEditor,
  properties,
} from './support/process-editor-screen';
import type { JsonObject } from './support/process-service/records';
import type { ProcessWorld } from './support/process-service/world';
import { test } from './support/session-test';
import { inWorkspace } from './support/workspaces';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-integration';
const STEP_TITLE = 'Receber pedido';
const BLOCK_KEY = 'registrar';
const HTTP_ACTIVITY = 'Requisição HTTP (versão 1)';
const EMAIL_ACTIVITY = 'Envio de e-mail (versão 1)';
const MISSING_INPUT = 'Campo obrigatório: escreva a expressão.';

/** Um processo novo, só com o rascunho (Início, uma etapa e Fim), sem versão publicada. */
function seedNewProcess(processes: ProcessWorld) {
  processes.seed(
    copyOfInitialProcess({
      id: PROCESS_ID,
      name: 'Pedido integrado',
      stepTitle: STEP_TITLE,
    }),
  );
}

interface InsertParams {
  readonly page: Page;
  /** O nome do tipo na paleta ("Tarefa automatizada", "Enviar mensagem"). */
  readonly kind: string;
}

/** Abre o processo novo no editor e insere o bloco pela paleta, que o deixa selecionado no painel. */
async function insertBlock({ page, kind }: InsertParams): Promise<Locator> {
  await openEditor(page, {
    address: `/processos?processo=${PROCESS_ID}`,
    block: STEP_TITLE,
  });
  await page
    .getByRole('button', { name: `Inserir ${kind}`, exact: true })
    .click();
  const panel = properties(page);
  await expect(panel.getByLabel('Atividade', { exact: true })).toBeVisible();
  return panel;
}

function activitySelect(panel: Locator): Locator {
  return panel.getByLabel('Atividade', { exact: true });
}

function connectionSelect(panel: Locator): Locator {
  return panel.getByLabel('Conexão', { exact: true });
}

interface SavedBlockParams {
  readonly processes: ProcessWorld;
  readonly type: string;
}

interface SavedNode {
  readonly type: string;
  readonly data: JsonObject;
}

interface SavedGraph {
  readonly nodes: readonly SavedNode[];
}

/** O rascunho gravado, no formato do editor, só com o que o teste lê. */
interface SavedDraft {
  readonly graph: SavedGraph;
}

/** Os dados do bloco do tipo pedido no rascunho gravado. */
function savedBlockData({
  processes,
  type,
}: SavedBlockParams): JsonObject | undefined {
  const draft = JSON.parse(processes.draftText(PROCESS_ID)) as SavedDraft;
  return draft.graph.nodes.find((node) => node.type === type)?.data;
}

test.describe('Atividades no editor de processos', () => {
  test('escolhe a requisição HTTP e a conexão, escreve as expressões obrigatórias, vê o resultado e salva o rascunho', async ({
    page,
    processes,
  }) => {
    seedNewProcess(processes);
    processes.connections.seed(ERP_CONNECTION);
    processes.connections.seed(NOTICES_CONNECTION);
    const panel = await insertBlock({ page, kind: 'Tarefa automatizada' });
    await panel
      .getByLabel('Chave nas expressões', { exact: true })
      .fill(BLOCK_KEY);

    await activitySelect(panel).selectOption({ label: HTTP_ACTIVITY });
    await expect(connectionSelect(panel).locator('option')).toHaveText([
      'Escolha a conexão',
      'ERP',
    ]);
    await connectionSelect(panel).selectOption({ label: 'ERP' });
    await expect(panel.getByText(MISSING_INPUT)).toHaveCount(2);
    await panel
      .getByLabel('Expressão de Método', { exact: true })
      .fill('"POST"');
    await panel
      .getByLabel('Expressão de Caminho', { exact: true })
      .fill('"/pedidos"');

    await expect(panel.getByText(MISSING_INPUT)).toHaveCount(0);
    const result = panel.getByRole('group', { name: 'Campos do resultado' });
    await expect(result).toContainText(`etapas.${BLOCK_KEY}.status`);
    await expect(result).toContainText(`etapas.${BLOCK_KEY}.body`);

    await page.getByRole('button', { name: 'Salvar rascunho' }).click();
    await expect(draftStatus(page)).toHaveText('Rascunho salvo no servidor.');
    const saved = savedBlockData({ processes, type: 'automated-task' });
    expect(saved).toMatchObject({
      key: BLOCK_KEY,
      activityType: 'http.request.v1',
      connectionId: ERP_CONNECTION.connectionId,
      inputMappings: [
        { key: 'method', expression: '"POST"' },
        { key: 'path', expression: '"/pedidos"' },
      ],
    });
  });

  test('o envio de mensagem só oferece as atividades de mensagem e as conexões de e-mail', async ({
    page,
    processes,
  }) => {
    seedNewProcess(processes);
    processes.connections.seed(ERP_CONNECTION);
    processes.connections.seed(NOTICES_CONNECTION);
    const panel = await insertBlock({ page, kind: 'Enviar mensagem' });

    await expect(activitySelect(panel).locator('option')).toHaveText([
      'Escolha a atividade',
      EMAIL_ACTIVITY,
    ]);
    await activitySelect(panel).selectOption({ label: EMAIL_ACTIVITY });

    await expect(connectionSelect(panel).locator('option')).toHaveText([
      'Escolha a conexão',
      'Avisos',
    ]);
    await expect(
      panel.getByRole('group', { name: 'Campos do resultado' }),
    ).toContainText('messageId');
  });

  test('sem conexão HTTP no espaço, o bloco avisa e aponta a tela de Conexões', async ({
    page,
    processes,
  }) => {
    seedNewProcess(processes);
    processes.connections.seed(NOTICES_CONNECTION);
    const panel = await insertBlock({ page, kind: 'Tarefa automatizada' });

    await activitySelect(panel).selectOption({ label: HTTP_ACTIVITY });

    await expect(panel).toContainText(
      'Nenhuma conexão HTTP neste espaço. Crie uma em Conexões.',
    );
    await expect(panel.getByRole('link', { name: 'Conexões' })).toHaveAttribute(
      'href',
      inWorkspace('/administracao/conexoes'),
    );
    await expect(connectionSelect(panel)).toHaveCount(0);
  });
});
