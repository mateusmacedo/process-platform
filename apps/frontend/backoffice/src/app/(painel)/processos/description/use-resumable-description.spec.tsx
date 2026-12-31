import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';

import { SessionProvider } from '@/core/session/session-context';
import { type ApiResult, failed, succeeded } from '@/shared/api/api-result';
import type { AssistanceApi } from '@/shared/api/assistance-api';
import type {
  SuggestionData,
  SuggestionStatus,
} from '@/shared/api/assistance-contract';
import { testSession } from '@/shared/process/process-providers-test-kit';

import {
  type GuardedRequest,
  readRequestGuard,
  writeRequestGuard,
} from './request-guard';
import { useResumableDescription } from './use-resumable-description';

const OWNER = { workspaceId: 'w-1', processId: 'proc-1', personId: 'p-ana' };

const GUARD: GuardedRequest = {
  idempotencyKey: 'chave',
  processId: 'proc-1',
  draftRevision: 3,
  levelPath: [],
  unsaved: false,
  suggestionId: 's-1',
};

function answered(status: SuggestionStatus): ApiResult<SuggestionData> {
  return succeeded({
    id: 's-1',
    status,
    partial: false,
    testAnswer: true,
    parts: [],
  });
}

function wrapper({ children }: { readonly children: ReactNode }) {
  const session = testSession('w-1');
  const user = { displayName: 'Ana', personId: 'p-ana' };
  return (
    <SessionProvider value={{ ...session, user }}>{children}</SessionProvider>
  );
}

interface Opening {
  readonly answer?: Promise<ApiResult<SuggestionData>>;
  readonly guard?: GuardedRequest;
  readonly workspaceId?: string;
  readonly processId?: string;
}

async function open(opening: Opening) {
  writeRequestGuard({ owner: OWNER, request: opening.guard ?? GUARD });
  const readSuggestion = vi.fn(
    () => opening.answer ?? Promise.resolve(answered('pending')),
  );
  const api = { readSuggestion } as unknown as AssistanceApi;
  const params = {
    api,
    workspaceId: 'workspaceId' in opening ? opening.workspaceId : 'w-1',
    processId: 'processId' in opening ? opening.processId : 'proc-1',
  };
  const hook = renderHook(() => useResumableDescription(params), { wrapper });
  await act(async () => undefined);
  return { ...hook, readSuggestion };
}

afterEach(() => {
  window.sessionStorage.clear();
});

describe('useResumableDescription', () => {
  it.each<SuggestionStatus>(['pending', 'ready'])(
    'volta o pedido que o serviço diz %s, e a pessoa o encerra',
    async (status) => {
      const { result } = await open({
        answer: Promise.resolve(answered(status)),
      });
      const resumed = result.current.request;
      act(() => result.current.dismiss());

      expect(resumed).toEqual(GUARD);
      expect(result.current.request).toBeNull();
      expect(readRequestGuard(OWNER)).toEqual(GUARD);
    },
  );

  it.each<SuggestionStatus>(['cancelled', 'failed', 'expired'])(
    'não volta o pedido %s e apaga a guarda',
    async (status) => {
      const { result } = await open({
        answer: Promise.resolve(answered(status)),
      });

      expect(result.current.request).toBeNull();
      expect(readRequestGuard(OWNER)).toBeNull();
    },
  );

  it('apaga a guarda do pedido que não existe mais', async () => {
    const answer = Promise.resolve(failed({ kind: 'not-found', status: 404 }));

    const { result } = await open({ answer });

    expect(result.current.request).toBeNull();
    expect(readRequestGuard(OWNER)).toBeNull();
  });

  it('apaga a guarda do pedido que o desligar da operação invalidou', async () => {
    const problem = { type: 'assistance_disabled', title: 'x', status: 409 };
    const answer = Promise.resolve(
      failed({ kind: 'conflict', status: 409, problem }),
    );

    const { result } = await open({ answer });

    expect(result.current.request).toBeNull();
    expect(readRequestGuard(OWNER)).toBeNull();
  });

  it.each(['network', 'server'] as const)(
    'volta o pedido quando a leitura falha por %s e mantém a guarda',
    async (kind) => {
      const { result } = await open({
        answer: Promise.resolve(failed({ kind })),
      });

      expect(result.current.request).toEqual(GUARD);
      expect(readRequestGuard(OWNER)).toEqual(GUARD);
    },
  );

  it('não lê nem volta a guarda sem id, e a apaga', async () => {
    const { suggestionId: _none, ...withoutId } = GUARD;

    const { result, readSuggestion } = await open({ guard: withoutId });

    expect(result.current.request).toBeNull();
    expect(readSuggestion).not.toHaveBeenCalled();
    expect(readRequestGuard(OWNER)).toBeNull();
  });

  it.each([
    ['o espaço', { workspaceId: undefined }],
    ['o processo', { processId: undefined }],
  ])('não faz nada enquanto a tela não tem %s', async (_name, missing) => {
    const { readSuggestion } = await open(missing);

    expect(readSuggestion).not.toHaveBeenCalled();
    expect(readRequestGuard(OWNER)).toEqual(GUARD);
  });

  it('ignora a resposta que chega depois de a tela sair', async () => {
    let respond: (result: ApiResult<SuggestionData>) => void = () => undefined;
    const answer = new Promise<ApiResult<SuggestionData>>((resolve) => {
      respond = resolve;
    });
    const { unmount } = await open({ answer });

    unmount();
    await act(async () => respond(answered('expired')));

    expect(readRequestGuard(OWNER)).toEqual(GUARD);
  });
});
