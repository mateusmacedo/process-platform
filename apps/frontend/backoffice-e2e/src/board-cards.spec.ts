import { expect } from '@playwright/test';

import { card, cardTitles, openBoard, openCard } from './support/board-screen';
import type { BoardWorld } from './support/board-service/world';
import { test } from './support/session-test';

/** As propriedades do esquema de campos do tipo "Pedido", como o serviço guardou. */
function pedidoFields(board: BoardWorld): Readonly<Record<string, unknown>> {
  const pedido = board.boards[0]?.cardTypes.find(
    (type) => type.name === 'Pedido',
  );
  const properties = pedido?.fields.properties;
  return typeof properties === 'object' && properties !== null
    ? (properties as Record<string, unknown>)
    : {};
}

test.describe('quadro kanban: busca, arquivo e etiquetas do card', () => {
  test('a busca esmaece os cards que não batem e a barra leva até ela', async ({
    page,
  }) => {
    await openBoard(page);
    const search = page.getByRole('searchbox', { name: 'Buscar cards' });

    await page.locator('body').press('/');
    await expect(search).toBeFocused();

    await page.keyboard.type('qd-4');
    await expect(page.getByText('1 de 4 cards')).toBeVisible();
    await expect(card(page, 'Item 1')).toHaveClass(/kanban-card--dimmed/);
    await expect(card(page, 'Item 4')).not.toHaveClass(/kanban-card--dimmed/);
  });

  test('arquiva o card pelo painel e restaura pela lista de arquivados', async ({
    page,
  }) => {
    await openBoard(page);
    const details = await openCard(page, 'Item 4');
    await details.getByRole('button', { name: 'Arquivar card' }).click();
    await expect(cardTitles(page, 'Em andamento')).toHaveCount(0);

    await page.getByRole('button', { name: 'Arquivados (1)' }).click();
    const list = page.getByRole('dialog', { name: 'Cards arquivados' });
    await list.getByRole('button', { name: 'Restaurar Item 4' }).click();
    await list.getByRole('button', { name: 'Fechar', exact: true }).click();
    await expect(cardTitles(page, 'Em andamento')).toHaveText(['Item 4']);
  });

  test('abre o card pelo endereço e marca etiqueta e checklist', async ({
    page,
  }) => {
    await page.goto('/quadro?card=QD-1');
    const details = page.getByRole('dialog', { name: 'Detalhes do card' });
    await expect(details.getByLabel('Título')).toHaveValue('Item 1');

    await details
      .getByRole('group', { name: 'Etiquetas' })
      .getByRole('checkbox', { name: 'Urgente' })
      .check();
    await details.getByRole('checkbox', { name: 'Segundo passo' }).check();
    await expect(card(page, 'Item 1')).toContainText('Urgente');
    await expect(card(page, 'Item 1')).toContainText(
      'Checklist: 2 de 2 itens feitos',
    );

    await page.keyboard.press('Escape');
    await page.getByRole('button', { name: /^Etiquetas/ }).click();
    await page
      .getByRole('group', { name: 'Mostrar cards com' })
      .getByRole('checkbox', { name: 'Urgente' })
      .check();
    await expect(card(page, 'Item 2')).toHaveClass(/kanban-card--dimmed/);
    await expect(card(page, 'Item 4')).not.toHaveClass(/kanban-card--dimmed/);
  });
});

test.describe('quadro kanban: tipo, responsável, comentário e anexo do card', () => {
  test('cria um tipo de card com um campo, põe no card com o valor e filtra pelo tipo', async ({
    page,
    board,
  }) => {
    await openBoard(page);
    await page.getByRole('button', { name: /^Tipos/ }).click();
    await page.getByRole('button', { name: 'Gerenciar tipos' }).click();
    const types = page.getByRole('dialog', { name: 'Tipos de card do quadro' });
    await types.getByLabel('Nome do novo tipo').fill('Pedido');
    await types.getByRole('button', { name: 'Criar' }).click();
    await expect(types.getByLabel('Nome do tipo Pedido')).toBeVisible();
    await types
      .getByRole('button', { name: 'Campos do tipo Pedido (0)' })
      .click();
    const newField = types.getByRole('form', { name: 'Novo campo' });
    await newField.getByLabel('Rótulo').fill('Nota fiscal');
    await newField.getByRole('button', { name: 'Adicionar campo' }).click();
    await expect(
      types.getByRole('group', { name: 'Campos de Pedido' }),
    ).toContainText('Nota fiscal (Texto)');
    await types.getByRole('button', { name: 'Fechar', exact: true }).click();
    await expect
      .poll(() => Object.keys(pedidoFields(board)))
      .toEqual(['nota_fiscal']);

    await openCard(page, 'Item 1');
    const details = page.getByRole('dialog', { name: 'Detalhes do card' });
    await details.getByLabel('Tipo').selectOption({ label: 'Pedido' });
    await expect(card(page, 'Item 1')).toContainText('Tipo: Pedido');
    await details.getByLabel('Nota fiscal').fill('NF-123');
    await details.getByLabel('Nota fiscal').blur();
    await expect
      .poll(() => board.cardByTitle('Item 1')?.fields.nota_fiscal)
      .toBe('NF-123');
    await page.keyboard.press('Escape');

    await page.getByRole('button', { name: /^Tipos/ }).click();
    await page
      .getByRole('group', { name: 'Mostrar cards do tipo' })
      .getByRole('checkbox', { name: 'Pedido' })
      .check();
    await expect(card(page, 'Item 1')).not.toHaveClass(/kanban-card--dimmed/);
    await expect(card(page, 'Item 2')).toHaveClass(/kanban-card--dimmed/);
  });

  test('configura a conclusão, e o card ganha responsável do workspace, comentário e anexo', async ({
    page,
  }) => {
    await openBoard(page);
    await page.getByRole('button', { name: 'Configurar quadro' }).click();
    const dialog = page.getByRole('dialog', { name: 'Configurar quadro' });
    await dialog
      .getByLabel('Coluna de conclusão')
      .selectOption({ label: 'Em andamento' });
    await dialog.getByRole('button', { name: 'Salvar' }).click();
    await expect(dialog).toBeHidden();

    const parent = card(page, 'Item 1');
    await expect(parent).toContainText('0/2 filhos');

    const details = await openCard(page, 'Item 2');
    await details
      .getByLabel('Responsável')
      .selectOption({ label: 'Ana Souza' });
    await details.getByLabel('Novo comentário').fill('Revisar amanhã');
    await details.getByRole('button', { name: 'Comentar' }).click();
    await details.getByLabel('Endereço do link').fill('https://exemplo.com');
    await details.getByRole('button', { name: 'Anexar link' }).click();
    await details.getByLabel('Coluna').selectOption({ label: 'Em andamento' });

    await expect(parent).toContainText('1/2 filhos');
    await expect(card(page, 'Item 2')).toContainText('AS');
    await expect(details.getByText('Revisar amanhã')).toBeVisible();
    await expect(
      details.getByRole('button', { name: 'Excluir o comentário de Usuário' }),
    ).toBeVisible();
    await expect(
      details.getByRole('link', { name: 'https://exemplo.com' }),
    ).toBeVisible();
  });
});
