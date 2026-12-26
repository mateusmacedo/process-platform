import {
  act,
  fireEvent,
  render,
  renderHook,
  screen,
  within,
} from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import { EditorDialogs, useEditorDialogs } from './editor-dialogs';
import { SHOP_COLLABORATION } from './model/collaboration-test-kit';
import { EMPTY_DECLARATIONS } from './model/declarations';
import type { ProcessIssue } from './model/issues';
import { block } from './model/test-graph';
import { type ProcessGraph, toProcessGraph } from './process-graph';
import type { ProcessEditorState } from './use-process-editor';

const BUILDER = 'Formulário de "Conferir pedido"';
const READ_ONLY_NOTICE =
  'Você só pode ler este processo: o formulário aparece sem edição.';

const amount: StepField = {
  id: 'f-valor',
  label: 'Valor',
  type: 'number',
  required: true,
};

interface FormGraphParams {
  /** Tipo do bloco com formulário; sem ele, o bloco não está no canvas. */
  readonly type?: string;
  readonly otherSelected?: boolean;
}

/** O bloco do formulário e um vizinho, como o editor os entrega aos diálogos. */
function formGraph({ type, otherSelected = false }: FormGraphParams) {
  const step = block({
    id: 'step',
    type: type ?? 'human-task',
    data: { label: 'Conferir pedido', fields: [amount] },
  });
  const other = block({ id: 'other', type: 'task' });
  const nodes = type === undefined ? [other] : [step, other];
  const graph = toProcessGraph({ nodes, edges: [] });
  return {
    ...graph,
    nodes: graph.nodes.map((node) =>
      node.id === 'other' ? { ...node, selected: otherSelected } : node,
    ),
  };
}

const withForm = (): ProcessGraph => formGraph({ type: 'human-task' });

function editorMock(issues: readonly ProcessIssue[]) {
  return {
    insertOnEdge: vi.fn(),
    addConnectedBlock: vi.fn(),
    clear: vi.fn(),
    issues,
    canUndo: false,
    canRedo: false,
    undo: vi.fn(),
    redo: vi.fn(),
    declarations: EMPTY_DECLARATIONS,
    document: { graph: { nodes: [], edges: [] } },
    graph: { nodes: [], edges: [] },
    changeDeclarations: vi.fn(),
    pinDataKeys: vi.fn(),
    createId: vi.fn(),
    insertStepField: vi.fn(),
    moveStepField: vi.fn(),
    createFieldId: vi.fn(),
    updateStepField: vi.fn(),
    removeStepField: vi.fn(),
  };
}

interface RenderDialogsParams {
  readonly canSave?: boolean;
  readonly issues?: readonly ProcessIssue[];
}

function renderDialogs({
  canSave = true,
  issues = [],
}: Readonly<RenderDialogsParams> = {}) {
  const editor = editorMock(issues);
  const hook = renderHook((graph: ProcessGraph) => useEditorDialogs(graph), {
    initialProps: withForm(),
  });
  const dialogs = () => (
    <EditorDialogs
      editor={editor as unknown as ProcessEditorState}
      dialogs={hook.result.current}
      canSave={canSave}
    />
  );
  const view = render(dialogs());
  const refresh = () => view.rerender(dialogs());
  function changeGraph(graph: ProcessGraph) {
    hook.rerender(graph);
    refresh();
  }
  return { editor, result: hook.result, refresh, changeGraph };
}

async function openBuilder(params: Readonly<RenderDialogsParams> = {}) {
  const rendered = renderDialogs(params);
  act(() => rendered.result.current.openForm('step'));
  rendered.refresh();
  const dialog = await screen.findByRole('dialog', { name: BUILDER });
  return { ...rendered, dialog };
}

function builder() {
  return screen.queryByRole('dialog', { name: BUILDER });
}

describe('EditorDialogs', () => {
  it('insere o tipo escolhido na conexão pedida', async () => {
    const { editor, result, refresh } = renderDialogs();

    act(() => result.current.requestPick({ purpose: 'edge', edgeId: 'e1' }));
    refresh();
    const picker = await screen.findByRole('dialog', {
      name: 'Inserir bloco na conexão',
    });
    fireEvent.click(
      within(picker).getByRole('button', { name: /^Temporizador/ }),
    );

    expect(editor.insertOnEdge).toHaveBeenCalledWith({
      edgeId: 'e1',
      kind: 'timer',
    });
  });

  it('cria o bloco ligado à saída no ponto pedido', async () => {
    const { editor, result, refresh } = renderDialogs();

    act(() =>
      result.current.requestPick({
        purpose: 'output',
        source: 'a',
        sourceHandle: 'out',
        position: { x: 10, y: 20 },
      }),
    );
    refresh();
    const picker = await screen.findByRole('dialog', {
      name: 'Criar bloco ligado à saída',
    });
    fireEvent.click(within(picker).getByRole('button', { name: /^Fim/ }));

    expect(editor.addConnectedBlock).toHaveBeenCalledWith({
      source: 'a',
      sourceHandle: 'out',
      kind: 'end',
      position: { x: 10, y: 20 },
    });
  });

  it('limpa só depois da confirmação', async () => {
    const { editor, result, refresh } = renderDialogs();

    act(() => result.current.askClear());
    refresh();
    const confirm = await screen.findByRole('dialog', {
      name: 'Limpar o canvas',
    });
    fireEvent.click(within(confirm).getByRole('button', { name: 'Limpar' }));

    expect(editor.clear).toHaveBeenCalledTimes(1);
  });
});

describe('EditorDialogs nas definições do processo', () => {
  it('abre e fecha as definições', async () => {
    const { result, refresh } = renderDialogs();

    act(() => result.current.openDefinitions());
    refresh();
    const window = await screen.findByRole('dialog', {
      name: 'Definições do processo',
    });
    fireEvent.click(within(window).getByRole('button', { name: 'Fechar' }));

    expect(result.current.definitionsOpen).toBe(false);
  });

  it('abre as definições na aba do problema escolhido', async () => {
    const { editor, result, refresh } = renderDialogs();
    editor.declarations = {
      ...EMPTY_DECLARATIONS,
      collaboration: SHOP_COLLABORATION,
    };

    act(() =>
      result.current.openDefinitions({
        key: 'participant-self-repeated:p-fornecedor',
        message: 'O participante "Fornecedor" repete o próprio processo.',
        severity: 'error',
        itemId: 'p-fornecedor',
      }),
    );
    refresh();
    const window = await screen.findByRole('dialog', {
      name: 'Definições do processo',
    });

    expect(
      within(window).getByRole('tab', { selected: true }).textContent,
    ).toBe('Colaboração');
    expect(
      within(window).getByRole('region', { name: 'Participante: Fornecedor' }),
    ).toBeTruthy();
    expect(
      await within(window).findByText(/Não foi possível ler os parceiros/),
    ).toBeTruthy();
  });
});

describe('EditorDialogs no construtor do formulário', () => {
  it('abre o construtor do bloco pedido, com os controles de edição', async () => {
    const { dialog } = await openBuilder();

    expect(
      within(dialog).getByRole('button', {
        name: 'Selecionar o campo Valor',
      }),
    ).toBeTruthy();
    expect(
      within(dialog).getByRole('button', { name: 'Incluir Texto curto' }),
    ).toBeTruthy();
    expect(within(dialog).queryByText(READ_ONLY_NOTICE)).toBeNull();
  });

  it('abre o construtor só para leitura para quem não pode gravar', async () => {
    const { dialog } = await openBuilder({ canSave: false });

    expect(within(dialog).getByText(READ_ONLY_NOTICE)).toBeTruthy();
    expect(
      within(dialog).queryByRole('button', { name: 'Incluir Texto curto' }),
    ).toBeNull();
  });

  it('mostra no construtor o campo que a validação aponta no bloco', async () => {
    const issue: ProcessIssue = {
      key: 'field-initial:step:f-valor',
      nodeId: 'step',
      severity: 'error',
      message: 'Valor inicial inválido.',
    };

    const { dialog } = await openBuilder({ issues: [issue] });

    expect(within(dialog).getByText('Confira este campo')).toBeTruthy();
  });

  it('fecha pelo botão Fechar', async () => {
    const { dialog, result, refresh } = await openBuilder();

    fireEvent.click(within(dialog).getByRole('button', { name: 'Fechar' }));
    refresh();

    expect(builder()).toBeNull();
    expect(result.current.formNode).toBeUndefined();
  });

  it.each([
    ['o bloco sai do canvas', formGraph({})],
    ['o bloco deixa de ter campos', formGraph({ type: 'timer' })],
  ])('fecha quando %s', async (_, graph) => {
    const { result, changeGraph } = await openBuilder();

    changeGraph(graph);

    expect(builder()).toBeNull();
    expect(result.current.formNode).toBeUndefined();
  });

  it('continua fechado quando o bloco volta ao canvas', async () => {
    const { changeGraph } = await openBuilder();

    changeGraph(formGraph({}));
    changeGraph(withForm());

    expect(builder()).toBeNull();
  });

  it('fica aberto quando só a seleção muda', async () => {
    const { changeGraph } = await openBuilder();

    changeGraph(formGraph({ type: 'human-task', otherSelected: true }));

    expect(builder()).toBeTruthy();
  });
});
