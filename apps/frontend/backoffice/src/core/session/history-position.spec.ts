import { waitFor } from '@testing-library/react';
import type { Mock } from 'vitest';

import {
  guardTraversals,
  type HeldTraversal,
  HISTORY_POSITION_KEY,
  installHistoryPosition,
  type TraversalGate,
} from './history-position';

const NEXT_STATE = { __NA: true };

let uninstall: () => void;
/** Todo `popstate` que o navegador dispara, inclusive os segurados. */
let arrivals: Mock<() => void>;
/** Faz o papel do ouvinte do roteador: só vê o que passou. */
let router: Mock<() => void>;

function path(): string {
  return window.location.pathname;
}

function position(): unknown {
  return window.history.state?.[HISTORY_POSITION_KEY];
}

async function arrived(times: number): Promise<void> {
  await waitFor(() => expect(arrivals).toHaveBeenCalledTimes(times));
}

interface Holding {
  readonly gate: Mock<TraversalGate>;
  readonly held: HeldTraversal[];
}

function holdEverything(): Holding {
  const held: HeldTraversal[] = [];
  const gate = vi.fn<TraversalGate>((traversal) => {
    held.push(traversal);
    return true;
  });
  guardTraversals(gate);
  return { gate, held };
}

describe('history-position', () => {
  beforeEach(() => {
    window.history.replaceState(NEXT_STATE, '', '/a');
    arrivals = vi.fn<() => void>();
    router = vi.fn<() => void>();
    window.addEventListener('popstate', arrivals, true);
    uninstall = installHistoryPosition();
    window.history.pushState(NEXT_STATE, '', '/b');
    window.history.pushState(NEXT_STATE, '', '/c');
    window.addEventListener('popstate', router);
  });

  afterEach(() => {
    uninstall();
    window.removeEventListener('popstate', arrivals, true);
    window.removeEventListener('popstate', router);
    vi.restoreAllMocks();
  });

  it('numera cada entrada nova, mantém a posição ao substituir e preserva o resto do estado', () => {
    const current = position() as number;

    window.history.replaceState({ __NA: true, tree: 't' }, '', '/c2');
    expect(window.history.state).toEqual({
      __NA: true,
      tree: 't',
      [HISTORY_POSITION_KEY]: current,
    });

    window.history.pushState(NEXT_STATE, '', '/d');
    expect(position()).toBe(current + 1);
  });

  it('deixa o estado nulo como está, para o Next não recarregar a página', () => {
    window.history.replaceState(null, '', '/c2');
    expect(window.history.state).toBeNull();

    window.history.pushState(null, '', '/d');
    expect(window.history.state).toBeNull();
  });

  it('instalar de novo não faz nada, e desinstalar devolve o histórico como era', () => {
    const patchedPush = window.history.pushState;

    expect(installHistoryPosition()).toBe(uninstall);
    expect(window.history.pushState).toBe(patchedPush);

    uninstall();
    window.history.pushState(NEXT_STATE, '', '/d');

    expect(window.history.pushState).not.toBe(patchedPush);
    expect(position()).toBeUndefined();
  });

  it('numera a entrada aberta que ainda não tinha posição', () => {
    uninstall();
    window.history.replaceState(NEXT_STATE, '', '/c');

    uninstall = installHistoryPosition();

    expect(position()).toBe(0);
  });

  it('depois de recarregar, conta a partir da posição que a entrada já tinha', async () => {
    uninstall();
    uninstall = installHistoryPosition();
    holdEverything();
    const go = vi.spyOn(window.history, 'go');

    window.history.back();
    await arrived(2);

    expect(go.mock.calls).toEqual([[1]]);
    expect(path()).toBe('/c');
  });

  it('sem pergunta registrada, o voltar chega ao roteador', async () => {
    window.history.back();
    await arrived(1);

    expect(router).toHaveBeenCalledTimes(1);
    expect(path()).toBe('/b');
  });

  it('a travessia que passou vira o ponto de partida da seguinte', async () => {
    window.history.back();
    await arrived(1);
    holdEverything();
    const go = vi.spyOn(window.history, 'go');

    window.history.back();
    await arrived(3);

    expect(go.mock.calls).toEqual([[1]]);
    expect(path()).toBe('/b');
  });

  it('segura o voltar: o roteador não vê nada, o endereço volta e a pergunta recebe o destino', async () => {
    const { held } = holdEverything();

    window.history.back();
    await arrived(2);

    expect(held).toHaveLength(1);
    expect(new URL(held[0].url).pathname).toBe('/b');
    expect(router).not.toHaveBeenCalled();
    expect(path()).toBe('/c');
  });

  it('depois de cancelada, a travessia seguinte pergunta de novo', async () => {
    const { gate } = holdEverything();
    window.history.back();
    await arrived(2);

    window.history.back();
    await arrived(4);

    expect(gate).toHaveBeenCalledTimes(2);
    expect(router).not.toHaveBeenCalled();
    expect(path()).toBe('/c');
  });

  it('segura também o avançar, desfazendo para trás', async () => {
    window.history.back();
    await arrived(1);
    const { held } = holdEverything();
    const go = vi.spyOn(window.history, 'go');

    window.history.forward();
    await arrived(3);

    expect(new URL(held[0].url).pathname).toBe('/c');
    expect(go.mock.calls).toEqual([[-1]]);
    expect(path()).toBe('/b');
  });

  it('retomar leva ao destino de um salto de duas entradas, e o roteador vê a chegada', async () => {
    const { gate, held } = holdEverything();
    window.history.go(-2);
    await arrived(2);
    expect(path()).toBe('/c');
    gate.mockReturnValue(false);

    held[0].resume();
    await arrived(3);

    expect(path()).toBe('/a');
    expect(router).toHaveBeenCalledTimes(1);
  });

  it('com outra travessia no meio do desfazer, insiste até a entrada de origem', () => {
    holdEverything();
    const origin = position() as number;
    const go = vi.spyOn(window.history, 'go').mockImplementation(() => {});
    const popstate = (at: number) =>
      window.dispatchEvent(
        new PopStateEvent('popstate', {
          state: { [HISTORY_POSITION_KEY]: at },
        }),
      );
    popstate(origin - 1);

    popstate(origin - 2);
    popstate(origin);

    expect(go.mock.calls).toEqual([[1], [2]]);
    expect(router).not.toHaveBeenCalled();
  });

  it('solta o desfazer quando chega uma entrada sem posição', () => {
    const { gate } = holdEverything();
    const origin = position() as number;
    vi.spyOn(window.history, 'go').mockImplementation(() => {});
    const popstate = (state: object) =>
      window.dispatchEvent(new PopStateEvent('popstate', { state }));
    popstate({ [HISTORY_POSITION_KEY]: origin - 1 });

    popstate(NEXT_STATE);
    popstate({ [HISTORY_POSITION_KEY]: origin - 1 });

    expect(router).toHaveBeenCalledTimes(1);
    expect(gate).toHaveBeenCalledTimes(2);
  });

  it('a âncora herda o estado anterior com a posição seguinte, e voltar dela é segurado', async () => {
    const before = position() as number;

    window.location.hash = 'conteudo';
    await arrived(1);

    expect(window.history.state).toEqual({
      __NA: true,
      [HISTORY_POSITION_KEY]: before + 1,
    });
    holdEverything();
    const go = vi.spyOn(window.history, 'go');

    window.history.back();
    await arrived(3);

    expect(go.mock.calls).toEqual([[1]]);
    expect(window.location.hash).toBe('#conteudo');
  });

  it('corre antes do ouvinte que se registrou primeiro no window', async () => {
    uninstall();
    const early = vi.fn<() => void>();
    window.addEventListener('popstate', early);
    uninstall = installHistoryPosition();
    holdEverything();

    window.history.back();
    await arrived(2);

    expect(early).not.toHaveBeenCalled();
    window.removeEventListener('popstate', early);
  });

  it('retirar uma pergunta antiga não retira a que a substituiu', async () => {
    const release = guardTraversals(() => true);
    const { gate } = holdEverything();

    release();
    window.history.back();
    await arrived(2);

    expect(gate).toHaveBeenCalledTimes(1);
  });

  it('retirada a pergunta, o voltar passa', async () => {
    const release = guardTraversals(() => true);

    release();
    window.history.back();
    await arrived(1);

    expect(path()).toBe('/b');
    expect(router).toHaveBeenCalledTimes(1);
  });
});
