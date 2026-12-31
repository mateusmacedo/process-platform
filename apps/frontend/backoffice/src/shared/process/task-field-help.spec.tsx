import { fireEvent, render, screen, within } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { failed, kindOfStatus } from '@/shared/api/api-result';
import type { AssistanceApi } from '@/shared/api/assistance-api';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import {
  assistanceErrorMessage,
  suggestionFailureMessage,
} from '@/shared/api/assistance-errors';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';
import type { TaskData } from '@/shared/api/task-contract';
import { PHASE_LABELS } from '@/shared/hooks/suggestion-tracking';

import { testSession } from './process-providers-test-kit';
import { TaskDecisionDialog } from './task-decision-dialog';

const TASK = fakeTask({
  taskId: 'run-1.a-1',
  stepName: 'Justificar compra',
  fields: [
    { id: 'f-1', label: 'Motivo', type: 'long-text', required: false },
    { id: 'f-2', label: 'Item', type: 'text', required: false },
    { id: 'f-3', label: 'Valor', type: 'number', required: false },
  ],
});

const PERMISSIONS = ['tasks:read', 'tasks:complete'];
const ASK = 'Ajudar a preencher: Motivo';
const GENERATE = 'Gerar sugestão';
const INSERT = 'Inserir no formulário';
const SUGGESTED = 'Comprar notebook para a nova analista.';
const EXCERPT = 'A nova analista começa na segunda e não tem máquina.';
const SLOW = { timeout: 3000 };

interface Answer {
  readonly value: string;
  readonly limitations?: readonly string[];
  readonly failure?: string;
  readonly expired?: boolean;
}

/** O `assistance` em memória que já responde o pedido de preenchimento. */
function answeringAssistance(answer: Answer | null) {
  const fake = createFakeAssistanceApi();
  fake.enable('w-1');
  const requestSuggestion = vi.fn<AssistanceApi['requestSuggestion']>(
    async (creation) => {
      const result = await fake.requestSuggestion(creation);
      if (!result.ok || answer === null) {
        return result;
      }
      const { id } = result.value;
      if (answer.failure !== undefined) {
        fake.finish(id, { status: 'failed', failure: answer.failure });
        return result;
      }
      if (answer.expired) {
        fake.finish(id, { status: 'expired' });
        return result;
      }
      fake.addPart(id, {
        kind: 'understanding',
        understanding: 'O motivo está no cartão.',
        sourceExcerpt: EXCERPT,
      });
      fake.addPart(id, {
        kind: 'explanation',
        explained: true,
        content: {
          operations: [],
          openQuestions: [],
          examples: [],
          explanation: {
            text: '',
            references: [],
            limitations: answer.limitations ?? [],
            fieldSuggestion: { fieldId: 'f-1', value: answer.value },
          },
        },
      });
      fake.finish(id, { status: 'ready' });
      return result;
    },
  );
  const resolveSuggestion = vi.fn(fake.resolveSuggestion);
  const readSettings = vi.fn(fake.readSettings);
  return {
    fake,
    requestSuggestion,
    resolveSuggestion,
    readSettings,
    api: { ...fake, requestSuggestion, resolveSuggestion, readSettings },
  };
}

interface Setup {
  readonly answer?: Answer | null;
  readonly task?: TaskData;
  readonly permissions?: readonly string[];
}

function open(setup: Setup = {}) {
  const task = setup.task ?? TASK;
  const tasks = fakeTaskApi([task]);
  const assistance = answeringAssistance(
    setup.answer === undefined ? { value: SUGGESTED } : setup.answer,
  );
  const api = { tasks, assistance: assistance.api } as unknown as PanelApi;
  render(
    <SessionProvider
      value={testSession('w-1', setup.permissions ?? PERMISSIONS)}
    >
      <PanelApiProvider value={api}>
        <TaskDecisionDialog
          task={task}
          workspaceId="w-1"
          onClose={vi.fn()}
          onDecided={vi.fn()}
        />
      </PanelApiProvider>
    </SessionProvider>,
  );
  return { tasks, ...assistance };
}

function field(label: string): HTMLTextAreaElement {
  return screen.getByLabelText(label) as HTMLTextAreaElement;
}

async function press(name: string): Promise<void> {
  fireEvent.click(await screen.findByRole('button', { name }, SLOW));
}

async function ask(instruction = ''): Promise<void> {
  await press(ASK);
  if (instruction !== '') {
    fireEvent.change(screen.getByLabelText('Instrução (opcional)'), {
      target: { value: instruction },
    });
  }
  await press(GENERATE);
}

function button(name: string): HTMLElement | null {
  return screen.queryByRole('button', { name });
}

function dialogText(): string {
  return screen.getByRole('dialog').textContent ?? '';
}

describe('ajuda para preencher: quando aparece', () => {
  it('com a chave ligada, oferece a ajuda nos campos de texto e só neles', async () => {
    open();

    await screen.findByRole('button', { name: ASK });

    expect(button('Ajudar a preencher: Item')).not.toBeNull();
    expect(button('Ajudar a preencher: Valor')).toBeNull();
  });

  it('com a chave desligada, não oferece a ajuda', async () => {
    const tasks = fakeTaskApi([TASK]);
    const fake = createFakeAssistanceApi();
    const readSettings = vi.fn(fake.readSettings);
    const assistance = { ...fake, readSettings };
    render(
      <SessionProvider value={testSession('w-1', PERMISSIONS)}>
        <PanelApiProvider value={{ tasks, assistance } as unknown as PanelApi}>
          <TaskDecisionDialog
            task={TASK}
            workspaceId="w-1"
            onClose={vi.fn()}
            onDecided={vi.fn()}
          />
        </PanelApiProvider>
      </SessionProvider>,
    );

    await vi.waitFor(() => expect(readSettings).toHaveBeenCalled());

    expect(button(ASK)).toBeNull();
  });

  it.each(['tasks:read', 'tasks:complete'])(
    'só com %s, não oferece a ajuda nem lê a chave',
    async (only) => {
      const screenApi = open({ permissions: [only] });

      await screen.findByRole('dialog');

      expect(button(ASK)).toBeNull();
      expect(screenApi.readSettings).not.toHaveBeenCalled();
    },
  );
});

describe('ajuda para preencher: pedido', () => {
  it('pede pelo campo da tarefa, sem processo e sem mandar contexto', async () => {
    const api = open();

    await ask('Seja breve.');

    await vi.waitFor(() => expect(api.requestSuggestion).toHaveBeenCalled());
    const sent = api.requestSuggestion.mock.calls[0]?.[0].request;
    expect(sent).toMatchObject({
      intent: 'fillField',
      target: { taskId: 'run-1.a-1', fieldId: 'f-1' },
      text: 'Seja breve.',
    });
    expect(sent?.base.processId).toBeUndefined();
  });

  it('enquanto gera, diz a etapa e não oferece inserir', async () => {
    open({ answer: null });

    await ask();

    await vi.waitFor(() => expect(dialogText()).toContain(PHASE_LABELS.queued));
    expect(button(INSERT)).toBeNull();
  });

  it('pronta, mostra o trecho usado e só preenche com o clique, sem enviar a tarefa', async () => {
    const api = open();

    await ask();

    await screen.findByRole('button', { name: INSERT }, SLOW);
    expect(dialogText()).toContain(EXCERPT);
    expect(dialogText()).toContain(SUGGESTED);
    expect(field('Motivo').value).toBe('');

    await press(INSERT);

    await vi.waitFor(() => expect(field('Motivo').value).toBe(SUGGESTED));
    expect(api.tasks.decisions).toHaveLength(0);
    await vi.waitFor(() =>
      expect(api.resolveSuggestion.mock.calls[0]?.[0].body).toEqual({
        resolution: 'applied',
      }),
    );
  });

  it('não oferece inserir antes da última parte revelada', async () => {
    open();

    await ask();

    await vi.waitFor(() => expect(dialogText()).toContain(EXCERPT), SLOW);
    expect(button(INSERT)).toBeNull();
    await screen.findByRole('button', { name: INSERT }, SLOW);
  });

  it('com texto no campo, mostra o atual e o novo e pede confirmação', async () => {
    open();
    await screen.findByRole('button', { name: ASK });
    fireEvent.change(field('Motivo'), {
      target: { value: 'Rascunho anterior.' },
    });
    await ask();

    await press(INSERT);

    const confirm = await screen.findByRole('button', {
      name: 'Substituir o texto',
    });
    const comparison = screen.getByRole('group', {
      name: 'Substituir o texto do campo',
    });
    expect(comparison.textContent).toContain('Rascunho anterior.');
    expect(comparison.textContent).toContain(SUGGESTED);
    expect(field('Motivo').value).toBe('Rascunho anterior.');

    fireEvent.click(confirm);

    await vi.waitFor(() => expect(field('Motivo').value).toBe(SUGGESTED));
  });

  it('descartar registra o desfecho e não toca no campo', async () => {
    const api = open();
    await ask();

    await press('Descartar sugestão');

    await vi.waitFor(() =>
      expect(api.resolveSuggestion.mock.calls[0]?.[0].body).toEqual({
        resolution: 'discarded',
      }),
    );
    expect(button(INSERT)).toBeNull();
    expect(field('Motivo').value).toBe('');
  });
});

describe('ajuda para preencher: sem resposta utilizável', () => {
  it('sem base nas fontes, mostra a limitação e não oferece inserir', async () => {
    const limitation = 'As fontes não dizem o motivo da compra.';
    open({ answer: { value: '', limitations: [limitation] } });

    await ask();

    await vi.waitFor(() => expect(dialogText()).toContain(limitation), SLOW);
    expect(button(INSERT)).toBeNull();
    expect(field('Motivo').value).toBe('');
  });

  it.each([
    'provider_unavailable',
    'provider_limited',
    'spend_limit_reached',
    'provider_error',
  ])('na falha %s, diz o motivo e deixa o campo livre', async (failure) => {
    open({ answer: { value: '', failure } });

    await ask();

    await vi.waitFor(
      () => expect(dialogText()).toContain(suggestionFailureMessage(failure)),
      SLOW,
    );
    expect(button(INSERT)).toBeNull();
    expect(field('Motivo').disabled).toBe(false);
  });

  it('obsoleta, diz que venceu e não oferece inserir', async () => {
    open({ answer: { value: '', expired: true } });

    await ask();

    await vi.waitFor(
      () => expect(dialogText()).toContain(PHASE_LABELS.expired),
      SLOW,
    );
    expect(button(INSERT)).toBeNull();
  });

  it.each([
    ['too_many_suggestions', 409],
    ['spend_limit_reached', 409],
    ['assistance_unavailable', 503],
  ])(
    'na recusa %s do pedido, mostra o texto da recusa',
    async (code, status) => {
      const api = open();
      const error = {
        kind: kindOfStatus(status),
        status,
        problem: { type: code, title: code, status },
      };
      const refusal = failed(error);
      api.requestSuggestion.mockResolvedValue(refusal);

      await ask();

      await vi.waitFor(() =>
        expect(dialogText()).toContain(assistanceErrorMessage(refusal.error)),
      );
      expect(
        within(screen.getByRole('dialog')).queryByRole('button', {
          name: INSERT,
        }),
      ).toBeNull();
    },
  );
});
