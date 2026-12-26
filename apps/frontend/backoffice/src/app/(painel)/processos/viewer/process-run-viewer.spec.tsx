import { fireEvent, render, screen, within } from '@testing-library/react';

import {
  exitKey,
  type StepProgress,
  type StepState,
} from '@/shared/process/step-marks';

import type { GraphNode } from '../model/blocks';
import {
  DOCUMENT_VERSION,
  type Lane,
  type ProcessDocument,
} from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { ProcessRunViewer } from './process-run-viewer';

mockReactFlow();

const billing = block({
  id: 'billing',
  type: 'subprocess',
  data: {
    label: 'Cobrança',
    process: {
      nodes: [
        block({ id: 'charge', type: 'task', data: { label: 'Cobrar' } }),
        block({ id: 'paid', type: 'end', data: { label: 'Pago' } }),
      ],
      edges: [link({ source: 'charge', target: 'paid' })],
    },
  },
});

const late: GraphNode = {
  ...block({ id: 'late', type: 'exception', data: { label: 'Atrasou' } }),
  parentId: 'review',
};

const lanes: Lane[] = [{ id: 'lane-1', name: 'Financeiro', width: 256 }];

interface DrawingParams {
  readonly nodes?: readonly GraphNode[];
  readonly lanes?: Lane[];
}

/** Texto publicado de um desenho: início, análise (com exceção), o subprocesso de cobrança e o fim. */
function drawingText(params: DrawingParams = {}): string {
  const document: ProcessDocument = {
    version: DOCUMENT_VERSION,
    lanes: params.lanes ?? [],
    graph: {
      nodes: params.nodes ?? [
        block({ id: 'start', type: 'start', data: { label: 'Início' } }),
        block({ id: 'review', type: 'task', data: { label: 'Analisar' } }),
        late,
        billing,
        block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
      ],
      edges: [
        link({ source: 'start', target: 'review' }),
        link({ source: 'review', target: 'billing' }),
        link({ source: 'billing', target: 'end' }),
        link({ source: 'late', target: 'end' }),
      ],
    },
  };
  return serializeDocument(document);
}

interface ViewerParams {
  readonly documentText?: string;
  readonly states?: Readonly<Record<string, StepState>>;
  readonly taken?: readonly string[];
  readonly progress?: Readonly<Record<string, StepProgress>>;
  readonly printable?: boolean;
}

function viewer(params: ViewerParams = {}) {
  const { documentText = drawingText(), states = {}, taken = [] } = params;
  return (
    <ProcessRunViewer
      documentText={documentText}
      states={new Map(Object.entries(states))}
      takenExits={new Set(taken)}
      progress={
        params.progress === undefined
          ? undefined
          : new Map(Object.entries(params.progress))
      }
      printable={params.printable}
    />
  );
}

function diagram() {
  return screen.getByLabelText('Diagrama da execução');
}

/** O bloco pelo nome que o leitor de tela anuncia, já desenhado. */
function findBlock(name: string) {
  return screen.findByRole('group', { name });
}

describe('ProcessRunViewer', () => {
  it('nomeia cada bloco com o estado da etapa na execução', async () => {
    render(
      viewer({
        states: { start: 'done', review: 'active', billing: 'waiting' },
      }),
    );

    expect(await findBlock('Início, concluída')).toBeTruthy();
    expect(await findBlock('Etapa: Analisar, etapa atual')).toBeTruthy();
    expect(await findBlock('Subprocesso: Cobrança, em espera')).toBeTruthy();
  });

  it('deixa sem estado o bloco que a execução ainda não alcançou', async () => {
    render(viewer({ states: { start: 'done' } }));

    expect(await findBlock('Fim')).toBeTruthy();
  });

  it('mostra no bloco o selo com o nome do estado, além da cor', async () => {
    render(viewer({ states: { review: 'active' } }));

    const review = await findBlock('Etapa: Analisar, etapa atual');
    expect(within(review).getByText('Etapa atual')).toBeTruthy();
  });

  it('mostra no Laço o andamento da contagem, e nada sem o andamento', async () => {
    const looped = drawingText({
      nodes: [
        block({ id: 'fix', type: 'task', data: { label: 'Corrigir' } }),
        block({ id: 'again', type: 'loop', data: { label: 'De novo?' } }),
      ],
    });
    const { unmount } = render(
      viewer({
        documentText: looped,
        states: { fix: 'active', again: 'done' },
        progress: { again: { done: 2, total: 3 } },
      }),
    );

    expect(await screen.findByText('2 de 3 passagens')).toBeTruthy();
    expect(
      screen.getByText('Andamento do laço:', { exact: false }),
    ).toBeTruthy();
    unmount();

    render(
      viewer({
        documentText: looped,
        states: { fix: 'active', again: 'done' },
      }),
    );
    expect(await findBlock('Etapa: Corrigir, etapa atual')).toBeTruthy();
    expect(screen.queryByText('2 de 3 passagens')).toBeNull();
  });

  it('mostra no "para cada" o andamento em itens', async () => {
    render(
      viewer({
        documentText: drawingText({
          nodes: [
            block({
              id: 'check',
              type: 'for-each',
              data: { label: 'Conferir' },
            }),
          ],
        }),
        states: { check: 'active' },
        progress: { check: { done: 2, total: 5 } },
      }),
    );

    expect(await screen.findByText('2 de 5 itens')).toBeTruthy();
    expect(
      screen.getByText('Andamento dos itens:', { exact: false }),
    ).toBeTruthy();
  });

  it('marca o Evento de borda por onde a execução desviou', async () => {
    render(viewer({ taken: [exitKey({ stepRef: 'review', exitId: 'late' })] }));

    const raised = await findBlock(
      'Evento de borda: Atrasou, preso a Analisar, borda acionada',
    );
    expect(within(raised).getByText('Borda acionada')).toBeTruthy();
  });

  it('liga a etapa aos eventos de borda dela pelo painel, nos dois sentidos', async () => {
    render(viewer({ taken: [exitKey({ stepRef: 'review', exitId: 'late' })] }));

    fireEvent.click(await findBlock('Etapa: Analisar'));
    const step = await screen.findByRole('complementary', { name: 'Analisar' });
    const exceptions = within(step).getByRole('region', {
      name: 'Eventos de borda desta etapa',
    });
    expect(exceptions.textContent).toContain('acionado');
    expect(exceptions.textContent).toContain('Leva a Fim');

    fireEvent.click(
      within(exceptions).getByRole('button', { name: 'Atrasou' }),
    );

    const exception = await screen.findByRole('complementary', {
      name: 'Atrasou',
    });
    expect(within(exception).getByText('Preso à etapa:')).toBeTruthy();
    expect(
      within(exception).getByRole('button', { name: 'Analisar' }),
    ).toBeTruthy();
  });

  it('diz no nome da conexão que a execução passou por ela', async () => {
    render(viewer({ taken: [exitKey({ stepRef: 'start', exitId: 'out' })] }));

    expect(
      await screen.findByRole('group', {
        name: 'Conexão de Início para Analisar, caminho percorrido',
      }),
    ).toBeTruthy();
    expect(
      screen.getByRole('group', { name: 'Conexão de Analisar para Cobrança' }),
    ).toBeTruthy();
  });

  it('explica as marcas na legenda', () => {
    render(viewer());

    const legend = screen.getByRole('list', { name: 'Legenda do diagrama' });
    expect(within(legend).getByText('Etapa atual')).toBeTruthy();
    expect(within(legend).getByText('Em espera')).toBeTruthy();
    expect(within(legend).getByText('Concluída')).toBeTruthy();
    expect(within(legend).getByText('Borda acionada')).toBeTruthy();
    expect(within(legend).getByText('Caminho percorrido')).toBeTruthy();
    expect(within(legend).getByText('Sem selo')).toBeTruthy();
  });

  it('não oferece nenhuma ação de edição', async () => {
    render(viewer());
    await findBlock('Etapa: Analisar');

    expect(screen.queryByRole('toolbar')).toBeNull();
    expect(screen.queryByRole('button', { name: /Inserir bloco/ })).toBeNull();
    expect(screen.queryByText('Biblioteca de blocos')).toBeNull();
  });

  it('ao selecionar um bloco, mostra de onde se chega nele e para onde se segue', async () => {
    render(viewer({ states: { start: 'done', review: 'active' } }));

    fireEvent.click(await findBlock('Etapa: Analisar, etapa atual'));

    const panel = await screen.findByRole('complementary', {
      name: 'Analisar',
    });
    expect(within(panel).getByText('Etapa')).toBeTruthy();
    expect(within(panel).getByText('Etapa atual')).toBeTruthy();
    const from = within(panel).getByRole('region', { name: 'Chega de' });
    const to = within(panel).getByRole('region', { name: 'Segue para' });
    expect(within(from).getByRole('button', { name: 'Início' })).toBeTruthy();

    fireEvent.click(within(to).getByRole('button', { name: 'Cobrança' }));

    expect(
      await screen.findByRole('complementary', { name: 'Cobrança' }),
    ).toBeTruthy();
  });

  it('destaca as conexões que chegam ao bloco selecionado e as que saem dele', async () => {
    render(viewer());

    fireEvent.click(await findBlock('Etapa: Analisar'));

    expect(
      await screen.findByRole('group', {
        name: 'Conexão de Início para Analisar, chega ao bloco selecionado',
      }),
    ).toBeTruthy();
    expect(
      screen.getByRole('group', {
        name: 'Conexão de Analisar para Cobrança, sai do bloco selecionado',
      }),
    ).toBeTruthy();
  });

  it('seleciona o bloco pelo teclado e fecha os detalhes pelo botão do painel', async () => {
    render(viewer());

    fireEvent.keyDown(await findBlock('Etapa: Analisar'), { key: 'Enter' });
    await screen.findByRole('complementary', { name: 'Analisar' });
    fireEvent.click(
      screen.getByRole('button', { name: 'Fechar os detalhes do bloco' }),
    );

    expect(
      await screen.findByRole('complementary', { name: 'Etapas da execução' }),
    ).toBeTruthy();
  });

  it('diz que a execução ainda não chegou ao bloco sem estado', async () => {
    render(viewer());

    fireEvent.click(await findBlock('Fim'));

    const panel = await screen.findByRole('complementary', { name: 'Fim' });
    expect(
      within(panel).getByText('A execução ainda não chegou a este bloco.'),
    ).toBeTruthy();
  });

  it('organiza os blocos só nesta tela e volta ao desenho publicado', async () => {
    render(viewer());
    await findBlock('Etapa: Analisar');
    const restore = screen.getByRole('button', {
      name: 'Voltar ao desenho',
    }) as HTMLButtonElement;

    expect(restore.disabled).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: 'Organizar' }));
    expect(restore.disabled).toBe(false);

    fireEvent.click(restore);
    expect(restore.disabled).toBe(true);
  });

  it('muda a largura da raia só nesta tela e volta à do desenho', async () => {
    render(viewer({ documentText: drawingText({ lanes }) }));
    const handle = await screen.findByRole('separator', {
      name: 'Largura da raia Financeiro',
    });
    const restore = screen.getByRole('button', {
      name: 'Voltar ao desenho',
    }) as HTMLButtonElement;

    fireEvent.keyDown(handle, { key: 'ArrowRight' });

    expect(
      screen
        .getByRole('separator', { name: 'Largura da raia Financeiro' })
        .getAttribute('aria-valuenow'),
    ).toBe('272');
    expect(restore.disabled).toBe(false);

    fireEvent.click(restore);

    expect(
      screen
        .getByRole('separator', { name: 'Largura da raia Financeiro' })
        .getAttribute('aria-valuenow'),
    ).toBe('256');
    expect(restore.disabled).toBe(true);
  });

  it('oferece ajustar o diagrama à tela', async () => {
    render(viewer());
    await findBlock('Etapa: Analisar');

    const fit = screen.getByRole('button', { name: 'Ajustar à tela' });
    fireEvent.click(fit);

    expect(within(diagram()).getByText('Analisar')).toBeTruthy();
  });

  it('mostra as raias do processo principal', async () => {
    render(viewer({ documentText: drawingText({ lanes }) }));
    await findBlock('Etapa: Analisar');

    expect(within(diagram()).getByText('Financeiro')).toBeTruthy();
  });

  it('abre o subprocesso e mostra os estados das etapas de dentro dele', async () => {
    render(
      viewer({
        documentText: drawingText({ lanes }),
        states: { billing: 'active', 'billing/charge': 'active' },
        taken: [exitKey({ stepRef: 'billing/charge', exitId: 'out' })],
      }),
    );

    fireEvent.click(
      await screen.findByRole('button', { name: 'Abrir Cobrança' }),
    );

    expect(await findBlock('Etapa: Cobrar, etapa atual')).toBeTruthy();
    expect(
      await screen.findByRole('group', {
        name: 'Conexão de Cobrar para Pago, caminho percorrido',
      }),
    ).toBeTruthy();
    const levels = screen.getByRole('navigation', {
      name: 'Níveis do processo',
    });
    expect(
      within(levels).getByText('Cobrança').getAttribute('aria-current'),
    ).toBe('page');
    expect(within(diagram()).queryByText('Analisar')).toBeNull();
    expect(within(diagram()).queryByText('Financeiro')).toBeNull();
  });

  it('volta ao processo principal pela trilha', async () => {
    render(viewer({ states: { review: 'active' } }));
    fireEvent.click(
      await screen.findByRole('button', { name: 'Abrir Cobrança' }),
    );
    await findBlock('Etapa: Cobrar');

    fireEvent.click(screen.getByRole('button', { name: 'Processo principal' }));

    expect(await findBlock('Etapa: Analisar, etapa atual')).toBeTruthy();
    expect(
      screen.queryByRole('navigation', { name: 'Níveis do processo' }),
    ).toBeNull();
  });

  it('avisa quando o subprocesso aberto não tem blocos desenhados', async () => {
    const empty = block({
      id: 'billing',
      type: 'subprocess',
      data: { label: 'Cobrança' },
    });
    render(
      viewer({
        documentText: drawingText({
          nodes: [
            block({ id: 'start', type: 'start' }),
            block({ id: 'review', type: 'task' }),
            empty,
            block({ id: 'end', type: 'end' }),
          ],
        }),
      }),
    );

    fireEvent.click(
      await screen.findByRole('button', { name: 'Abrir Cobrança' }),
    );

    expect(
      await screen.findByText(
        'Este nível do processo não tem blocos desenhados.',
      ),
    ).toBeTruthy();
  });

  it('volta ao nível que ainda existe quando o desenho muda com um subprocesso aberto', async () => {
    const { rerender } = render(viewer());
    fireEvent.click(
      await screen.findByRole('button', { name: 'Abrir Cobrança' }),
    );
    await findBlock('Etapa: Cobrar');

    rerender(
      viewer({
        documentText: drawingText({
          nodes: [
            block({ id: 'start', type: 'start' }),
            block({ id: 'review', type: 'task', data: { label: 'Revisar' } }),
            block({ id: 'billing', type: 'task', data: { label: 'Faturar' } }),
            block({ id: 'end', type: 'end' }),
          ],
        }),
      }),
    );

    expect(await findBlock('Etapa: Revisar')).toBeTruthy();
    expect(
      screen.queryByRole('navigation', { name: 'Níveis do processo' }),
    ).toBeNull();
  });

  it('imprime o desenho com as marcas de por onde a execução passou', async () => {
    render(viewer({ states: { review: 'active' }, printable: true }));

    const print = await screen.findByRole('button', { name: 'Imprimir' });
    const organize = screen.getByRole('button', { name: 'Organizar' });
    expect(print.parentElement).toBe(organize.parentElement);
    fireEvent.click(print);

    const dialog = screen.getByRole('dialog', { name: 'Imprimir o diagrama' });
    expect(await within(dialog).findByText(/^A impressão tem/)).toBeTruthy();
    const [sheet] = within(dialog).getAllByRole('region', {
      name: /^Folha 1 de .*, Processo principal$/,
    });
    expect(await within(sheet).findByText('Etapa atual')).toBeTruthy();
    expect(within(dialog).getByLabelText('Cobrança')).toBeTruthy();

    fireEvent.click(within(dialog).getByRole('button', { name: 'Fechar' }));
    expect(
      screen.queryByRole('dialog', { name: 'Imprimir o diagrama' }),
    ).toBeNull();
  });

  it('só oferece a impressão a quem a pede, porque a simulação já abre numa janela', async () => {
    render(viewer());

    expect(await findBlock('Fim')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Imprimir' })).toBeNull();
  });

  it('mostra o estado de erro, sem quebrar, quando o desenho está ilegível', () => {
    render(viewer({ documentText: '{quebrado' }));

    expect(screen.getByRole('alert').textContent).toContain(
      'Não foi possível ler o desenho deste processo.',
    );
    expect(screen.queryByLabelText('Diagrama da execução')).toBeNull();
  });
});
