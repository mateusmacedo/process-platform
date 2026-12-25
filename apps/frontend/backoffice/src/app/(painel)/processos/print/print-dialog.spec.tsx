import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import type { GraphNode } from '../model/blocks';
import {
  DOCUMENT_VERSION,
  type Lane,
  type ProcessDocument,
} from '../model/document';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { PrintDialog, type PrintDialogProps } from './print-dialog';
import { DRAWING_TIMEOUT } from './use-print-dialog';

mockReactFlow();

/** Onde a segunda etapa fica para o desenho passar de uma folha A4 em pé e caber numa A3. */
const NEXT_SHEET = 1400;

/** A classe do tema que tira um elemento do papel. */
const NOT_PRINTED = 'd-print-none';

const TWO_SHEETS = 'A impressão tem 2 folhas.';
const ONE_SHEET = 'A impressão tem 1 folha.';
const ANY_SYMBOL = /continua na folha|vem da folha/;
const EMPTY_LEVEL = /este nível não tem elementos para imprimir/;

interface StepAtParams {
  readonly id: string;
  readonly label: string;
  readonly y: number;
}

function stepAt({ id, label, y }: StepAtParams): GraphNode {
  return {
    ...block({ id, type: 'task', data: { label } }),
    position: { x: 0, y },
  };
}

interface DrawingParams {
  /** Onde fica a etapa Aprovar, ligada à Revisar. */
  readonly approveAt?: number;
  readonly lanes?: readonly Lane[];
}

/** Revisar, Aprovar mais abaixo e o subprocesso Cobrança, ainda sem desenho. */
function drawing({
  approveAt = NEXT_SHEET,
  lanes = [],
}: DrawingParams = {}): ProcessDocument {
  return {
    version: DOCUMENT_VERSION,
    lanes,
    graph: {
      nodes: [
        stepAt({ id: 'review', label: 'Revisar', y: 0 }),
        stepAt({ id: 'approve', label: 'Aprovar', y: approveAt }),
        block({
          id: 'billing',
          type: 'subprocess',
          data: { label: 'Cobrança', process: { nodes: [], edges: [] } },
        }),
      ],
      edges: [link({ source: 'review', target: 'approve' })],
    },
  };
}

function renderDialog(props: Partial<PrintDialogProps> = {}) {
  const onClose = vi.fn();
  const view = render(
    <PrintDialog document={drawing()} onClose={onClose} {...props} />,
  );
  return { ...view, onClose };
}

function printButton() {
  return screen.getByRole('button', { name: 'Imprimir' }) as HTMLButtonElement;
}

function sheet(name: string) {
  return screen.getByRole('region', { name });
}

function printedSheets() {
  return document.querySelectorAll('.process-print .process-print-page');
}

/** O jsdom não tem janela de impressão. */
function stubPrint() {
  const print = vi.fn();
  vi.stubGlobal('print', print);
  return print;
}

/** O navegador que nunca mede os blocos, como numa aba em segundo plano. */
function stopMeasuring() {
  class SilentResizeObserver {
    readonly observe = vi.fn();
    readonly unobserve = vi.fn();
    readonly disconnect = vi.fn();
  }
  vi.stubGlobal('ResizeObserver', SilentResizeObserver);
}

/**
 * Troca só o `setTimeout`, que é quem conta o prazo.
 *
 * WHY: o jsdom toca o `requestAnimationFrame` e o acerto de foco num `setInterval` global. Com o relógio falso inteiro,
 * esse intervalo pode nascer falso e morre quando o relógio real volta: os testes seguintes do arquivo esperam um
 * quadro que não vem.
 */
function fakeDeadlineClock() {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
}

function waitForDeadline() {
  act(() => {
    vi.advanceTimersByTime(DRAWING_TIMEOUT);
  });
}

describe('PrintDialog', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
    mockReactFlow();
  });

  it('avisa que prepara as folhas e diz quantas são antes de imprimir', async () => {
    renderDialog();

    expect(screen.getByText('Preparando as folhas…')).toBeTruthy();
    expect(printButton().disabled).toBe(true);

    expect(await screen.findByText(TWO_SHEETS)).toBeTruthy();
    expect(screen.queryByText('Preparando as folhas…')).toBeNull();
    expect(printButton().disabled).toBe(false);
  });

  it('mostra em cada folha da prévia um símbolo do par da ligação cortada', async () => {
    renderDialog();
    await screen.findByText(TWO_SHEETS);

    const first = sheet('Folha 1 de 2, Processo principal');
    expect(
      within(first).getByText(
        'A: conexão de Revisar para Aprovar, continua na folha 2',
      ),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Próxima folha' }));

    const second = sheet('Folha 2 de 2, Processo principal');
    expect(
      within(second).getByText(
        'A: conexão de Revisar para Aprovar, vem da folha 1',
      ),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Folha anterior' }));
    expect(sheet('Folha 1 de 2, Processo principal')).toBeTruthy();
  });

  it('não mostra símbolo nenhum quando o desenho cabe numa folha', async () => {
    renderDialog({ document: drawing({ approveAt: 200 }) });

    expect(await screen.findByText(ONE_SHEET)).toBeTruthy();
    expect(screen.queryByText(ANY_SYMBOL)).toBeNull();
  });

  it('refaz as folhas pelo papel, pela orientação e pela escala', async () => {
    renderDialog();
    await screen.findByText(TWO_SHEETS);
    fireEvent.click(screen.getByRole('button', { name: 'Próxima folha' }));

    fireEvent.change(screen.getByLabelText('Papel'), {
      target: { value: 'a3' },
    });
    expect(screen.getByText(ONE_SHEET)).toBeTruthy();
    expect(sheet('Folha 1 de 1, Processo principal')).toBeTruthy();

    fireEvent.change(screen.getByLabelText('Papel'), {
      target: { value: 'a4' },
    });
    fireEvent.change(screen.getByLabelText('Orientação'), {
      target: { value: 'landscape' },
    });
    expect(screen.getByText('A impressão tem 3 folhas.')).toBeTruthy();

    fireEvent.change(screen.getByLabelText('Escala'), {
      target: { value: '25' },
    });
    expect(screen.getByText(ONE_SHEET)).toBeTruthy();
  });

  it('avisa do nível sem elementos e não deixa imprimir só ele', async () => {
    renderDialog();
    await screen.findByText(TWO_SHEETS);

    fireEvent.click(screen.getByLabelText('Cobrança'));
    expect(screen.getByText(EMPTY_LEVEL).textContent).toContain('Cobrança');
    expect(printButton().disabled).toBe(false);

    fireEvent.click(screen.getByLabelText('Processo principal'));
    expect(screen.getByText(EMPTY_LEVEL)).toBeTruthy();
    expect(screen.queryByText(TWO_SHEETS)).toBeNull();
    expect(printButton().disabled).toBe(true);

    fireEvent.click(screen.getByLabelText('Cobrança'));
    expect(
      screen.getByText('Marque ao menos um nível para imprimir.'),
    ).toBeTruthy();
    expect(screen.queryByText(EMPTY_LEVEL)).toBeNull();
  });

  it('começa pelo nível aberto na tela', () => {
    renderDialog({ openPath: ['billing'] });

    const level = screen.getByLabelText('Cobrança') as HTMLInputElement;
    expect(level.checked).toBe(true);
    expect(screen.getByText(EMPTY_LEVEL)).toBeTruthy();
  });

  it('mostra o erro quando a medida não fica pronta e tenta de novo', async () => {
    fakeDeadlineClock();
    stopMeasuring();
    renderDialog();
    expect(screen.queryByRole('alert')).toBeNull();

    waitForDeadline();
    expect(screen.getByRole('alert').textContent).toContain(
      'Não foi possível preparar as folhas.',
    );
    expect(printButton().disabled).toBe(true);

    vi.useRealTimers();
    mockReactFlow();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    expect(await screen.findByText(TWO_SHEETS)).toBeTruthy();
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('manda todas as folhas para o navegador, no papel escolhido, e volta depois', async () => {
    const print = stubPrint();
    renderDialog();
    await screen.findByText(TWO_SHEETS);

    const dialog = screen.getByRole('dialog', { name: 'Imprimir o diagrama' });

    fireEvent.click(printButton());
    expect(printButton().disabled).toBe(true);
    await waitFor(() => expect(print).toHaveBeenCalledTimes(1));
    expect(printedSheets()).toHaveLength(2);
    expect(dialog.classList.contains(NOT_PRINTED)).toBe(true);
    expect(document.querySelector('.process-print style')?.textContent).toBe(
      '@page { size: A4 portrait; margin: 10mm; }',
    );

    fireEvent(window, new Event('afterprint'));
    expect(printedSheets()).toHaveLength(0);
    expect(dialog.classList.contains(NOT_PRINTED)).toBe(false);
    expect(printButton().disabled).toBe(false);
    expect(print).toHaveBeenCalledTimes(1);
  });

  it('devolve a página quando a janela some no meio da impressão', async () => {
    const print = stubPrint();
    const { container, unmount } = renderDialog();
    await screen.findByText(TWO_SHEETS);
    fireEvent.click(printButton());
    await waitFor(() => expect(print).toHaveBeenCalledTimes(1));
    expect(container.classList.contains(NOT_PRINTED)).toBe(true);

    unmount();

    expect(container.classList.contains(NOT_PRINTED)).toBe(false);
    expect(document.body.classList.contains('overflow-visible')).toBe(false);
    expect(document.body.style.overflow).toBe('');
  });

  it('mostra o erro quando as folhas não ficam prontas para o papel', async () => {
    const print = stubPrint();
    renderDialog();
    await screen.findByText(TWO_SHEETS);
    fakeDeadlineClock();
    stopMeasuring();

    fireEvent.click(printButton());
    expect(screen.getByText('Preparando as folhas…')).toBeTruthy();
    waitForDeadline();

    expect(screen.getByRole('alert').textContent).toContain(
      'Não foi possível preparar as folhas.',
    );
    expect(printedSheets()).toHaveLength(0);
    expect(print).not.toHaveBeenCalled();
  });

  it('recusa a impressão que passa do limite de folhas', async () => {
    renderDialog({ document: drawing({ approveAt: 100_000 }) });

    const limit = await screen.findByRole('alert');
    expect(limit.textContent).toContain('O limite é de 60 folhas');
    expect(printButton().disabled).toBe(true);
  });

  it('escreve o nome da raia só na folha em que ela aparece de verdade', async () => {
    const print = stubPrint();
    const lanes = [
      { id: 'l1', name: 'Compras', width: 700 },
      { id: 'l2', name: 'Diretoria', width: 256 },
    ];
    renderDialog({ document: drawing({ approveAt: 200, lanes }) });
    await screen.findByText(TWO_SHEETS);

    const first = sheet('Folha 1 de 2, Processo principal');
    expect(await within(first).findByText('Compras')).toBeTruthy();
    expect(within(first).queryByText('Diretoria')).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'Próxima folha' }));
    const second = sheet('Folha 2 de 2, Processo principal');
    expect(await within(second).findByText('Diretoria')).toBeTruthy();

    fireEvent.click(printButton());
    await waitFor(() => expect(print).toHaveBeenCalledTimes(1));
  });

  it('imprime o desenho de quando a janela abriu, mesmo que ele mude por baixo', async () => {
    const { rerender, onClose } = renderDialog();
    await screen.findByText(TWO_SHEETS);

    rerender(
      <PrintDialog document={drawing({ approveAt: 200 })} onClose={onClose} />,
    );

    expect(screen.getByText(TWO_SHEETS)).toBeTruthy();
  });

  it('fecha pelo botão', () => {
    const { onClose } = renderDialog();

    fireEvent.click(screen.getByRole('button', { name: 'Fechar' }));

    expect(onClose).toHaveBeenCalledTimes(1);
  });
});
