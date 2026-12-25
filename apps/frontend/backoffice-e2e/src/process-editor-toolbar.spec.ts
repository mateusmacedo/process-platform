import { expect, type Page } from '@playwright/test';

import { dragBetween } from './flow-drag';
import {
  edge,
  issueStatus,
  nodes,
  openEditor,
  port,
  properties,
  selectNode,
  selectWithOthers,
  toolbar,
} from './support/process-editor-screen';
import { circleOf, partStyleOf } from './support/process-element-shapes';
import { singleStepSimulation } from './support/process-service/simulation-answers';
import { missingConnections } from './support/process-service/validation-answers';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

/** NOTE: o canvas do editor continua com os blocos depois de fechar a simulação, por botão ou clicando fora. */
async function expectCanvasKeepsItsBlocks(page: Page) {
  await expect(nodes(page).first()).toBeVisible();
}

test.describe('editor de processos: reconexão, barra e foco', () => {
  test('simula o processo e conclui a primeira etapa sem gravar nada', async ({
    page,
    processes,
  }) => {
    processes.answerSimulation(
      singleStepSimulation({ step: 'task-1', name: 'Primeira etapa' }),
    );
    await openEditor(page);
    await toolbar(page).getByRole('button', { name: 'Simular' }).click();
    const simulation = page.getByRole('dialog', { name: 'Simular o processo' });
    const active = simulation.getByRole('list', { name: 'Etapas ativas' });
    await expect(
      active.getByRole('heading', { name: 'Primeira etapa' }),
    ).toBeVisible();

    await active.getByRole('button', { name: 'Concluir' }).first().click();
    await expect(
      active.getByRole('heading', { name: 'Primeira etapa' }),
    ).toHaveCount(0);
    await simulation
      .getByRole('button', { name: 'Fechar', exact: true })
      .click();
    await expect(simulation).toHaveCount(0);
    await expectCanvasKeepsItsBlocks(page);
    await toolbar(page).getByRole('button', { name: 'Simular' }).click();
    await expect(simulation).toBeVisible();
    await page.mouse.click(5, 5);
    await expect(simulation).toHaveCount(0);
    await expectCanvasKeepsItsBlocks(page);
  });

  test('religa a ponta da conexão e explica quando recusa', async ({
    page,
  }) => {
    await openEditor(page);
    await page.getByRole('button', { name: 'Inserir Fim' }).click();
    await properties(page)
      .getByLabel('Título', { exact: true })
      .fill('Encerrar');
    await page.getByRole('button', { name: 'Layout automático' }).click();
    await page.getByRole('button', { name: 'Ajustar à tela' }).click();

    await dragBetween({
      page,
      from: edge(page, 'Conexão de Primeira etapa para Fim').locator(
        '.react-flow__edgeupdater-target',
      ),
      to: port(page, 'Entrada de Encerrar'),
    });
    await expect(
      edge(page, 'Conexão de Primeira etapa para Encerrar'),
    ).toHaveCount(1);

    await dragBetween({
      page,
      from: edge(page, 'Conexão de Primeira etapa para Encerrar').locator(
        '.react-flow__edgeupdater-target',
      ),
      to: port(page, 'Entrada de Primeira etapa'),
    });
    await expect(
      page.getByRole('alert').filter({ hasText: 'Conexão recusada' }),
    ).toHaveText('Conexão recusada: o bloco não pode ligar a ele mesmo.');
    await expect(
      edge(page, 'Conexão de Primeira etapa para Encerrar'),
    ).toHaveCount(1);
  });

  test('distribui três blocos com espaços iguais', async ({ page }) => {
    await openEditor(page);
    await selectWithOthers(page, ['Início', 'Primeira etapa', 'Fim']);

    await page.getByRole('button', { name: 'Alinhar', exact: true }).click();
    await page.getByRole('button', { name: 'Distribuir na vertical' }).click();

    const tops: number[] = [];
    for (const text of ['Início', 'Primeira etapa', 'Fim']) {
      const box = await nodes(page)
        .filter({ hasText: text })
        .first()
        .boundingBox();
      tops.push(box?.y ?? 0);
    }
    expect(tops[1] - tops[0]).toBeCloseTo(tops[2] - tops[1], 0);
  });

  test('habilita a barra conforme histórico e seleção e mostra o foco', async ({
    page,
  }) => {
    await openEditor(page);
    const button = (name: string) =>
      toolbar(page).getByRole('button', { name, exact: true });
    await expect(button('Desfazer')).toBeDisabled();
    await expect(button('Duplicar')).toBeDisabled();
    await expect(button('Alinhar')).toBeDisabled();

    await selectNode(page, 'Primeira etapa');
    await expect(button('Duplicar')).toBeEnabled();
    await expect(button('Alinhar')).toBeDisabled();
    await selectWithOthers(page, ['Primeira etapa', 'Fim']);
    await expect(button('Alinhar')).toBeEnabled();

    await page.getByRole('button', { name: 'Inserir Etapa' }).click();
    await expect(button('Desfazer')).toBeEnabled();

    const focused = nodes(page).filter({ hasText: 'Início' }).first();
    await page.keyboard.press('Tab');
    await focused.focus();
    await expect(focused).toBeFocused();
    const ring = { element: circleOf(focused), part: '::after' } as const;
    expect(await partStyleOf({ ...ring, property: 'border-top-style' })).toBe(
      'solid',
    );
    expect(await partStyleOf({ ...ring, property: 'border-top-width' })).toBe(
      '2px',
    );
  });
});

test.describe('editor de processos: acessibilidade', () => {
  test('declara atalhos, nomeia as portas e anuncia os problemas', async ({
    page,
    processes,
  }) => {
    processes.answerValidation(missingConnections);
    await openEditor(page);

    await expect(
      page.getByRole('button', { name: 'Desfazer' }),
    ).toHaveAttribute('aria-keyshortcuts', 'Control+Z Meta+Z');
    await expect(port(page, 'Saída de Início')).toHaveCount(1);
    await expect(port(page, 'Entrada de Primeira etapa')).toHaveCount(1);
    await expect(
      page.getByRole('search', { name: 'Busca no processo' }),
    ).toBeVisible();

    await page
      .getByRole('button', { name: 'Inserir Decisão exclusiva' })
      .click();
    await expect(port(page, 'Ramo Sim de Decisão exclusiva')).toHaveCount(1);
    await expect(issueStatus(page)).toHaveText('3 problemas: 3 erros');
  });
});
