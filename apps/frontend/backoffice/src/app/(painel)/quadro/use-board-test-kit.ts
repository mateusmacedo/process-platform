import { act, type RenderHookResult, renderHook } from '@testing-library/react';
import type { Mock } from 'vitest';

import type {
  BoardSeed,
  FakeBoardService,
} from './store/board-service-test-kit';
import { setupStore } from './store/command-store-test-kit';
import { type BoardState, useBoard } from './use-board';

type RefusalNotice = (text: string) => void;

export interface ServiceBoardHook {
  readonly hook: RenderHookResult<BoardState, unknown>;
  /** O serviço simulado, para o teste pedir falhas ou conferir as chamadas. */
  readonly service: FakeBoardService;
  /** Os avisos de recusa que a tela mostraria. */
  readonly onRefused: Mock<RefusalNotice>;
}

/** Deixa o React aplicar o que as respostas do serviço simulado mudaram. */
export async function settle(): Promise<void> {
  for (let round = 0; round < 8; round += 1) {
    await act(() => Promise.resolve());
  }
}

/** O `useBoard` sobre o serviço simulado semeado com este quadro, com a primeira leitura já feita. */
export async function renderServiceBoard(
  seed: BoardSeed,
): Promise<ServiceBoardHook> {
  const { service, store } = setupStore(seed);
  const onRefused = vi.fn<RefusalNotice>();
  const hook = renderHook(() => useBoard({ store, onRefused }));
  await settle();
  return { hook, service, onRefused };
}
