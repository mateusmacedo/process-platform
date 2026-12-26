import {
  createEvent,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { Position, ReactFlowProvider } from '@xyflow/react';

import type { ValidationIssue } from '@/shared/api/process-contract';
import { isRecord } from '@/shared/process/stored-values';

import { BLOCK_DRAG_TYPE } from './block-palette';
import { CanvasActionsProvider } from './canvas-actions';
import { ProcessConnectionLine } from './connection-line';
import { drawnBlock } from './edges/drawn-block-test-kit';
import { memoryDraftStore } from './memory-draft-store-test-kit';
import { sampleProcess } from './model/sample-process';
import { ProcessEditor } from './process-editor';
import { mockReactFlow } from './react-flow-test-setup';
import type { DocumentValidator } from './use-document-validation';

mockReactFlow();

/** A validação espera a edição acalmar antes de pedir ao serviço; o teste dá folga a essa espera. */
const SETTLE_MS = 3000;

function canvas() {
  return screen.getByLabelText('Canvas do processo');
}

function issueStatus() {
  return within(
    screen.getByRole('toolbar', { name: 'Ações do editor' }),
  ).getByRole('status').textContent;
}

interface KeyParams {
  readonly target: Element;
  readonly init: KeyboardEventInit;
}

function key({ target, init }: Readonly<KeyParams>) {
  fireEvent.keyDown(target, init);
}

async function renderEditor(validator?: DocumentValidator) {
  render(
    <ProcessEditor
      initial={sampleProcess}
      store={memoryDraftStore()}
      validator={validator}
    />,
  );
  await within(canvas()).findByText('Primeira etapa');
}

function nodesOf(document: Record<string, unknown>): readonly unknown[] {
  const { graph } = document;
  if (!isRecord(graph) || !Array.isArray(graph.nodes)) {
    return [];
  }
  return graph.nodes;
}

function errorOf(
  code: string,
  nodeId: string | undefined,
  message: string,
): ValidationIssue {
  return {
    key: nodeId === undefined ? code : `${code}:${nodeId}`,
    code,
    severity: 'error',
    nodeId,
    message,
  };
}

/** O serviço simulado: acusa o que o teste combinou a respeito do desenho que recebe. */
function validatorOf(
  issuesOf: (nodes: readonly unknown[]) => ValidationIssue[],
): DocumentValidator {
  return async (document) => ({
    ok: true,
    value: { issues: issuesOf(nodesOf(document)), levels: [] },
  });
}

function nodeIdOfType(nodes: readonly unknown[], type: string) {
  const found = nodes.find((node) => isRecord(node) && node.type === type);
  return isRecord(found) && typeof found.id === 'string' ? found.id : undefined;
}

describe('ProcessEditor', () => {
  it('mostra biblioteca, canvas com o processo inicial e propriedades', async () => {
    await renderEditor();

    expect(
      screen.getByRole('toolbar', { name: 'Ações do editor' }),
    ).toBeTruthy();
    expect(screen.getByRole('region', { name: 'Blocos' })).toBeTruthy();
    expect(screen.getByRole('region', { name: 'Propriedades' })).toBeTruthy();
    expect(within(canvas()).getByText('Início')).toBeTruthy();
    expect(within(canvas()).getByText('Descreva a atividade.')).toBeTruthy();
    expect(issueStatus()).toBe('Sem problemas');
  });

  it('insere a Decisão pela biblioteca e mostra no bloco os problemas que o serviço aponta', async () => {
    await renderEditor(
      validatorOf((nodes) => {
        const id = nodeIdOfType(nodes, 'decision');
        return id === undefined
          ? []
          : [
              errorOf(
                'no-input',
                id,
                'Decisão exclusiva não tem conexão de entrada.',
              ),
              errorOf('no-output-yes', id, 'O ramo Sim não tem conexão.'),
              errorOf('no-output-no', id, 'O ramo Não não tem conexão.'),
            ];
      }),
    );

    fireEvent.click(
      screen.getByRole('button', { name: 'Inserir Decisão exclusiva' }),
    );

    expect(within(canvas()).getByText('Sim')).toBeTruthy();
    expect(within(canvas()).getByText('Não')).toBeTruthy();
    expect(screen.getByRole('group', { name: 'Ramos' })).toBeTruthy();
    await waitFor(() => expect(issueStatus()).toBe('3 problemas: 3 erros'), {
      timeout: SETTLE_MS,
    });
    expect(
      within(canvas()).getAllByText(
        /Problemas: Decisão exclusiva não tem conexão/,
      ),
    ).toHaveLength(1);
  });

  it('avisa que não conseguiu validar e valida de novo a pedido', async () => {
    const validator = vi
      .fn<DocumentValidator>()
      .mockResolvedValueOnce({
        ok: false,
        error: { kind: 'network', message: 'Sem conexão com o servidor.' },
      })
      .mockResolvedValue({ ok: true, value: { issues: [], levels: [] } });
    await renderEditor(validator);

    const notice = await screen.findByRole('alert');
    expect(notice.textContent).toContain(
      'Não foi possível validar o processo agora. Sem conexão com o servidor.',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    await waitFor(() => expect(screen.queryByRole('alert')).toBeNull(), {
      timeout: SETTLE_MS,
    });
    expect(validator).toHaveBeenCalledTimes(2);
  });

  it('segue editando depois de a validação falhar', async () => {
    const validator = vi.fn<DocumentValidator>().mockResolvedValue({
      ok: false,
      error: { kind: 'network', message: 'Sem conexão com o servidor.' },
    });
    await renderEditor(validator);
    await screen.findByRole('alert');

    fireEvent.click(
      screen.getByRole('button', { name: 'Inserir Temporizador' }),
    );

    expect(within(canvas()).getByText('Temporizador')).toBeTruthy();
  });

  it('desfaz, refaz, duplica e exclui pelos atalhos de teclado', async () => {
    await renderEditor();
    fireEvent.click(
      screen.getByRole('button', {
        name: 'Inserir Convergência de alternativas',
      }),
    );
    expect(
      within(canvas()).getAllByText('Convergência de alternativas'),
    ).toHaveLength(1);

    key({ target: document.body, init: { key: 'd', ctrlKey: true } });
    expect(
      within(canvas()).getAllByText('Convergência de alternativas'),
    ).toHaveLength(2);

    key({ target: document.body, init: { key: 'Delete' } });
    expect(
      within(canvas()).getAllByText('Convergência de alternativas'),
    ).toHaveLength(1);

    key({ target: document.body, init: { key: 'z', ctrlKey: true } });
    expect(
      within(canvas()).getAllByText('Convergência de alternativas'),
    ).toHaveLength(2);

    key({ target: document.body, init: { key: 'y', metaKey: true } });
    expect(
      within(canvas()).getAllByText('Convergência de alternativas'),
    ).toHaveLength(1);
  });

  it('deixa as teclas para o campo de texto e para os botões', async () => {
    await renderEditor();
    fireEvent.click(
      screen.getByRole('button', {
        name: 'Inserir Convergência de alternativas',
      }),
    );

    key({
      target: screen.getByLabelText('Título'),
      init: { key: 'z', ctrlKey: true },
    });
    key({
      target: screen.getByRole('button', { name: 'Desfazer' }),
      init: { key: 'Delete' },
    });
    key({ target: document.body, init: { key: 'k', ctrlKey: true } });

    expect(
      within(canvas()).getAllByText('Convergência de alternativas'),
    ).toHaveLength(1);
  });

  it('edita a anotação pelo painel e desfaz pela barra', async () => {
    await renderEditor();
    fireEvent.click(screen.getByRole('button', { name: 'Inserir Anotação' }));
    expect(within(canvas()).getByText('Anotação')).toBeTruthy();

    fireEvent.change(screen.getByLabelText('Texto'), {
      target: { value: ' ' },
    });
    expect(within(canvas()).getByText('Anotação vazia')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Desfazer' }));
    expect(within(canvas()).getByText('Anotação')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Refazer' }));
    expect(within(canvas()).getByText('Anotação vazia')).toBeTruthy();
  });

  it('insere o bloco solto vindo da biblioteca e ignora outros arrastes', async () => {
    await renderEditor();
    const blockDrag = {
      types: [BLOCK_DRAG_TYPE],
      dropEffect: 'none',
      getData: () => 'merge',
    };

    expect(fireEvent.dragOver(canvas(), { dataTransfer: blockDrag })).toBe(
      false,
    );
    expect(blockDrag.dropEffect).toBe('copy');
    const drop = createEvent.drop(canvas(), { dataTransfer: blockDrag });
    Object.defineProperties(drop, {
      clientX: { value: 120 },
      clientY: { value: 80 },
    });
    fireEvent(canvas(), drop);
    expect(
      within(canvas()).getByText('Convergência de alternativas'),
    ).toBeTruthy();

    const fileDrag = { types: ['Files'], getData: () => '' };
    expect(fireEvent.dragOver(canvas(), { dataTransfer: fileDrag })).toBe(true);
    expect(fireEvent.drop(canvas(), { dataTransfer: fileDrag })).toBe(true);
  });

  it('insere o Fim com término solto no canvas, já encerrando tudo', async () => {
    await renderEditor();
    const drop = createEvent.drop(canvas(), {
      dataTransfer: {
        types: [BLOCK_DRAG_TYPE],
        getData: () => 'terminate-end',
      },
    });
    Object.defineProperties(drop, {
      clientX: { value: 120 },
      clientY: { value: 80 },
    });

    fireEvent(canvas(), drop);

    expect(within(canvas()).getByText('Fim com término')).toBeTruthy();
    expect(within(canvas()).getByText(/Encerra tudo$/)).toBeTruthy();
  });

  it('limpa o canvas, ajusta a tela e mostra a falta do Início que o serviço aponta', async () => {
    await renderEditor(
      validatorOf((nodes) =>
        nodes.length === 0
          ? [
              errorOf(
                'missing-start',
                undefined,
                'O processo não tem um bloco Início.',
              ),
            ]
          : [],
      ),
    );

    fireEvent.click(screen.getByRole('button', { name: 'Ajustar à tela' }));
    fireEvent.click(screen.getByRole('button', { name: 'Limpar' }));
    const confirm = await screen.findByRole('dialog', {
      name: 'Limpar o canvas',
    });
    fireEvent.click(within(confirm).getByRole('button', { name: 'Limpar' }));

    expect(within(canvas()).queryByText('Primeira etapa')).toBeNull();
    await waitFor(() => expect(issueStatus()).toBe('1 problema: 1 erro'), {
      timeout: SETTLE_MS,
    });
    expect(
      screen.getByText('O processo não tem um bloco Início.'),
    ).toBeTruthy();
    expect(
      (screen.getByRole('button', { name: 'Limpar' }) as HTMLButtonElement)
        .disabled,
    ).toBe(true);
  });

  it('seleciona o bloco pelo teclado e mostra as propriedades dele', async () => {
    await renderEditor();
    const node = within(canvas())
      .getByText('Primeira etapa')
      .closest('.react-flow__node') as HTMLElement;

    fireEvent.keyDown(node, { key: 'Enter' });

    expect(
      (screen.getByLabelText('Descrição') as HTMLTextAreaElement).value,
    ).toBe('Descreva a atividade.');
  });
});

describe('ProcessConnectionLine', () => {
  const explainConnection = vi.fn(
    () => 'Conexão recusada: já existe a mesma conexão.',
  );

  function renderLine(status: 'valid' | 'invalid' | null) {
    const { container } = render(
      <ReactFlowProvider>
        <CanvasActionsProvider
          value={{
            openSubprocess: vi.fn(),
            requestInsertOnEdge: vi.fn(),
            explainConnection,
          }}
        >
          <svg>
            <title>linha</title>
            <ProcessConnectionLine
              {...({
                fromX: 0,
                fromY: 0,
                fromPosition: Position.Bottom,
                toX: 50,
                toY: 80,
                toPosition: Position.Top,
                connectionStatus: status,
                pointer: { x: 50, y: 80 },
                fromNode: drawnBlock({ id: 'a', x: 0, y: 0 }),
                fromHandle: { id: 'out', type: 'source' },
                toNode: drawnBlock({ id: 'b', x: 0, y: 80 }),
                toHandle: { id: 'in', type: 'target' },
              } as unknown as Parameters<typeof ProcessConnectionLine>[0])}
            />
          </svg>
        </CanvasActionsProvider>
      </ReactFlowProvider>,
    );
    return container;
  }

  it('pinta a linha conforme a conexão é aceita ou recusada', () => {
    expect(
      renderLine('valid').querySelector('path')?.getAttribute('class'),
    ).toContain('process-connection-line--valid');
    expect(
      renderLine('invalid').querySelector('path')?.getAttribute('class'),
    ).toContain('--invalid');
    expect(
      renderLine(null).querySelector('path')?.getAttribute('class'),
    ).toContain('--idle');
  });

  it('escreve o motivo da recusa junto da ponta, só quando recusa', () => {
    expect(renderLine('invalid').querySelector('text')?.textContent).toBe(
      'Conexão recusada: já existe a mesma conexão.',
    );
    expect(explainConnection).toHaveBeenCalledWith({
      fromNodeId: 'a',
      fromHandleId: 'out',
      fromHandleRole: 'source',
      toNodeId: 'b',
      toHandleId: 'in',
    });
    expect(renderLine('valid').querySelector('text')).toBeNull();
  });
});
