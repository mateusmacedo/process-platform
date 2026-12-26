import { expect, type Locator, type Page } from '@playwright/test';

import { OTHER_PERSON } from './support/board-service/baseline';
import { initialProcess, MAIN_PROCESS_ID } from './support/process-documents';
import { openEditor } from './support/process-editor-screen';
import {
  PURCHASE_CONVERSION,
  PURCHASE_SCHEMA,
} from './support/process-service/schema-conversion-sample';
import type { ProcessWorld } from './support/process-service/world';
import { dialog, saveDraft } from './support/process-workspace-screen';
import { memberSession, test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

/** Onde um campo novo entra: o botão que o acrescenta e o começo do caminho dele. */
interface FieldPlace {
  readonly button: string;
  readonly prefix: string;
}

const ROOT: FieldPlace = { button: 'Adicionar campo', prefix: '' };
const IN_ADDRESS: FieldPlace = {
  button: 'Adicionar campo em endereco',
  prefix: 'endereco.',
};
const IN_ITEMS: FieldPlace = {
  button: 'Adicionar campo em itens',
  prefix: 'itens[].',
};

async function openDefinitions(page: Page): Promise<Locator> {
  await page.getByRole('button', { name: /^Definições/ }).click();
  const window = dialog(page, 'Definições do processo');
  await expect(window).toBeVisible();
  return window;
}

/** O campo pelo caminho dele, como `itens[].preco`. */
function fieldAt(window: Locator, path: string): Locator {
  return window.getByRole('listitem', { name: `Campo ${path}`, exact: true });
}

/** O controle do próprio campo, que vem antes dos controles dos campos de dentro. */
function controlOf(field: Locator, label: string): Locator {
  return field.getByLabel(label, { exact: true }).first();
}

interface NewField {
  readonly place: FieldPlace;
  readonly name: string;
  readonly type?: string;
}

async function addField(window: Locator, { place, name, type }: NewField) {
  const { button, prefix } = place;
  await window.getByRole('button', { name: button, exact: true }).click();
  const input = controlOf(fieldAt(window, `${prefix}campo_1`), 'Nome do campo');
  await input.fill(name);
  await input.press('Enter');
  const field = fieldAt(window, `${prefix}${name}`);
  await expect(field).toBeVisible();
  if (type !== undefined) {
    await controlOf(field, 'Tipo').selectOption({ label: type });
  }
}

async function chooseSchema(window: Locator, text: string) {
  await window
    .getByLabel('Arquivo JSON Schema', { exact: true })
    .setInputFiles({
      name: 'pedido.schema.json',
      mimeType: 'application/json',
      buffer: Buffer.from(text),
    });
}

function savedItems(processes: ProcessWorld) {
  const draft = JSON.parse(processes.draftText(MAIN_PROCESS_ID));
  return draft.declarations?.itemDefinitions;
}

/** O processo da base do e2e com o pedido de compra já gravado e um erro que o leva. */
function processWithPurchase() {
  const seed = initialProcess();
  const declarations = {
    typeLanguage: 'https://json-schema.org/draft/2020-12/schema',
    itemDefinitions: [
      { id: 'pedido', structure: PURCHASE_CONVERSION.structure },
    ],
    errors: [
      {
        id: 'e-recusado',
        name: 'Pedido recusado',
        errorCode: 'PED_RECUSADO',
        structureRef: 'pedido',
      },
    ],
    eventDefinitions: [],
  };
  return { ...seed, draft: { ...seed.draft, declarations }, versions: [] };
}

test.describe('editor de processos: estrutura dos itens de dados', () => {
  test('monta o pedido de compra com endereço e itens pela tela', async ({
    page,
    processes,
  }) => {
    await openEditor(page);
    const window = await openDefinitions(page);

    await window.getByRole('button', { name: 'Novo item de dados' }).click();
    await addField(window, { place: ROOT, name: 'numero' });
    await addField(window, {
      place: ROOT,
      name: 'endereco',
      type: 'Grupo de campos',
    });
    await addField(window, { place: IN_ADDRESS, name: 'rua' });
    await addField(window, { place: ROOT, name: 'itens', type: 'Lista' });
    await controlOf(
      fieldAt(window, 'itens'),
      'Cada item da lista',
    ).selectOption({ label: 'Grupo de campos' });
    await addField(window, { place: IN_ITEMS, name: 'preco', type: 'Número' });
    await window.getByRole('button', { name: 'Fechar' }).click();
    await saveDraft(page);

    await expect
      .poll(() => savedItems(processes)?.[0]?.structure)
      .toEqual({
        type: 'object',
        properties: {
          numero: { type: 'string' },
          endereco: {
            type: 'object',
            properties: { rua: { type: 'string' } },
          },
          itens: {
            type: 'array',
            items: {
              type: 'object',
              properties: { preco: { type: 'number' } },
            },
          },
        },
      });
  });

  test('pergunta antes de trocar o tipo de um grupo com campos', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithPurchase());
    await openEditor(page);
    const window = await openDefinitions(page);
    const type = controlOf(fieldAt(window, 'endereco'), 'Tipo');

    await type.selectOption({ label: 'Texto' });
    await expect(
      window.getByText('Trocar o tipo de "endereco" apaga os 2 campos'),
    ).toBeVisible();
    await window.getByRole('button', { name: 'Manter como está' }).click();

    await expect(type).toBeFocused();
    await expect(fieldAt(window, 'endereco.uf')).toBeVisible();
    await type.selectOption({ label: 'Texto' });
    await window.getByRole('button', { name: 'Trocar e apagar' }).click();
    await expect(fieldAt(window, 'endereco.uf')).toHaveCount(0);
  });

  test('importa um JSON Schema, mostra o que não coube e aplica num passo só', async ({
    page,
    processes,
  }) => {
    await openEditor(page);
    const window = await openDefinitions(page);
    const importButton = window.getByRole('button', {
      name: 'Importar JSON Schema como item novo',
    });

    await importButton.click();
    await chooseSchema(window, JSON.stringify(PURCHASE_SCHEMA));

    await expect(
      window.getByRole('list', { name: 'Estrutura que vai entrar' }),
    ).toContainText('preco: Número');
    await expect(
      window.getByRole('list', { name: 'O que não coube' }),
    ).toContainText('Nada é buscado em outro endereço');
    await expect(fieldAt(window, 'numero')).toHaveCount(0);
    await window.getByRole('button', { name: 'Usar esta estrutura' }).click();

    await expect(importButton).toBeFocused();
    await expect(fieldAt(window, 'itens[].preco')).toBeVisible();
    await window.getByRole('button', { name: 'Desfazer' }).click();
    await expect(fieldAt(window, 'numero')).toHaveCount(0);
    await window.getByRole('button', { name: 'Refazer' }).click();
    await expect(fieldAt(window, 'endereco.rua')).toBeVisible();
    await window.getByRole('button', { name: 'Fechar' }).click();
    await saveDraft(page);

    await expect
      .poll(() => savedItems(processes))
      .toEqual([
        {
          id: 'estrutura_1',
          structure: PURCHASE_CONVERSION.structure,
          collection: false,
          documentation: [{ text: 'Pedido de compra aprovado' }],
        },
      ]);
  });

  test('diz por que o arquivo não serve e não muda o item', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithPurchase());
    await openEditor(page);
    const window = await openDefinitions(page);

    await window
      .getByRole('button', { name: 'Importar JSON Schema em pedido' })
      .click();
    await chooseSchema(window, 'numero;preco');

    await expect(window.getByRole('alert')).toHaveText(
      'O arquivo não é um JSON válido.',
    );
    await window.getByRole('button', { name: 'Cancelar a importação' }).click();
    await expect(fieldAt(window, 'itens[].preco')).toBeVisible();
  });

  test('quem só lê vê a estrutura inteira e os dados que o erro leva', async ({
    page,
    processes,
    signIn,
  }) => {
    await signIn(
      memberSession({ person: OTHER_PERSON, permissions: ['processes:read'] }),
    );
    processes.seed(processWithPurchase());
    await openEditor(page);
    const window = await openDefinitions(page);

    await expect(fieldAt(window, 'endereco.uf')).toBeVisible();
    await expect(
      controlOf(fieldAt(window, 'itens[].preco'), 'Nome do campo'),
    ).toBeDisabled();
    await expect(
      window.getByRole('button', { name: /campo|JSON Schema/ }),
    ).toHaveCount(0);
    await window.getByRole('tab', { name: 'Erros' }).click();
    const carried = window.getByLabel('Dados que o erro leva', { exact: true });
    await expect(carried).toHaveValue('pedido');
    await expect(carried).toBeDisabled();
  });
});
