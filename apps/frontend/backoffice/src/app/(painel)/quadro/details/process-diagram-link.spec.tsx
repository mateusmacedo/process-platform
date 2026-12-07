import { act, fireEvent, render, screen } from '@testing-library/react';

import { begin } from '@/shared/process/engine-test-kit';
import { linearPlan } from '@/shared/process/engine-test-plans';
import type { BoardCard } from '../model/board';
import { processBoard } from '../model/process-test-data';
import { DEFAULT_BOARD_ID } from '../model/workspace';
import type { SaveStatus } from '../store/board-store';
import { ProcessBoardProvider } from '../use-process-board';
import { RUN_NOT_SAVED } from '../use-run-diagram';
import { ProcessDiagramLink } from './process-diagram-link';

const WAITING_TEXT = 'Gravando o quadro antes de abrir…';

const run = begin(linearPlan);
const card: BoardCard = { id: 'c1', title: 'Card c1', number: 7, process: run };
const board = processBoard({ todo: [card] });

/** O que o navegador faria com cada clique no link, na ordem: `true` quando seguiria o endereço. */
let followed: boolean[] = [];

function recordClick(event: MouseEvent): void {
  followed.push(!event.defaultPrevented);
  // NOTE: o jsdom não navega e reclama quando tentam; o clique é segurado aqui, depois de a tela já ter decidido.
  event.preventDefault();
}

/** A espera pela gravação do quadro no servidor, que o teste termina com a situação que quiser. */
function heldFlush() {
  const finishers: ((status: SaveStatus) => void)[] = [];
  const flush = vi.fn(
    () =>
      new Promise<SaveStatus>((resolve) => {
        finishers.push(resolve);
      }),
  );
  return {
    flush,
    finish: async (status: SaveStatus) => {
      await act(async () => {
        finishers.shift()?.(status);
      });
    },
  };
}

interface RenderLinkParams {
  /** Com ela, o quadro é gravado num servidor. */
  readonly flush?: () => Promise<SaveStatus>;
}

function renderLink(params: RenderLinkParams = {}) {
  return render(
    <ProcessBoardProvider board={board} flush={params.flush}>
      <ProcessDiagramLink card={card} />
    </ProcessBoardProvider>,
  );
}

function link(): HTMLAnchorElement {
  return screen.getByRole<HTMLAnchorElement>('link', { name: 'Ver diagrama' });
}

function middleClick(target: HTMLElement): void {
  fireEvent(
    target,
    new MouseEvent('auxclick', { bubbles: true, cancelable: true, button: 1 }),
  );
}

beforeEach(() => {
  followed = [];
  document.addEventListener('click', recordClick);
  window.history.replaceState(null, '', '/quadro?quadro=b7');
});

afterEach(() => {
  document.removeEventListener('click', recordClick);
  window.history.replaceState(null, '', '/');
});

describe('ProcessDiagramLink: quadro sem gravação no servidor', () => {
  it('aponta para a página do diagrama, com o quadro e o card da execução', () => {
    renderLink();

    const address = new URL(link().href);

    expect(address.pathname).toBe('/processos/execucao');
    expect(address.searchParams.get('ref')).toBe('b7:c1');
  });

  it('sem quadro no endereço da página, aponta para o quadro principal', () => {
    window.history.replaceState(null, '', '/quadro');
    renderLink();

    const address = new URL(link().href);

    expect(address.searchParams.get('ref')).toBe(`${DEFAULT_BOARD_ID}:c1`);
  });

  it('sem gravação a esperar, deixa o link seguir', () => {
    renderLink();

    fireEvent.click(link());

    expect(followed).toEqual([true]);
    expect(screen.queryByRole('alert')).toBeNull();
  });
});

describe('ProcessDiagramLink: quadro gravado no servidor', () => {
  it('segura o clique, diz que está gravando e segue quando a gravação termina', async () => {
    const held = heldFlush();
    renderLink({ flush: held.flush });

    fireEvent.click(link());

    expect(followed).toEqual([false]);
    expect(held.flush).toHaveBeenCalledTimes(1);
    expect(screen.getByRole('status').textContent).toBe(WAITING_TEXT);
    expect(link().getAttribute('aria-disabled')).toBe('true');

    await held.finish({ kind: 'saved' });

    expect(followed).toEqual([false, true]);
    expect(screen.getByRole('status').textContent).toBe('');
    expect(link().hasAttribute('aria-disabled')).toBe(false);
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('ignora o clique repetido enquanto a gravação corre', async () => {
    const held = heldFlush();
    renderLink({ flush: held.flush });
    fireEvent.click(link());

    fireEvent.click(link());

    expect(held.flush).toHaveBeenCalledTimes(1);
    await held.finish({ kind: 'saved' });
    expect(followed).toEqual([false, false, true]);
  });

  it.each<[string, SaveStatus]>([
    ['falha', { kind: 'failed', message: 'Sem conexão.', busy: false }],
  ])(
    'não segue e diz por quê quando a gravação termina em %s',
    async (_name, status) => {
      const held = heldFlush();
      renderLink({ flush: held.flush });
      fireEvent.click(link());

      await held.finish(status);

      expect(followed).toEqual([false]);
      expect(screen.getByRole('alert').textContent).toBe(RUN_NOT_SAVED);
      expect(screen.getByRole('status').textContent).toBe('');
    },
  );

  it('no clique seguinte, tira o aviso, espera de novo e segue quando a gravação dá certo', async () => {
    const held = heldFlush();
    renderLink({ flush: held.flush });
    fireEvent.click(link());
    await held.finish({ kind: 'failed', message: 'Sem conexão.', busy: false });

    fireEvent.click(link());

    expect(screen.queryByRole('alert')).toBeNull();
    expect(screen.getByRole('status').textContent).toBe(WAITING_TEXT);
    await held.finish({ kind: 'saved' });
    expect(held.flush).toHaveBeenCalledTimes(2);
    expect(followed).toEqual([false, false, true]);
  });

  it.each([
    ['Ctrl', 'ctrlKey'],
    ['Command', 'metaKey'],
    ['Shift', 'shiftKey'],
  ] as const)(
    'com a tecla %s, deixa o navegador abrir em outro lugar e manda gravar sem esperar',
    (_name, key) => {
      const held = heldFlush();
      renderLink({ flush: held.flush });
      fireEvent.click(link(), { [key]: true });
      expect(followed).toEqual([true]);
      expect(held.flush).toHaveBeenCalledTimes(1);
      expect(screen.getByRole('status').textContent).toBe('');
    },
  );

  it('no clique do meio, manda gravar', () => {
    const held = heldFlush();
    renderLink({ flush: held.flush });
    middleClick(link());
    expect(held.flush).toHaveBeenCalledTimes(1);
  });

  it('não abre o diagrama quando o link saiu da tela durante a espera', async () => {
    const held = heldFlush();
    const view = renderLink({ flush: held.flush });
    fireEvent.click(link());
    view.unmount();

    await held.finish({ kind: 'saved' });

    expect(followed).toEqual([false]);
  });
});
