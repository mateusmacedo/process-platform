import {
  type RenderHookResult,
  renderHook,
  waitFor,
} from '@testing-library/react';
import type { Mock } from 'vitest';

import type {
  BoardSeed,
  FakeBoardService,
} from './store/board-service-test-kit';
import { setupStore } from './store/command-store-test-kit';
import { type BoardState, useBoard } from './use-board';

type RefusalNotice = (text: string) => void;

type BoardHook = RenderHookResult<BoardState, unknown>;

export interface ServiceBoardHook {
  readonly hook: BoardHook;
  /** O serviço simulado, para o teste pedir falhas ou conferir as chamadas. */
  readonly service: FakeBoardService;
  /** Os avisos de recusa que a tela mostraria. */
  readonly onRefused: Mock<RefusalNotice>;
}

/** Espera o `useBoard` com o quadro lido e a primeira página de cada coluna já recebida. */
export async function boardRead(result: BoardHook['result']): Promise<void> {
  await waitFor(() => {
    const { storage, board } = result.current;
    expect(storage.phase.kind).toBe('ready');
    const stillReading = board.lanes.filter(
      (lane) => lane.page?.kind === 'loading',
    );
    expect(stillReading).toEqual([]);
  });
}

/** O `useBoard` sobre o serviço simulado semeado com este quadro, com a primeira leitura já feita. */
export async function renderServiceBoard(
  seed: BoardSeed,
): Promise<ServiceBoardHook> {
  const { service, store } = setupStore(seed);
  const onRefused = vi.fn<RefusalNotice>();
  const hook = renderHook(() => useBoard({ store, onRefused }));
  await boardRead(hook.result);
  return { hook, service, onRefused };
}
