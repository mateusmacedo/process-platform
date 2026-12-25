import { expect, type Locator, type Page } from '@playwright/test';

import { canvas, nodes, openEditor } from './support/process-editor-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const EXCLUSIVE_GATEWAY_SYMBOL =
  '.process-symbol--gateway.process-symbol--marker-exclusive';
/** No canvas, o símbolo do evento é a forma dele. */
const TIMER_EVENT_SHAPE =
  '.process-shape .process-symbol--intermediate-event.process-symbol--marker-timer';
/** No canvas, a forma da atividade é o próprio bloco, com a engrenagem no canto. */
const SERVICE_TASK_SHAPE =
  '.process-activity--task .process-activity__type .process-marker--service';

/** A biblioteca de blocos, à esquerda do canvas. */
function library(page: Page): Locator {
  return page.getByRole('region', { name: 'Blocos' });
}

/** O campo de busca de blocos da biblioteca ou do seletor. */
function blockSearch(scope: Locator): Locator {
  return scope.getByRole('searchbox', { name: 'Buscar bloco' });
}

/** Os botões "Inserir <bloco>" da biblioteca, um por tipo à mostra. */
function insertButtons(page: Page): Locator {
  return library(page).getByRole('button', { name: /^Inserir / });
}

test.describe('editor de processos: catálogo de blocos', () => {
  test('mostra na biblioteca o símbolo e o nome em BPMN de cada bloco', async ({
    page,
  }) => {
    await openEditor(page);
    const decision = library(page)
      .getByRole('listitem')
      .filter({ hasText: 'Decisão exclusiva' });

    await expect(decision.locator(EXCLUSIVE_GATEWAY_SYMBOL)).toBeVisible();
    await expect(
      decision.getByText('BPMN: Gateway exclusivo (divergente)', {
        exact: true,
      }),
    ).toBeVisible();
    await expect(
      library(page).getByText(
        'Próprio da plataforma; no BPMN, o mais próximo é Atividade em laço',
        { exact: true },
      ),
    ).toBeVisible();
  });

  test('filtra a biblioteca pela notação, sem acento, e avisa a busca vazia', async ({
    page,
  }) => {
    await openEditor(page);
    const search = blockSearch(library(page));
    const insertStep = library(page).getByRole('button', {
      name: 'Inserir Etapa',
    });
    const notice = library(page).getByRole('status');

    await search.fill('gateway');
    await expect(insertButtons(page)).toHaveCount(6);
    await expect(insertStep).toHaveCount(0);

    await search.fill('decisao');
    await expect(
      library(page).getByRole('button', { name: 'Inserir Decisão exclusiva' }),
    ).toBeVisible();
    await expect(insertStep).toHaveCount(0);

    await search.fill('inexistente');
    await expect(notice).toHaveText('Nenhum bloco encontrado.');
    await expect(insertButtons(page)).toHaveCount(0);

    await search.fill('');
    await expect(insertStep).toBeVisible();
    await expect(notice).toBeEmpty();
  });

  test('insere o bloco achado pela busca, com o símbolo dele no canvas', async ({
    page,
  }) => {
    await openEditor(page);
    await blockSearch(library(page)).fill('timer');

    await library(page)
      .getByRole('button', { name: 'Inserir Temporizador' })
      .click();

    await expect(nodes(page)).toHaveCount(4);
    const inserted = nodes(page).filter({ hasText: 'Temporizador' });
    await expect(inserted.locator(TIMER_EVENT_SHAPE)).toBeVisible();
  });

  test('busca no seletor aberto numa conexão e insere o bloco escolhido', async ({
    page,
  }) => {
    await openEditor(page);
    await page
      .getByLabel('Inserir bloco na conexão de Início para Primeira etapa')
      .click();
    const picker = page.getByRole('dialog', {
      name: 'Inserir bloco na conexão',
    });

    await blockSearch(picker).fill('service task');
    await expect(picker.getByRole('button', { name: /^Etapa/ })).toHaveCount(0);
    const option = picker.getByRole('button', { name: /^Tarefa automatizada/ });
    await expect(option).toHaveAccessibleDescription('BPMN: Tarefa de serviço');
    await option.click();

    await expect(picker).toBeHidden();
    await expect(nodes(page)).toHaveCount(4);
    await expect(canvas(page).locator('.react-flow__edge')).toHaveCount(3);
    const inserted = nodes(page).filter({ hasText: 'Tarefa automatizada' });
    await expect(inserted.locator(SERVICE_TASK_SHAPE)).toBeVisible();
  });
});
