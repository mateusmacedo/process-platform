import {
  body,
  press,
  pressNow,
  until,
} from '../description/description-test-kit';
import type { InnerProcess } from '../model/blocks';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { documentOf } from '../workspace-test-kit';
import {
  APPLIED_CONDITION,
  AT_LEAST,
  answer,
  branchCondition,
  CONDITION,
  DESCRIBE_RULE,
  draftGraph,
  openDocument,
  openOn,
  ruleDocument,
  ruleEdges,
  ruleNodes,
  select,
  sendRequest,
} from './assisted-rule-test-kit';

const HAND_WRITTEN = 'etapas.pedido.valor > 1000 && etapas.pedido.valor < 5000';
const HAND_WRITTEN_FIELD = 'formulario.valor > 1 && formulario.valor < 9';
const LIMITATION = 'Esta regra foi escrita à mão e a assistência não a altera.';

function commands() {
  return body().queryAllByRole('button', { name: DESCRIBE_RULE });
}

async function openBuilder(label: string, options = {}) {
  await openOn('Pedido', options);
  await pressNow('Abrir o construtor');
  await pressNow(`Selecionar o campo ${label}`);
}

function withInclusiveSplit() {
  const split = block({
    id: 'dividir',
    type: 'inclusive-split',
    data: {
      label: 'Divisão',
      branches: [{ id: 'urgente', label: 'Urgente', condition: CONDITION }],
    },
  });
  return documentOf({
    nodes: [...ruleNodes(), split],
    edges: [
      ...ruleEdges(),
      link({ source: 'dividir', target: 'fim', sourceHandle: 'urgente' }),
    ],
  });
}

function withSubprocess() {
  const { graph } = ruleDocument();
  const sub = block({
    id: 'sub',
    type: 'subprocess',
    data: { label: 'Compra interna', process: graph as InnerProcess },
  });
  return documentOf({
    nodes: [...ruleNodes(), sub],
    edges: ruleEdges(),
  });
}

mockReactFlow();

afterEach(() => {
  vi.useRealTimers();
});

describe('assisted rule targets', () => {
  it('offers one command for the two branches, none for the default one', async () => {
    await openOn('Alçada');

    await body().findByRole('button', { name: DESCRIBE_RULE });

    expect(body().getByDisplayValue(CONDITION)).toBeTruthy();
    expect(commands()).toHaveLength(1);
  });

  it('offers nothing on a branch outside a decision', async () => {
    await openDocument(withInclusiveSplit());
    await select('Alçada');
    await body().findByRole('button', { name: DESCRIBE_RULE });

    await select('Divisão');

    await body().findByLabelText('Condição do ramo Urgente');
    expect(commands()).toHaveLength(0);
  });

  it('offers the command on the group field but not on its subfields', async () => {
    await openBuilder('Itens', { grouped: true });

    await body().findByLabelText(/^Nome do subcampo/);

    expect(commands()).toHaveLength(1);
  });
});

describe('assisted rule written by hand', () => {
  it('shows the original condition of a branch', async () => {
    await openOn('Alçada', { condition: HAND_WRITTEN });

    const limitation = await body().findByText(LIMITATION);

    expect(limitation.querySelector('code')?.textContent).toBe(HAND_WRITTEN);
    expect(commands()).toHaveLength(0);
  });

  it('shows the original rule of a field', async () => {
    await openBuilder('Observação', { visibleWhen: HAND_WRITTEN_FIELD });

    const limitation = await body().findByText(LIMITATION);

    expect(limitation.querySelector('code')?.textContent).toBe(
      HAND_WRITTEN_FIELD,
    );
    expect(commands()).toHaveLength(0);
  });
});

describe('assisted rule inside a subprocess', () => {
  it('changes the open level and only it', async () => {
    const screen = await openDocument(withSubprocess());
    await select('Compra interna');
    await pressNow('Abrir subprocesso');
    await select('Alçada');
    await sendRequest();
    await answer({ screen, proposed: AT_LEAST });
    await press('Aplicar');
    expect(branchCondition()).toBe(APPLIED_CONDITION);

    await press('Salvar rascunho');

    const conditionOf = (nodes: ReturnType<typeof ruleNodes>) =>
      nodes.find((node) => node.id === 'alcada')?.data.branches?.[0]?.condition;
    const inner = () =>
      draftGraph(screen).nodes.find((node) => node.id === 'sub')?.data.process;
    await until(() =>
      expect(conditionOf([...(inner()?.nodes ?? [])])).toBe(APPLIED_CONDITION),
    );
    expect(conditionOf([...draftGraph(screen).nodes])).toBe(CONDITION);
    const [sent] = screen.assistance.requestSuggestion.mock.calls[0] ?? [];
    expect(sent?.request.base.levelPath).toEqual(['sub']);
  });
});
