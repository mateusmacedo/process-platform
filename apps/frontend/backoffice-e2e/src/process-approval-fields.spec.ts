import { expect, type Page } from '@playwright/test';

import { dragToArea } from './flow-drag';
import {
  closeFormBuilder,
  defineField,
  fieldsSummary,
  includeField,
  includeNamedField,
  openFormBuilder,
  openPublishedStepDecision,
  summaryLines,
} from './support/form-builder-screen';
import {
  canvas,
  edge,
  openEditor,
  port,
  properties,
  selectNode,
} from './support/process-editor-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

/** Distância do canto de cima à esquerda do canvas até o ponto vazio onde a saída é solta. */
const EMPTY_CORNER = 40;

/** NOTE: o inserido na conexão segue pela saída favorável, e o nome da conexão traz o parecer. */
async function expectInsertedFollowsApprovedExit(page: Page) {
  await expect(
    edge(page, 'Conexão de Aprovação para Fim, Aprovado'),
  ).toHaveCount(1);
}

/**
 * Organiza em coluna e ajusta à tela.
 *
 * WHY: inserida na conexão, a Aprovação fica à direita, e ao ajustar à tela a saída Rejeitado cai sob o minimapa, que
 * puxaria o canvas em vez de começar a ligação; organizados em coluna, os blocos ficam longe dele.
 */
async function arrangeAwayFromMinimap(page: Page) {
  await page.getByRole('button', { name: 'Layout automático' }).click();
  await page.getByRole('button', { name: 'Ajustar à tela' }).click();
}

test.describe('editor de processos: aprovação', () => {
  test('insere a Aprovação na conexão, com as saídas Aprovado e Rejeitado', async ({
    page,
    board,
  }) => {
    board.defineRole({ id: 'role-board', name: 'Diretoria', permissions: [] });
    await openEditor(page);

    await page
      .getByLabel('Inserir bloco na conexão de Primeira etapa para Fim')
      .click();
    await page
      .getByRole('dialog', { name: 'Inserir bloco na conexão' })
      .getByRole('button', { name: /^Aprovação/ })
      .click();

    await expect(port(page, 'Saída Aprovado de Aprovação')).toHaveCount(1);
    await expect(port(page, 'Saída Rejeitado de Aprovação')).toHaveCount(1);
    await expectInsertedFollowsApprovedExit(page);

    await properties(page)
      .getByLabel('Papel aprovador')
      .selectOption('Diretoria');
    await expect(canvas(page).getByText('Aprovador: Diretoria')).toBeVisible();

    await arrangeAwayFromMinimap(page);
    await dragToArea({
      page,
      from: port(page, 'Saída Rejeitado de Aprovação'),
      area: canvas(page),
      offset: { x: EMPTY_CORNER, y: EMPTY_CORNER },
    });
    await page
      .getByRole('dialog', { name: 'Criar bloco ligado à saída' })
      .getByRole('button', { name: /^Fim Encerra o caminho/ })
      .click();

    await expect(
      canvas(page).getByRole('group', {
        name: /^Conexão de Aprovação para .+, Rejeitado$/,
      }),
    ).toHaveCount(1);
  });
});

test.describe('editor de processos: campos a preencher', () => {
  test('define os campos da etapa e aponta nome repetido, nome vazio e lista sem opção', async ({
    page,
  }) => {
    await openEditor(page);
    await selectNode(page, 'Primeira etapa');
    await expect(fieldsSummary(page)).toContainText('Nenhum campo');
    const builder = await openFormBuilder(page, 'Primeira etapa');

    await includeField(builder, 'Texto curto');
    await expect(builder.getByLabel('Nome do campo 1')).toHaveValue('Campo 1');
    await defineField({
      builder,
      position: 1,
      name: 'Valor',
      type: 'Número',
      required: true,
    });

    await includeField(builder, 'Texto curto');
    await defineField({ builder, position: 2, name: 'valor' });
    await expect(builder).toContainText('Já existe um campo com este nome.');

    await builder.getByLabel('Nome do campo 2').fill('');
    await expect(builder).toContainText('Dê um nome ao campo.');

    await defineField({
      builder,
      position: 2,
      name: 'Motivo',
      type: 'Lista de opções',
    });
    await expect(builder).toContainText('Escreva ao menos uma opção.');

    await builder.getByLabel('Opções do campo Motivo').fill('Compra\nVenda');
    await closeFormBuilder(builder);
    await expect(summaryLines(page)).toHaveText([
      'Valor (Número, obrigatório)',
      'Motivo (Lista de opções)',
    ]);
  });

  test('pede na decisão da etapa os campos obrigatórios da versão publicada', async ({
    page,
    board,
    processes,
  }) => {
    await openEditor(page);
    await selectNode(page, 'Primeira etapa');
    const builder = await openFormBuilder(page, 'Primeira etapa');
    await includeNamedField({ builder, type: 'Número', name: 'Valor' });
    await builder.getByLabel('Campo Valor obrigatório').check();
    await includeNamedField({
      builder,
      type: 'Lista de opções',
      name: 'Motivo',
    });
    await builder.getByLabel('Campo Motivo obrigatório').check();
    await builder.getByLabel('Opções do campo Motivo').fill('Compra\nVenda');
    await closeFormBuilder(builder);

    const { section, dialog } = await openPublishedStepDecision({
      page,
      board,
      processes,
    });
    await expect(dialog).toContainText('Etapa, na versão 2 do processo.');
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();
    await expect(dialog.getByRole('alert')).toHaveText(
      'Preencha: Valor, Motivo.',
    );

    await dialog.getByLabel('Valor', { exact: true }).fill('1500');
    await dialog.getByLabel('Motivo', { exact: true }).selectOption('Venda');
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(dialog).toBeHidden();
    await expect(section).toContainText('O processo terminou: Concluído.');
  });
});
