import { act, fireEvent, within } from '@testing-library/react';

import type {
  SuggestionOperation,
  SuggestionQuestion,
  UnguaranteedData,
} from '@/shared/api/assistance-contract';
import { fakeProcessApi } from '@/shared/api/process-api-fake';

import {
  body,
  openWorkspace,
  operation,
  press,
  reveal,
  type Screen,
} from '../description/description-test-kit';
import type { BlockData, GraphNode } from '../model/blocks';
import type { ProcessDocument } from '../model/document';
import { block, link } from '../model/test-graph';
import { documentOf } from '../workspace-test-kit';

export const CONDITION = 'etapas.pedido.valor > 1000';
export const APPLIED_CONDITION = 'etapas.pedido.valor >= 1000';
export const DESCRIBE_RULE = 'Descrever a regra';
export const BRANCH_INPUT = 'Condição do ramo Alto';
export const OBSOLETE = 'O rascunho mudou. A proposta foi descartada.';

export interface DesignOptions {
  readonly condition?: string;
  /** Falso deixa a decisão com uma pessoa. */
  readonly automatic?: boolean;
  readonly visibleWhen?: string;
  /** Falso deixa o campo de grupo de fora. */
  readonly grouped?: boolean;
}

const GROUP_FIELD = {
  id: 'f-itens',
  label: 'Itens',
  type: 'group',
  required: false,
  key: 'itens',
  fields: [{ id: 'f-nome', label: 'Nome', type: 'text', required: false }],
};

export function ruleNodes({
  condition = CONDITION,
  automatic = true,
  visibleWhen,
  grouped = false,
}: DesignOptions = {}): GraphNode[] {
  const rule = visibleWhen === undefined ? {} : { visibleWhen };
  const fields = [
    { id: 'f-valor', label: 'Valor', type: 'number', key: 'valor' },
    { id: 'f-obs', label: 'Observação', type: 'text', key: 'obs', ...rule },
  ].map((field) => ({ ...field, required: false }));
  const all = grouped ? [...fields, GROUP_FIELD] : fields;
  return [
    block({ id: 'inicio', type: 'start', data: { label: 'Começo' } }),
    block({
      id: 'pedir',
      type: 'human-task',
      data: {
        label: 'Pedido',
        fields: all as BlockData['fields'],
        key: 'pedido',
      },
    }),
    block({
      id: 'alcada',
      type: 'decision',
      data: {
        label: 'Alçada',
        automatic,
        defaultBranchId: 'normal',
        branches: [
          { id: 'alto', label: 'Alto', condition },
          { id: 'normal', label: 'Normal' },
        ],
      },
    }),
    block({ id: 'fim', type: 'end', data: { label: 'Encerrado' } }),
  ];
}

export function ruleEdges() {
  return [
    link({ source: 'inicio', target: 'pedir' }),
    link({ source: 'pedir', target: 'alcada' }),
    link({ source: 'alcada', target: 'fim', sourceHandle: 'alto' }),
    link({ source: 'alcada', target: 'fim', sourceHandle: 'normal' }),
  ];
}

export function ruleDocument(options: DesignOptions = {}) {
  return documentOf({ nodes: ruleNodes(options), edges: ruleEdges() });
}

/** WHY: com o relógio falso, o `findByText` não termina, e o elemento já está na tela. */
export async function select(label: string) {
  const canvas = body().getByLabelText('Canvas do processo');
  const title = vi.isFakeTimers()
    ? within(canvas).getByText(label)
    : await within(canvas).findByText(label);
  const node = title.closest('.react-flow__node') as HTMLElement;
  fireEvent.keyDown(node, { key: 'Enter' });
}

export async function openDocument(
  document: ReturnType<typeof documentOf>,
): Promise<Screen> {
  const processes = fakeProcessApi([{ name: 'Compras', document }]);
  return openWorkspace({ processes });
}

export async function openOn(label: string, options: DesignOptions = {}) {
  const screen = await openDocument(ruleDocument(options));
  await select(label);
  return screen;
}

export function requestBox() {
  return body().getByRole('textbox', { name: /^descrev/i });
}

export async function sendRequest(command: string = DESCRIBE_RULE) {
  const describe = await body().findAllByRole('button', { name: command });
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  await act(() => Promise.resolve(fireEvent.click(describe[0] as HTMLElement)));
  fireEvent.change(requestBox(), {
    target: { value: 'quero mudar a regra' },
  });
  await press('Pedir');
}

export interface Answer {
  readonly screen: Screen;
  readonly proposed: SuggestionOperation;
  readonly sourceExcerpt?: string;
  readonly suggestionId?: string;
}

export async function answer({
  screen,
  proposed,
  sourceExcerpt = 'mudar',
  suggestionId = 's-1',
}: Answer) {
  screen.fake.addPart(suggestionId, {
    kind: 'operation',
    sourceExcerpt,
    content: { operations: [proposed], openQuestions: [] },
  });
  screen.fake.finish(suggestionId, { status: 'ready' });
  await reveal(1);
}

export async function askQuestion(
  screen: Screen,
  question: SuggestionQuestion,
) {
  screen.fake.addPart('s-1', {
    kind: 'question',
    content: { operations: [], openQuestions: [question] },
  });
  screen.fake.finish('s-1', { status: 'ready' });
  await reveal(1);
}

export interface Unguaranteed {
  readonly screen: Screen;
  readonly data: readonly UnguaranteedData[];
}

/** WHY: o `finish` do falso não aceita a proposta, que é onde vêm os dados sem garantia. */
export function withUnguaranteed({ screen, data }: Unguaranteed) {
  screen.assistance.readSuggestion.mockImplementation(async (command) => {
    const result = await screen.fake.readSuggestion(command);
    if (!result.ok) {
      return result;
    }
    const proposal = { unguaranteedData: data };
    return { ...result, value: { ...result.value, proposal } };
  });
}

export const AT_LEAST = operation({
  type: 'setBranchComparison',
  nodeId: 'alcada',
  branchId: 'alto',
  dataNodeId: 'pedir',
  dataKey: 'valor',
  operator: '>=',
  value: '1000',
});

export function branchCondition() {
  return (body().getByLabelText(BRANCH_INPUT) as HTMLInputElement).value;
}

export function editCondition(value: string) {
  fireEvent.change(body().getByLabelText(BRANCH_INPUT), { target: { value } });
}

export function draftGraph({ processes }: Screen) {
  const id = processes.summaries()[0]?.id as string;
  const document = processes.draftOf(id)?.document ?? {};
  return (document as unknown as ProcessDocument).graph;
}
