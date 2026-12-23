import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './board-screen';
import type { BoardWorld } from './board-service/world';
import { seedBinding } from './board-setup';
import {
  openCardProcess,
  openStepDecision,
  startLinkedProcess,
} from './card-process-screen';
import { EXAMPLE_PROCESS, MAIN_PROCESS_ID } from './process-documents';
import {
  connect,
  type DraftParams,
  endNode,
  startNode,
} from './process-drafts';
import { properties } from './process-editor-screen';
import type { ProcessWorld } from './process-service/world';
import { publish } from './process-workspace-screen';

/** O nome do resumo e da lista de campos; o "Para cada" usa outro. */
const STEP_FIELDS_LEGEND = 'Campos a preencher';

/** O bloco do processo de três campos. */
export const THREE_FIELDS_STEP = 'Coletar';

/** Início > Coletar (Valor, Motivo e Vencimento, nesta ordem) > Fim. */
export const THREE_FIELDS_DRAFT: DraftParams = {
  nodes: [
    startNode({ x: 40, y: 0 }),
    {
      id: 'collect',
      type: 'human-task',
      position: { x: 0, y: 120 },
      data: {
        label: THREE_FIELDS_STEP,
        role: 'Estoque',
        fields: [
          { id: 'f-valor', label: 'Valor', type: 'number', required: true },
          {
            id: 'f-motivo',
            label: 'Motivo',
            type: 'choice',
            options: ['Compra', 'Venda'],
            required: false,
          },
          {
            id: 'f-vencimento',
            label: 'Vencimento',
            type: 'date',
            required: false,
          },
        ],
      },
    },
    endNode({ x: 40, y: 300 }),
  ],
  edges: [
    connect({ source: 'start', target: 'collect' }),
    connect({ source: 'collect', target: 'end' }),
  ],
};

/** As linhas do resumo dos campos no painel, uma por campo, como "Valor (Número, obrigatório)". */
export function summaryLines(page: Page): Locator {
  return fieldsSummary(page).getByRole('listitem');
}

/** O resumo dos campos no painel de propriedades. */
export function fieldsSummary(page: Page): Locator {
  return properties(page).getByRole('group', { name: STEP_FIELDS_LEGEND });
}

export function openBuilderButton(page: Page): Locator {
  return properties(page).getByRole('button', { name: 'Abrir o construtor' });
}

/** A janela do construtor do bloco. */
export function formBuilder(page: Page, block: string): Locator {
  return page.getByRole('dialog', { name: `Formulário de "${block}"` });
}

/** Abre o construtor do bloco selecionado pelo botão do painel. */
export async function openFormBuilder(
  page: Page,
  block: string,
): Promise<Locator> {
  await openBuilderButton(page).click();
  const builder = formBuilder(page, block);
  await expect(builder).toBeVisible();
  return builder;
}

export async function closeFormBuilder(builder: Locator) {
  await builder.getByRole('button', { name: 'Fechar', exact: true }).click();
  await expect(builder).toBeHidden();
}

/** A lista dos tipos de campo, de onde se arrasta ou se inclui. */
export function typePalette(builder: Locator): Locator {
  return builder.getByRole('region', { name: 'Tipos de campo' });
}

export function includeButton(builder: Locator, type: string): Locator {
  return builder.getByRole('button', { name: `Incluir ${type}`, exact: true });
}

/** O item de um tipo na paleta, que é o que se arrasta. */
export function paletteType(builder: Locator, type: string): Locator {
  const include = builder
    .page()
    .getByRole('button', { name: `Incluir ${type}`, exact: true });
  return typePalette(builder).getByRole('listitem').filter({ has: include });
}

/** A área do formulário em montagem, onde se solta o que é arrastado. */
export function formArea(builder: Locator): Locator {
  return builder.getByRole('region', { name: STEP_FIELDS_LEGEND });
}

/** Os botões que selecionam os campos, na ordem do formulário. */
export function fieldSelectors(builder: Locator): Locator {
  return builder.getByRole('button', { name: /^Selecionar o campo / });
}

function selectorName(name: string): string {
  return `Selecionar o campo ${name}`;
}

/** A linha de um campo no formulário, pelo nome dele. */
export function fieldCard(builder: Locator, name: string): Locator {
  const selector = builder
    .page()
    .getByRole('button', { name: selectorName(name), exact: true });
  return formArea(builder).getByRole('listitem').filter({ has: selector });
}

export async function selectField(builder: Locator, name: string) {
  await builder
    .getByRole('button', { name: selectorName(name), exact: true })
    .click();
}

/** A chave do campo selecionado, vazia enquanto ela acompanha o nome. */
export function fieldKey(builder: Locator, name: string): Locator {
  return builder.getByLabel(`Chave nas expressões do campo ${name}`, {
    exact: true,
  });
}

/** Confere os campos do formulário, pelo nome, na ordem em que aparecem. */
export async function expectFieldOrder(
  builder: Locator,
  names: readonly string[],
) {
  const selectors = fieldSelectors(builder);
  await expect(selectors).toHaveCount(names.length);
  for (const [index, name] of names.entries()) {
    await expect(selectors.nth(index)).toHaveAccessibleName(selectorName(name));
  }
}

/** Inclui um campo do tipo depois do selecionado; o campo novo fica selecionado. */
export async function includeField(builder: Locator, type: string) {
  await includeButton(builder, type).click();
}

export interface NamedFieldParams {
  readonly builder: Locator;
  readonly type: string;
  readonly name: string;
}

export async function includeNamedField({
  builder,
  type,
  name,
}: NamedFieldParams) {
  await includeField(builder, type);
  await builder.getByLabel(/^Nome do campo \d+$/).fill(name);
}

export interface FieldDefinitionParams {
  readonly builder: Locator;
  readonly position: number;
  readonly name: string;
  readonly type?: string;
  readonly required?: boolean;
}

/** Dá nome, tipo e obrigatoriedade ao campo selecionado, que está na posição indicada. */
export async function defineField({
  builder,
  position,
  name,
  type,
  required = false,
}: FieldDefinitionParams) {
  await builder.getByLabel(`Nome do campo ${position}`).fill(name);
  if (type !== undefined) {
    await builder.getByLabel(`Tipo do campo ${name}`).selectOption({
      label: type,
    });
  }
  if (required) {
    await builder.getByLabel(`Campo ${name} obrigatório`).check();
  }
}

export interface FieldRuleParams {
  readonly builder: Locator;
  /** O campo que passa a depender de outro; precisa estar selecionado. */
  readonly field: string;
  /** O campo anterior que decide. */
  readonly cited: string;
  /** A opção do campo citado que faz o campo aparecer. */
  readonly option: string;
}

/** Faz o campo selecionado aparecer só com uma opção de uma lista anterior, pelo menu "Quando mostrar". */
export async function showOnlyWhenChosen({
  builder,
  field,
  cited,
  option,
}: FieldRuleParams) {
  await builder.getByRole('radio', { name: 'Só quando...' }).check();
  await builder
    .getByLabel(`Campo que decide se ${field} aparece`)
    .selectOption({ label: cited });
  await builder
    .getByLabel(`Valor da regra do campo ${field}`)
    .selectOption({ label: option });
}

export interface PublishedStepParams {
  readonly page: Page;
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
}

export interface PublishedStepDecision {
  /** A seção "Processo" do card. */
  readonly section: Locator;
  /** A janela de decisão da etapa. */
  readonly dialog: Locator;
}

/**
 * Publica a versão 2 do processo da base com o que está no editor, vincula essa versão à coluna concluída e abre no
 * card a decisão da "Primeira etapa".
 */
export async function openPublishedStepDecision({
  page,
  board,
  processes,
}: PublishedStepParams): Promise<PublishedStepDecision> {
  await publish(page, 2);
  await expect
    .poll(() => processes.versionNumbers(MAIN_PROCESS_ID))
    .toEqual([1, 2]);
  seedBinding({
    board,
    binding: {
      triggerColumnId: 'done',
      processId: MAIN_PROCESS_ID,
      processVersion: 2,
    },
  });

  await openBoard(page);
  const section = await openCardProcess({ page, cardTitle: 'Item 1' });
  await startLinkedProcess({
    section,
    binding: `${EXAMPLE_PROCESS}, versão 2`,
  });
  const dialog = await openStepDecision({
    page,
    section,
    stepName: 'Primeira etapa',
  });
  return { section, dialog };
}
