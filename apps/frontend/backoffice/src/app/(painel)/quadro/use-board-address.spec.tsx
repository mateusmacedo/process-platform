import { act, render, screen } from '@testing-library/react';
import { Activity, type ReactElement, StrictMode, useState } from 'react';

import { writeWorkspaceAddress } from '@/core/session/panel-address';

import { allCards, type Board } from './model/board';
import { createBoard } from './model/board-state';
import { cardKey } from './model/card-key';
import { readRequestedBoard, useBoardAddress } from './use-board-address';
import { useCardUrl } from './use-card-url';

interface NamedBoardParams {
  readonly keyPrefix: string;
  readonly titles: readonly string[];
}

function boardOf({ keyPrefix, titles }: NamedBoardParams): Board {
  return createBoard({
    lanes: [
      {
        id: 'todo',
        title: 'A fazer',
        cards: titles.map((title, index) => ({
          id: `card-${index + 1}`,
          title,
        })),
      },
    ],
    config: { keyPrefix },
  });
}

const BOARDS: Readonly<Record<string, Board>> = {
  'board-1': boardOf({ keyPrefix: 'CMP', titles: ['Notebooks', 'Cadeiras'] }),
  'board-2': boardOf({
    keyPrefix: 'PES',
    titles: ['Lívia', 'Rafael', 'Marina'],
  }),
};

interface BoardScreenProps {
  readonly boardId: string;
}

/** O que a tela de um quadro faz com o endereço: abre o card pedido e escreve o que está aberto. */
function BoardScreen({ boardId }: Readonly<BoardScreenProps>) {
  const board = BOARDS[boardId] as Board;
  const [openId, setOpenId] = useState<string | undefined>(undefined);
  const card = allCards(board.lanes).find((item) => item.id === openId);
  useCardUrl({
    ready: true,
    board,
    boardId,
    openKey: card
      ? cardKey({ card, prefix: board.config.keyPrefix })
      : undefined,
    onOpen: setOpenId,
    onUnavailable: () => undefined,
  });
  return <p>Card aberto: {card?.title ?? 'nenhum'}</p>;
}

/** O que a tela de vários quadros faz com o endereço: abre o quadro pedido e remonta a tela dele. */
function Workspace() {
  const [activeId, setActiveId] = useState(
    () => readRequestedBoard() ?? 'board-1',
  );
  useBoardAddress({
    ready: true,
    boardId: activeId,
    onRequested: (requested) => {
      const known = requested in BOARDS;
      if (known) {
        setActiveId(requested);
      }
      return known;
    },
  });
  return (
    <>
      <p>Quadro aberto: {activeId}</p>
      <BoardScreen key={activeId} boardId={activeId} />
    </>
  );
}

interface PageProps {
  /** A pessoa está na tela do quadro; fora dela, a tela continua viva em segundo plano. */
  readonly visible: boolean;
}

// NOTE: o modo estrito repete os efeitos ao montar e ao reexibir, como o servidor de desenvolvimento do painel faz.
function Page({ visible }: Readonly<PageProps>) {
  return (
    <StrictMode>
      <Activity mode={visible ? 'visible' : 'hidden'}>
        <Workspace />
      </Activity>
    </StrictMode>
  );
}

function address(): string {
  return `${window.location.pathname}${window.location.search}`;
}

interface ReturnParams {
  readonly rerender: (ui: ReactElement) => void;
  /** Endereço do link por onde a pessoa volta. */
  readonly href: string;
}

/** A pessoa sai da tela do quadro, navega por outra página e volta por um link com outro endereço. */
function leaveAndReturnTo({ rerender, href }: ReturnParams): void {
  act(() => rerender(<Page visible={false} />));
  window.history.replaceState(null, '', href);
  act(() => rerender(<Page visible />));
}

interface RouterDouble {
  /** O React confirma o estado do roteador, e ele regrava o endereço que conhece. */
  readonly commit: () => void;
  readonly uninstall: () => void;
}

// WHY: repete o `replaceState` do `app-router.js` do Next, que ignora a escrita cujo estado já leva `__NA`.
function installRouterDouble(): RouterDouble {
  const original = window.history.replaceState;
  const write = original.bind(window.history);
  let known = window.location.href;
  write({ __NA: true }, '');
  window.history.replaceState = (data, unused, url) => {
    if (data?.__NA) {
      write(data, unused, url);
      return;
    }
    known = new URL(url ?? known, window.location.href).href;
    write({ ...data, __NA: true }, unused, url);
  };
  return {
    commit: () => write({ __NA: true }, '', known),
    uninstall: () => {
      window.history.replaceState = original;
    },
  };
}

function OpenedBoard({ boardId }: Readonly<BoardScreenProps>) {
  useBoardAddress({ ready: true, boardId });
  return null;
}

describe('endereço do quadro e do card', () => {
  afterEach(() => {
    window.history.replaceState(null, '', '/');
  });

  it('abre o quadro e o card do endereço e mantém os dois nele', () => {
    window.history.replaceState(null, '', '/quadro?quadro=board-2&card=PES-3');

    render(<Page visible />);

    expect(screen.getByText('Quadro aberto: board-2')).toBeTruthy();
    expect(screen.getByText('Card aberto: Marina')).toBeTruthy();
    expect(address()).toBe('/quadro?quadro=board-2&card=PES-3');
  });

  it('ao voltar por um link, abre o quadro e o card que o link pede, e não os de antes', () => {
    window.history.replaceState(null, '', '/quadro?quadro=board-2&card=PES-3');
    const { rerender } = render(<Page visible />);

    leaveAndReturnTo({ rerender, href: '/quadro?quadro=board-1&card=CMP-1' });

    expect(screen.getByText('Quadro aberto: board-1')).toBeTruthy();
    expect(screen.getByText('Card aberto: Notebooks')).toBeTruthy();
    expect(address()).toBe('/quadro?quadro=board-1&card=CMP-1');
  });

  it('ao voltar por um link para outro card do mesmo quadro, abre o card do link', () => {
    window.history.replaceState(null, '', '/quadro?quadro=board-2&card=PES-3');
    const { rerender } = render(<Page visible />);

    leaveAndReturnTo({ rerender, href: '/quadro?quadro=board-2&card=PES-1' });

    expect(screen.getByText('Quadro aberto: board-2')).toBeTruthy();
    expect(screen.getByText('Card aberto: Lívia')).toBeTruthy();
    expect(address()).toBe('/quadro?quadro=board-2&card=PES-1');
  });

  it('ao voltar por um link para um quadro que não existe, fica no quadro aberto', () => {
    window.history.replaceState(null, '', '/quadro?quadro=board-2');
    const { rerender } = render(<Page visible />);

    leaveAndReturnTo({ rerender, href: '/quadro?quadro=sumiu&card=XX-1' });

    expect(screen.getByText('Quadro aberto: board-2')).toBeTruthy();
    expect(address()).toBe('/quadro?quadro=board-2');
  });

  it('o quadro gravado no endereço sobrevive ao roteador confirmar a escrita anterior', () => {
    window.history.replaceState(null, '', '/quadro?quadro=sumiu');
    const router = installRouterDouble();
    writeWorkspaceAddress('w-1');

    render(<OpenedBoard boardId="board-1" />);
    act(() => router.commit());

    expect(address()).toBe('/quadro?quadro=board-1&espaco=w-1');
    router.uninstall();
  });
});
