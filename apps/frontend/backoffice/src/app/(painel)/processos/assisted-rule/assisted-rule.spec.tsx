import { act, fireEvent, within } from '@testing-library/react';

import type { SuggestionOperation } from '@/shared/api/assistance-contract';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { PROCESS_PERMISSION_NAMES } from '@/shared/process/process-providers-test-kit';

import {
  body,
  openWorkspace,
  operation,
  press,
  pressNow,
  reveal,
  type Screen,
  saves,
  until,
} from '../description/description-test-kit';
import type { BlockData } from '../model/blocks';
import type { ProcessDocument } from '../model/document';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { documentOf } from '../workspace-test-kit';

const CONDITION = 'etapas.pedido.valor > 1000';
const ADVANCED = 'etapas.pedido.valor > 1000 && etapas.pedido.valor < 5000';
const DESCRIBE_RULE = 'Descrever a regra';
const DESCRIBE_DEADLINE = 'Descrever o prazo';
const BRANCH_INPUT = 'Condição do ramo Alto';

interface Design {
  readonly condition?: string;
  /** Falso deixa o bloco e o campo comparados sem chave escrita. */
  readonly keyed?: boolean;
  /** Acrescenta outra regra de ramo e uma regra de exibição, que a proposta não toca. */
  readonly otherRules?: boolean;
}

const OTHER_BRANCH = {
  id: 'medio',
  label: 'Médio',
  condition: 'etapas.pedido.valor > 100',
};

function documentWith({
  condition = CONDITION,
  keyed = true,
  otherRules = false,
}: Design) {
  const visibility = otherRules
    ? { visibleWhen: 'formulario.valor > 500' }
    : {};
  const otherBranches = otherRules ? [OTHER_BRANCH] : [];
  const otherEdges = otherRules
    ? [link({ source: 'alcada', target: 'fim', sourceHandle: 'medio' })]
    : [];
  const key = (value: string) => (keyed ? { key: value } : {});
  const fields = [
    { id: 'f-valor', label: 'Valor', type: 'number', ...key('valor') },
    {
      id: 'f-obs',
      label: 'Observação',
      type: 'text',
      key: 'observacao',
      ...visibility,
    },
  ].map((field) => ({ ...field, required: false })) as BlockData['fields'];
  return documentOf({
    nodes: [
      block({ id: 'inicio', type: 'start', data: { label: 'Começo' } }),
      block({
        id: 'pedir',
        type: 'human-task',
        data: { label: 'Pedido', fields, ...key('pedido') },
      }),
      block({
        id: 'alcada',
        type: 'decision',
        data: {
          label: 'Alçada',
          automatic: true,
          defaultBranchId: 'normal',
          branches: [
            { id: 'alto', label: 'Alto', condition },
            ...otherBranches,
            { id: 'normal', label: 'Normal' },
          ],
        },
      }),
      block({ id: 'fim', type: 'end', data: { label: 'Encerrado' } }),
    ],
    edges: [
      link({ source: 'inicio', target: 'pedir' }),
      link({ source: 'pedir', target: 'alcada' }),
      link({ source: 'alcada', target: 'fim', sourceHandle: 'alto' }),
      link({ source: 'alcada', target: 'fim', sourceHandle: 'normal' }),
      ...otherEdges,
    ],
  });
}

interface Opening extends Design {
  readonly block?: string;
  readonly permissions?: readonly string[];
  readonly enabled?: boolean;
}

async function select(label: string) {
  const canvas = body().getByLabelText('Canvas do processo');
  const title = await within(canvas).findByText(label);
  const node = title.closest('.react-flow__node') as HTMLElement;
  fireEvent.keyDown(node, { key: 'Enter' });
}

async function open({
  block: label = 'Alçada',
  permissions,
  enabled,
  ...design
}: Opening = {}): Promise<Screen> {
  const processes = fakeProcessApi([
    { name: 'Compras', document: documentWith(design) },
  ]);
  const screen = await openWorkspace({ processes, permissions, enabled });
  await select(label);
  return screen;
}

interface Asking {
  readonly screen: Screen;
  readonly command: string;
  readonly proposed: SuggestionOperation;
}

async function ask({ screen, command, proposed }: Asking) {
  const describe = await body().findAllByRole('button', { name: command });
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  await act(() => Promise.resolve(fireEvent.click(describe[0] as HTMLElement)));
  fireEvent.change(body().getByRole('textbox', { name: /^descrev/i }), {
    target: { value: 'quero mudar a regra' },
  });
  await press('Pedir');
  screen.fake.addPart('s-1', {
    kind: 'operation',
    sourceExcerpt: 'mudar',
    content: { operations: [proposed], openQuestions: [] },
  });
  screen.fake.finish('s-1', { status: 'ready' });
  await reveal(1);
}

const AT_LEAST = operation({
  type: 'setBranchComparison',
  nodeId: 'alcada',
  branchId: 'alto',
  dataNodeId: 'pedir',
  dataKey: 'valor',
  operator: '>=',
  value: '1000',
});

const VISIBLE_ABOVE = operation({
  type: 'setFieldRule',
  nodeId: 'pedir',
  fieldId: 'f-obs',
  dataNodeId: 'pedir',
  dataKey: 'valor',
  operator: '>',
  value: '10',
});

const TWO_DAYS = operation({
  type: 'setDeadline',
  nodeId: 'pedir',
  value: '2 days',
});

function branchCondition() {
  return (body().getByLabelText(BRANCH_INPUT) as HTMLInputElement).value;
}

function requestOf(screen: Screen) {
  return screen.assistance.requestSuggestion.mock.calls[0]?.[0].request;
}

async function askOnBranch() {
  const screen = await open();
  await ask({ screen, command: DESCRIBE_RULE, proposed: AT_LEAST });
  return screen;
}

async function openFieldSettings() {
  const screen = await open({ block: 'Pedido' });
  await pressNow('Abrir o construtor');
  await pressNow('Selecionar o campo Observação');
  return screen;
}

mockReactFlow();

afterEach(() => {
  vi.useRealTimers();
});

function draftDocument({ processes }: Screen) {
  const id = processes.summaries()[0]?.id as string;
  const document = processes.draftOf(id)?.document ?? {};
  return structuredClone(document) as unknown as ProcessDocument;
}

async function savedDocument(screen: Screen) {
  const { processes } = screen;
  const saved = saves(processes).length;
  await press('Salvar rascunho');
  await until(() => expect(saves(processes).length).toBeGreaterThan(saved));
  return draftDocument(screen);
}

function withHighBranchCondition(
  document: ProcessDocument,
  condition: string,
): ProcessDocument {
  const changed = structuredClone(document);
  const decision = changed.graph.nodes.find((node) => node.id === 'alcada');
  const high = decision?.data.branches?.[0] as { condition?: string };
  high.condition = condition;
  return changed;
}

async function savedDesign(screen: Screen) {
  const { graph } = await savedDocument(screen);
  const [pedir, alcada] = ['pedir', 'alcada'].map(
    (nodeId) => graph.nodes.find((node) => node.id === nodeId)?.data,
  );
  return {
    condition: alcada?.branches?.[0]?.condition || undefined,
    blockKey: pedir?.key,
    fieldKey: pedir?.fields?.[0]?.key,
  };
}

describe('assisted adjustment of a branch', () => {
  it('asks for the selected branch', async () => {
    const screen = await askOnBranch();

    expect(requestOf(screen)).toMatchObject({
      intent: 'editBranch',
      selection: { nodeId: 'alcada', branchId: 'alto' },
    });
  });

  it('shows before and after without changing the draft', async () => {
    await askOnBranch();

    const expression = body().queryByText('Ver expressão');
    if (expression !== null) {
      fireEvent.click(expression);
    }

    expect(document.body.textContent).toContain(CONDITION);
    expect(document.body.textContent).toContain('etapas.pedido.valor >= 1000');
    expect(branchCondition()).toBe(CONDITION);
  });

  it('applies the rule to the draft', async () => {
    await askOnBranch();

    await press('Aplicar');

    expect(branchCondition()).toBe('etapas.pedido.valor >= 1000');
  });

  it('undoes the applied rule with a single Ctrl+Z', async () => {
    await askOnBranch();
    await press('Aplicar');

    fireEvent.keyDown(document.body, { key: 'z', ctrlKey: true });

    expect(branchCondition()).toBe(CONDITION);
  });

  it('undoes the new condition and the pinned keys with a single Ctrl+Z', async () => {
    const screen = await open({ condition: '', keyed: false });
    await ask({ screen, command: DESCRIBE_RULE, proposed: AT_LEAST });
    await press('Aplicar');
    const applied = await savedDesign(screen);

    fireEvent.keyDown(document.body, { key: 'z', ctrlKey: true });

    expect(applied).toEqual({
      condition: 'etapas.pedido.valor >= 1000',
      blockKey: 'pedido',
      fieldKey: 'valor',
    });
    expect(await savedDesign(screen)).toEqual({
      condition: undefined,
      blockKey: undefined,
      fieldKey: undefined,
    });
  });

  it('undoes and redoes the change without touching anything else in the document', async () => {
    const screen = await open({ otherRules: true });
    const before = draftDocument(screen);
    await ask({ screen, command: DESCRIBE_RULE, proposed: AT_LEAST });
    await press('Aplicar');
    const applied = await savedDocument(screen);

    fireEvent.keyDown(document.body, { key: 'z', ctrlKey: true });
    const undone = await savedDocument(screen);
    await press('Refazer');
    const redone = await savedDocument(screen);

    const expected = withHighBranchCondition(
      before,
      'etapas.pedido.valor >= 1000',
    );
    expect(applied).toEqual(expected);
    expect(undone).toEqual(before);
    expect(redone).toEqual(expected);
  });

  it('discards the proposal without changing the draft', async () => {
    await askOnBranch();

    await press('Descartar');

    expect(body().queryByRole('button', { name: 'Aplicar' })).toBeNull();
    expect(branchCondition()).toBe(CONDITION);
  });

  it('keeps the block when Delete is typed in the request box', async () => {
    await open();
    const describe = await body().findAllByRole('button', {
      name: DESCRIBE_RULE,
    });
    fireEvent.click(describe[0] as HTMLElement);
    const box = body().getByRole('textbox', { name: /^descrev/i });

    fireEvent.keyDown(box, { key: 'Delete' });

    const canvas = body().getByLabelText('Canvas do processo');
    expect(within(canvas).getByText('Alçada')).toBeTruthy();
  });

  it('shows the limitation instead of the command for a hand written rule', async () => {
    await open({ condition: ADVANCED });

    expect(
      await body().findByText(
        'Esta regra foi escrita à mão e a assistência não a altera.',
      ),
    ).toBeTruthy();
    expect(body().queryByRole('button', { name: DESCRIBE_RULE })).toBeNull();
  });
});

describe('assisted adjustment of a field', () => {
  async function askOnField() {
    const screen = await openFieldSettings();
    await ask({ screen, command: DESCRIBE_RULE, proposed: VISIBLE_ABOVE });
    return screen;
  }

  const rule = () =>
    (
      body().getByLabelText(
        'Expressão que mostra o campo Observação',
      ) as HTMLInputElement
    ).value;

  it('asks for the selected field', async () => {
    const screen = await askOnField();

    expect(requestOf(screen)).toMatchObject({
      intent: 'editField',
      selection: { nodeId: 'pedir', fieldId: 'f-obs' },
    });
  });

  it('applies the visibility rule', async () => {
    await askOnField();

    await press('Aplicar');
    fireEvent.click(body().getByLabelText('Só quando...'));

    expect(rule()).toBe('formulario.valor > 10');
  });
});

describe('assisted adjustment of a deadline', () => {
  async function askOnDeadline() {
    const screen = await open({ block: 'Pedido' });
    await ask({ screen, command: DESCRIBE_DEADLINE, proposed: TWO_DAYS });
    return screen;
  }

  const hasDeadline = () =>
    (body().getByLabelText(/Tem prazo de atendimento/) as HTMLInputElement)
      .checked;

  it('asks for the selected block', async () => {
    const screen = await askOnDeadline();

    expect(requestOf(screen)).toMatchObject({
      intent: 'editDeadline',
      selection: { nodeId: 'pedir' },
    });
  });

  it('shows the new deadline before applying', async () => {
    await askOnDeadline();

    expect(document.body.textContent).toContain('2 dias');
    expect(hasDeadline()).toBe(false);
  });

  it('applies the deadline', async () => {
    await askOnDeadline();

    await press('Aplicar');

    expect(hasDeadline()).toBe(true);
  });
});

describe('assisted adjustment without access', () => {
  const readOnly = PROCESS_PERMISSION_NAMES.filter(
    (permission) => permission !== 'processes:update',
  );

  it.each<[string, Opening]>([
    ['without processes:update', { permissions: readOnly }],
    ['with the assistance switched off', { enabled: false }],
  ])('hides the command %s', async (_, opening) => {
    await open(opening);

    expect(body().queryByRole('button', { name: DESCRIBE_RULE })).toBeNull();
  });
});
