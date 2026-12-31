import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';

import { failed, kindOfStatus } from '@/shared/api/api-result';
import type { AssistanceApi } from '@/shared/api/assistance-api';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { panelApiOf } from '@/shared/process/process-providers-test-kit';

import type { ProcessDocument } from '../model/document';
import type { ProcessEditorState } from '../use-process-editor';
import type { DescriptionSession, ServerDraft } from './description-session';
import type { ProposalBaseline } from './model/stale-proposal';
import { useApplyProposal } from './use-apply-proposal';

const PROPOSED: ProcessDocument = {
  version: 2,
  lanes: [],
  graph: { nodes: [], edges: [] },
};

const BASELINE: ProposalBaseline = {
  revisionNumber: 3,
  editorChange: 0,
  levelPath: [],
};

const DRAFT: ServerDraft = {
  revisionNumber: 3,
  text: JSON.stringify(PROPOSED),
};

const TALLY = { errors: 0, warnings: 1 };

interface Setup {
  readonly drafts?: readonly (ServerDraft | null)[];
  readonly tally?: typeof TALLY | null;
  readonly phase?: string;
  readonly suggestionId?: string | null;
  readonly baseline?: ProposalBaseline | null;
  readonly current?: ProposalBaseline;
  readonly partial?: boolean;
}

/** O espaço ligado e a sugestão `s-1` pronta, como estão quando a pessoa clica em aplicar. */
async function readyAssistance() {
  const assistance = createFakeAssistanceApi();
  assistance.enable('w-1');
  await assistance.requestSuggestion({
    workspaceId: 'w-1',
    request: {
      intent: 'describeProcess',
      text: 'Triar o pedido',
      answers: [],
      base: {
        processId: 'p-1',
        draftRevision: 3,
        editorChange: 0,
        levelPath: [],
      },
    },
    idempotencyKey: 'k-request',
  });
  assistance.finish('s-1', { status: 'ready' });
  return assistance;
}

/** As leituras do rascunho saem na ordem dada, e a última se repete. */
function draftReader(drafts: readonly (ServerDraft | null)[]) {
  let read = 0;
  return vi.fn(async () => {
    const draft = drafts[Math.min(read, drafts.length - 1)] ?? null;
    read += 1;
    return draft;
  });
}

async function mount(setup: Setup = {}) {
  const assistance = await readyAssistance();
  const resolveSuggestion = vi.fn(assistance.resolveSuggestion);
  const readSuggestion = vi.fn<AssistanceApi['readSuggestion']>(
    assistance.readSuggestion,
  );
  const value = {
    ...panelApiOf(fakeProcessApi([])),
    assistance: { ...assistance, resolveSuggestion, readSuggestion },
  };
  const session = {
    workspaceId: 'w-1',
    readServerDraft: draftReader(setup.drafts ?? [DRAFT]),
    validate: vi.fn(async () =>
      setup.tally === undefined ? TALLY : setup.tally,
    ),
  };
  const changeDocument = vi.fn();
  const onObsolete = vi.fn();
  const onDisabled = vi.fn();
  const onApplied = vi.fn();
  const params = {
    session: session as unknown as DescriptionSession,
    editor: { changeDocument } as unknown as ProcessEditorState,
    phase: setup.phase ?? 'ready',
    suggestionId: setup.suggestionId === undefined ? 's-1' : setup.suggestionId,
    baseline: setup.baseline === undefined ? BASELINE : setup.baseline,
    latest: { current: setup.current ?? BASELINE },
    proposed: PROPOSED,
    partial: setup.partial ?? false,
    onObsolete,
    onDisabled,
    onApplied,
  };
  const wrapper = ({ children }: { readonly children: ReactNode }) => (
    <PanelApiProvider value={value}>{children}</PanelApiProvider>
  );
  const { result } = renderHook(() => useApplyProposal(params), { wrapper });
  await act(async () => undefined);
  const apply = () => act(() => result.current.apply());
  return {
    result,
    apply,
    session,
    changeDocument,
    onObsolete,
    onDisabled,
    onApplied,
    resolveSuggestion,
    assistance,
    readSuggestion,
  };
}

describe('useApplyProposal: conferência ao ficar pronta', () => {
  it('libera o aplicar depois de ler o rascunho', async () => {
    const { result } = await mount();

    expect(result.current.checked).toBe(true);
    expect(result.current.lost).toBe(false);
  });

  it('não confere antes de a proposta ficar pronta', async () => {
    const { result, session } = await mount({ phase: 'assembling' });

    expect(session.readServerDraft).not.toHaveBeenCalled();
    expect(result.current.checked).toBe(false);
  });

  it('avisa quando o rascunho não responde', async () => {
    const { result } = await mount({ drafts: [null] });

    expect(result.current.problem).toBe(
      'Não foi possível conferir o rascunho no servidor.',
    );
    expect(result.current.checked).toBe(false);
  });

  it('descarta quando o rascunho mudou no servidor', async () => {
    const changed = { ...DRAFT, revisionNumber: 4 };

    const { result, onObsolete } = await mount({ drafts: [changed] });

    expect(onObsolete).toHaveBeenCalledTimes(1);
    expect(result.current.checked).toBe(false);
  });

  it('volta ao começo no reset', async () => {
    const { result } = await mount();

    act(() => result.current.reset());

    expect(result.current.checked).toBe(false);
  });
});

describe('useApplyProposal: aplicar', () => {
  it('aplica e registra o desfecho com as contagens', async () => {
    const screen = await mount();

    await screen.apply();

    expect(screen.changeDocument).toHaveBeenCalledTimes(1);
    expect(screen.onApplied).toHaveBeenCalledTimes(1);
    expect(screen.resolveSuggestion.mock.calls[0]?.[0].body).toEqual({
      resolution: 'applied',
      validation: TALLY,
    });
  });

  it('registra como parcial quando algo foi desmarcado, e uma vez só', async () => {
    const screen = await mount({ partial: true });

    await screen.apply();
    act(() => screen.result.current.resolve({ resolution: 'discarded' }));

    expect(screen.resolveSuggestion).toHaveBeenCalledTimes(1);
    expect(screen.resolveSuggestion.mock.calls[0]?.[0].body).toMatchObject({
      resolution: 'partial',
    });
  });

  it('não registra desfecho sem pedido', async () => {
    const screen = await mount({ suggestionId: null });

    act(() => screen.result.current.resolve({ resolution: 'discarded' }));

    expect(screen.resolveSuggestion).not.toHaveBeenCalled();
  });

  it.each<[string, Setup]>([
    ['o rascunho não responde', { drafts: [DRAFT, null] }],
    ['o pedido não tem base', { baseline: null, phase: 'assembling' }],
  ])('não aplica quando %s', async (_name, setup) => {
    const screen = await mount(setup);

    await screen.apply();

    expect(screen.result.current.problem).toBe(
      'Não foi possível conferir o rascunho no servidor.',
    );
    expect(screen.result.current.applying).toBe(false);
    expect(screen.changeDocument).not.toHaveBeenCalled();
    expect(screen.session.validate).not.toHaveBeenCalled();
  });

  it('descarta sem aplicar quando o rascunho mudou depois da conferência', async () => {
    const changed = { ...DRAFT, revisionNumber: 4 };
    const screen = await mount({ drafts: [DRAFT, changed] });

    await screen.apply();

    expect(screen.onObsolete).toHaveBeenCalledTimes(1);
    expect(screen.result.current.applying).toBe(false);
    expect(screen.changeDocument).not.toHaveBeenCalled();
    expect(screen.session.validate).not.toHaveBeenCalled();
  });

  it('não aplica quando a validação não responde', async () => {
    const screen = await mount({ tally: null });

    await screen.apply();

    expect(screen.result.current.problem).toBe(
      'A validação não respondeu. Tente aplicar de novo.',
    );
    expect(screen.result.current.applying).toBe(false);
    expect(screen.changeDocument).not.toHaveBeenCalled();
    expect(screen.resolveSuggestion).not.toHaveBeenCalled();
  });

  it('descarta sem aplicar quando o editor mudou durante a validação', async () => {
    const screen = await mount({
      current: { ...BASELINE, editorChange: 1 },
    });

    await screen.apply();

    expect(screen.onObsolete).toHaveBeenCalledTimes(1);
    expect(screen.result.current.applying).toBe(false);
    expect(screen.changeDocument).not.toHaveBeenCalled();
  });
});

describe('useApplyProposal: assistência desligada com a proposta na tela', () => {
  it('não aplica depois de desligar e encerra o pedido', async () => {
    const screen = await mount();
    const off = failed({
      kind: kindOfStatus(409),
      status: 409,
      problem: {
        type: 'assistance_disabled',
        title: 'assistance_disabled',
        status: 409,
      },
    });
    await screen.assistance.changeSettings({
      workspaceId: 'w-1',
      enabled: false,
      provider: 'anthropic',
      revision: 1,
      idempotencyKey: 'k-off',
    });
    screen.readSuggestion.mockResolvedValue(off);

    await screen.apply();

    expect(screen.changeDocument).not.toHaveBeenCalled();
    expect(screen.onApplied).not.toHaveBeenCalled();
    expect(screen.resolveSuggestion).not.toHaveBeenCalled();
    expect(screen.result.current.applying).toBe(false);
    expect(screen.onDisabled).toHaveBeenCalledExactlyOnceWith(off.error);
    expect(screen.result.current.problem).toBe('');
  });

  it('não aplica a sugestão que o serviço deu por vencida', async () => {
    const screen = await mount();
    screen.assistance.finish('s-1', { status: 'expired' });

    await screen.apply();

    expect(screen.changeDocument).not.toHaveBeenCalled();
    expect(screen.onApplied).not.toHaveBeenCalled();
    expect(screen.result.current.applying).toBe(false);
  });
});
