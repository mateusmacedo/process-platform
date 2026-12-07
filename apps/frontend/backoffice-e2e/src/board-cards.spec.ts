import { expect } from '@playwright/test';

import {
  addCard,
  card,
  cardTitles,
  lane,
  openBoard,
  openCard,
} from './support/board-screen';
import type { BoardWorld } from './support/board-service/world';
import { test } from './support/session-test';

const NEW_BOARD_NAME = 'Operações de TI';

/** Os cards da coluna "A fazer" do quadro criado pela tela, como o serviço guardou. */
function newBoardTodo(board: BoardWorld): readonly string[] {
  const created = board.boards.find((item) => item.name === NEW_BOARD_NAME);
  if (created === undefined) {
    return [];
  }
  return board.cardTitles({ columnName: 'A fazer', boardId: created.id });
}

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

test.describe('quadro kanban: busca, arquivo e dados do card', () => {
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

  test('a coluna cheia com bloqueio recusa o card arrastado com o 409 do serviço', async ({
    page,
    board,
  }) => {
    await openBoard(page);
    const doing = lane(page, 'Em andamento');
    await page
      .getByRole('button', { name: 'Ações da coluna Em andamento' })
      .click();
    await doing.getByRole('button', { name: 'Limite de cards' }).click();
    await page.getByLabel('Máximo de cards').fill('1');
    await page
      .getByRole('checkbox', {
        name: 'Bloquear a entrada de cards com a coluna cheia',
      })
      .check();
    await page.getByRole('button', { name: 'Salvar' }).click();
    await expect(doing.getByText(/^Coluna cheia: 1 de 1 cards/)).toBeVisible();

    await card(page, 'Item 1').dragTo(doing);
    await expect(page.getByText(/Em andamento está com 1 de 1/)).toBeVisible();
    await expect(cardTitles(page, 'Em andamento')).toHaveText(['Item 4']);
    await expect(cardTitles(page, 'A fazer')).toContainText(['Item 1']);
    expect(board.cardTitles({ columnName: 'Em andamento' })).toEqual([
      'Item 4',
    ]);
  });

  test('cria outro quadro com prefixo próprio e volta ao principal', async ({
    page,
    board,
  }) => {
    await openBoard(page);
    await page.getByRole('button', { name: 'Novo quadro' }).click();
    const dialog = page.getByRole('dialog', { name: 'Novo quadro' });
    await dialog.getByLabel('Nome do quadro').fill(NEW_BOARD_NAME);
    await expect(dialog.getByLabel('Prefixo do código dos cards')).toHaveValue(
      'ODT',
    );
    await dialog.getByRole('button', { name: 'Criar' }).click();

    await expect(page).not.toHaveURL(/quadro=board-1/);
    await expect(page).toHaveURL(/quadro=/);
    await page.getByRole('button', { name: 'Adicionar coluna' }).click();
    const columnName = page.getByRole('textbox', {
      name: 'Nome da nova coluna',
    });
    await columnName.fill('A fazer');
    await columnName.press('Enter');
    await addCard({ page, laneName: 'A fazer', title: 'Trocar servidor' });
    await expect(lane(page, 'A fazer').getByText('ODT-1')).toBeVisible();
    // WHY: o quadro novo e o card dele são gravados no servidor um instante depois; recarregar antes disso abriria o
    // quadro principal, o único que o servidor conhece.
    await expect.poll(() => newBoardTodo(board)).toEqual(['Trocar servidor']);

    await page.reload();
    await expect(
      page.getByLabel('Quadro', { exact: true }).locator('option:checked'),
    ).toHaveText(NEW_BOARD_NAME);
    await expect(cardTitles(page, 'A fazer')).toHaveText(['Trocar servidor']);

    await page.getByLabel('Quadro', { exact: true }).selectOption({
      label: 'Quadro principal',
    });
    await expect(page).toHaveURL(/quadro=board-1/);
    await expect(cardTitles(page, 'A fazer').first()).toHaveText('Item 1');
  });

  test('oculta, bloqueia e arquiva pela coluna de arquivados', async ({
    page,
  }) => {
    // WHY: o arraste precisa do card e da coluna de arquivados, a última, na tela ao mesmo tempo.
    await page.setViewportSize({ width: 1680, height: 900 });
    await openBoard(page);
    const doing = lane(page, 'Em andamento');
    await page
      .getByRole('button', { name: 'Ações da coluna Em andamento' })
      .click();
    await doing.getByRole('button', { name: 'Bloquear coluna' }).click();
    await expect(doing.getByText(/^Coluna bloqueada: libere/)).toBeVisible();
    await expect(
      doing.getByRole('button', { name: 'Adicionar card' }),
    ).toHaveCount(0);

    const archive = lane(page, 'Arquivados');
    await card(page, 'Item 1').dragTo(
      archive.getByRole('heading', { name: 'Arquivados' }),
    );
    await expect(archive.getByText('Item 1')).toBeVisible();
    await archive
      .getByRole('button', { name: 'Ver Item 1, arquivado' })
      .click();
    const view = page.getByRole('dialog', { name: /^Card arquivado QD-1/ });
    await expect(view.getByText('Só leitura', { exact: false })).toBeVisible();
    await view.getByRole('button', { name: 'Fechar' }).click();

    await page
      .getByRole('button', { name: 'Ações da coluna Concluído' })
      .click();
    await lane(page, 'Concluído')
      .getByRole('button', { name: 'Ocultar coluna' })
      .click();
    await expect(lane(page, 'Concluído')).toHaveCount(0);
    await page.getByRole('button', { name: 'Colunas ocultas (1)' }).click();
    await page.getByRole('button', { name: 'Mostrar Concluído' }).click();
    await expect(lane(page, 'Concluído')).toBeVisible();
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

  test('mostra a lista ordenável e as linhas por card pai', async ({
    page,
  }) => {
    await openBoard(page);
    await page.getByRole('button', { name: 'Lista' }).click();
    const table = page.getByRole('table');
    await expect(table.getByRole('row')).toHaveCount(5);
    await table.getByRole('button', { name: 'Coluna' }).click();
    await table.getByRole('button', { name: 'Coluna' }).click();
    await expect(table.getByRole('row').nth(1)).toContainText('Em andamento');

    await page.getByRole('button', { name: 'Quadro', exact: true }).click();
    await page.getByLabel('Linhas por card pai').check();
    const parentRow = page.getByRole('region', { name: 'QD-1 Item 1' });
    await expect(
      parentRow.getByRole('group', { name: 'A fazer em Item 1' }),
    ).toContainText('Item 2');
    await expect(
      page.getByRole('region', { name: 'Sem card pai' }),
    ).toContainText('Item 4');
  });
});
