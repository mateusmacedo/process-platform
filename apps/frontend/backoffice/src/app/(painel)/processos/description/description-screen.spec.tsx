import { act, fireEvent, within } from '@testing-library/react';
import { failed, kindOfStatus, succeeded } from '@/shared/api/api-result';
import type { SuggestionQuestion } from '@/shared/api/assistance-contract';
import { assistanceErrorMessage } from '@/shared/api/assistance-errors';
import { activateReporter } from '@/shared/api/client-events';
import {
  type FakeProcessApi,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import { defaultWorkspaceReader } from '@/shared/process/workspace-directory';

import type { ProcessDocument } from '../model/document';
import { mockReactFlow } from '../react-flow-test-setup';
import { twoProcesses } from '../workspace-test-kit';
import {
  APPLY,
  ask,
  body,
  button,
  canvasText,
  createdId,
  createForDescription,
  describing,
  finish,
  inPreview,
  openWorkspace,
  PACE_MS,
  pass,
  press,
  pressNow,
  preview,
  previewReady,
  resolutionsOf,
  reveal,
  type Screen,
  savedDraft,
  saves,
  send,
  step,
  TEXT,
  until,
} from './description-test-kit';

mockReactFlow();

afterEach(() => {
  vi.useRealTimers();
  window.history.replaceState(null, '', '/');
});

function never(): never {
  throw new Error('a recusa não pode ser um sucesso');
}

describe('Descrever processo: entrada', () => {
  it('só oferece a opção com a chave ligada e processes:create', async () => {
    const enabled = await openWorkspace();
    expect(
      await enabled.scope.findByRole('button', { name: 'Descrever processo' }),
    ).toBeTruthy();
    enabled.view.unmount();

    for (const setup of [
      { enabled: false },
      { permissions: ['processes:read', 'processes:update'] },
    ]) {
      const screen = await openWorkspace(setup);
      await act(async () => undefined);
      expect(
        screen.scope.queryByRole('button', { name: 'Descrever processo' }),
      ).toBeNull();
      screen.view.unmount();
    }
  });

  it('cria um rascunho vazio e pede sem mandar o desenho', async () => {
    const screen = await describing();

    expect(
      screen.processes.draftOf(createdId(screen.processes))?.document,
    ).toMatchObject({
      version: 2,
      lanes: [],
      graph: { nodes: [], edges: [] },
    });
    const [sent] = screen.assistance.requestSuggestion.mock.calls[0] ?? [];
    expect(sent?.request).toMatchObject({
      intent: 'describeProcess',
      text: TEXT,
      answers: [],
      base: { processId: createdId(screen.processes), levelPath: [] },
    });
    expect(sent?.request.document).toBeUndefined();
  });

  it('manda o desenho quando há edição não salva', async () => {
    const screen = await openWorkspace();
    await createForDescription(screen);
    await pressNow('Inserir Anotação');

    await ask();

    const [sent] = screen.assistance.requestSuggestion.mock.calls[0] ?? [];
    expect(JSON.stringify(sent?.request.document)).toContain('annotation');
  });
});

describe('Descrever processo: montagem', () => {
  it('revela uma parte a cada 250 ms, sem mover o foco nem gravar', async () => {
    const screen = await describing();
    const pause = await until(() =>
      body().getByRole('button', { name: /pausar/i }),
    );
    pause.focus();
    send(screen, [
      [step('n2', 'human-task', 'Informar pedido'), 'informa o valor'],
      [step('n3', 'approval', 'Aprovação Diretoria'), 'valor alto'],
    ]);

    await until(() => preview().getByText('Informar pedido'));

    expect(inPreview('Aprovação Diretoria')).toBe(false);
    await pass(PACE_MS);
    expect(inPreview('Aprovação Diretoria')).toBe(true);
    expect(preview().getByText(/montando/i)).toBeTruthy();
    expect(
      body()
        .getAllByRole('status')
        .map((region) => region.textContent)
        .join(' '),
    ).toContain('Aprovação Diretoria adicionada');
    expect(document.activeElement).toBe(pause);
    expect(saves(screen.processes)).toEqual([]);

    finish(screen);
    await pass(5000);
    expect(preview().queryByText(/montando/i)).toBeNull();
  });

  it('pausar congela só a exibição', async () => {
    const screen = await describing();
    await press(/pausar/i);
    const reads = screen.assistance.readSuggestion.mock.calls.length;
    send(screen);

    await pass(5000);

    expect(inPreview('Aprovação Diretoria')).toBeFalsy();
    expect(screen.assistance.readSuggestion.mock.calls.length).toBeGreaterThan(
      reads,
    );
    await press(/retomar|^continuar$/i);
    await reveal();
    expect(inPreview('Aprovação Diretoria')).toBe(true);
  });

  it('parar oferece ficar com o que existe', async () => {
    const screen = await describing();
    send(screen);
    await until(() => preview().getByText('Informar pedido'));

    const offer = /ficar com o que existe/i;
    const offeredBefore = body().queryAllByText(offer).length;
    await press(/parar/i);
    expect(offeredBefore + body().queryAllByText(offer).length).toBeGreaterThan(
      0,
    );
    const keep = body().queryByRole('button', { name: offer });
    if (keep) {
      await act(async () => {
        fireEvent.click(keep);
      });
    }
    await reveal();

    expect(screen.assistance.stopSuggestion).toHaveBeenCalledTimes(1);
    expect(inPreview('Aprovação Diretoria')).toBe(true);
    expect(button(APPLY).disabled).toBe(false);
  });

  it('cancelar descarta a montagem sem gravar', async () => {
    const screen = await describing();
    send(screen);
    await until(() => preview().getByText('Informar pedido'));

    await press(/^cancelar/i);
    await pass(5000);

    expect(body().queryByRole('region', { name: /proposta/i })).toBeNull();
    expect(saves(screen.processes)).toEqual([]);
  });

  it('mostra o trecho de cada bloco e pergunta pelo que não tem', async () => {
    await previewReady();

    expect(preview().getByText(/informa o valor/)).toBeTruthy();
    expect(
      body().getAllByText(/Isto não está na descrição\. Manter\?/),
    ).toHaveLength(1);
    expect(
      body().getAllByText(
        /Estes blocos fecham o fluxo e não vêm do texto\. Manter\?/,
      ),
    ).toHaveLength(1);
    expect(preview().getAllByText(/respons[áa]vel/i).length).toBeGreaterThan(0);
  });

  it('pergunta uma por vez e manda as respostas num pedido novo', async () => {
    const screen = await describing();
    const questions: readonly SuggestionQuestion[] = [
      {
        question: 'Que valor exige aprovação da Diretoria?',
        options: ['mil', 'acima de mil'],
        nodeId: '',
      },
      {
        question: 'O que acontece quando a Diretoria recusa?',
        options: ['Encerrar'],
        nodeId: '',
      },
    ];
    for (const question of questions) {
      screen.fake.addPart('s-1', {
        kind: 'question',
        content: { operations: [], openQuestions: [question] },
      });
    }
    finish(screen);
    await pass(5000);
    await until(() => body().getByText('1 de 2'));
    expect(body().queryByText(questions[1]?.question as string)).toBeNull();

    await press('mil');
    await until(() => body().getByText('2 de 2'));
    await press('Encerrar');
    await pass(5000);

    const [first, second] = screen.assistance.requestSuggestion.mock.calls.map(
      ([sent]) => sent,
    );
    expect(second?.request.text).toBe(TEXT);
    expect(second?.request.answers).toEqual([
      { question: questions[0]?.question, answer: 'mil' },
      { question: questions[1]?.question, answer: 'Encerrar' },
    ]);
    expect(second?.idempotencyKey).not.toBe(first?.idempotencyKey);
    expect(resolutionsOf(screen)).toEqual([]);
  });
});

describe('Descrever processo: falhas', () => {
  it('mantém o motivo da falha quando a pessoa segue editando à mão', async () => {
    const screen = await describing();
    screen.fake.finish('s-1', { status: 'failed', failure: 'timed_out' });
    await pass(5000);
    await until(() => body().getByText('A resposta demorou mais que o prazo.'));

    await press('Inserir Anotação');
    await pass(1000);

    expect(
      body().getByText('A resposta demorou mais que o prazo.'),
    ).toBeTruthy();
    expect(body().queryByText(new RegExp(OBSOLETE))).toBeNull();
    expect(resolutionsOf(screen)).toEqual([]);
  });

  it('mostra o motivo, tenta de novo com chave nova ou segue à mão', async () => {
    const screen = await describing();
    screen.fake.finish('s-1', { status: 'failed', failure: 'timed_out' });
    await pass(5000);
    await until(() => body().getByText('A resposta demorou mais que o prazo.'));

    await press('Tentar de novo');
    screen.fake.finish('s-2', { status: 'failed', failure: 'timed_out' });
    await pass(5000);
    await press('Continuar à mão');

    const keys = screen.assistance.requestSuggestion.mock.calls.map(
      ([sent]) => sent.idempotencyKey,
    );
    expect(new Set(keys).size).toBe(2);
    expect(body().queryByRole('region', { name: /proposta/i })).toBeNull();
    expect(saves(screen.processes)).toEqual([]);
  });

  it('diz que o fornecedor está fora do ar, sem proposta nem gravação', async () => {
    const screen = await describing();
    const drawing = canvasText();

    screen.fake.finish('s-1', {
      status: 'failed',
      failure: 'provider_unavailable',
    });
    await pass(5000);

    await until(() =>
      body().getByText('O fornecedor do modelo está fora do ar.'),
    );
    expect(button('Tentar de novo').disabled).toBe(false);
    expect(button('Continuar à mão').disabled).toBe(false);
    expect(body().queryByRole('region', { name: /proposta/i })).toBeNull();
    expect(canvasText()).toBe(drawing);
    expect(saves(screen.processes)).toEqual([]);
    expect(screen.assistance.requestSuggestion).toHaveBeenCalledTimes(1);
  });

  it('mostra o limite atingido sem repetir sozinho', async () => {
    const screen = await openWorkspace();
    await createForDescription(screen);
    const refusal = failed({
      kind: kindOfStatus(429),
      status: 429,
      problem: {
        type: 'too_many_suggestions',
        title: 'too_many_suggestions',
        status: 429,
      },
    });
    screen.assistance.requestSuggestion.mockResolvedValue(refusal);

    await ask();
    await pass(60_000);

    expect(
      body().getByText(
        assistanceErrorMessage(refusal.ok ? never() : refusal.error),
      ),
    ).toBeTruthy();
    expect(screen.assistance.requestSuggestion).toHaveBeenCalledTimes(1);
  });
});

async function apply() {
  await press(APPLY);
  await until(() => expect(button('Desfazer').disabled).toBe(false));
}

function savedCandidates(screen: Screen, label: string) {
  const { graph } = JSON.parse(savedDraft(screen.processes)) as ProcessDocument;
  const saved = graph.nodes.find((node) => node.data.label === label);
  return saved?.data.candidates;
}

describe('Descrever processo: aplicar', () => {
  it('aplica num passo, que se desfaz e refaz, sem gravar', async () => {
    const screen = await previewReady();

    await apply();
    const applied = canvasText();

    expect(applied).toContain('Aprovação Diretoria');
    expect(saves(screen.processes)).toEqual([]);
    await press('Desfazer');
    expect(canvasText()).not.toContain('Informar pedido');
    expect(button('Desfazer').disabled).toBe(true);
    await press('Refazer');
    expect(canvasText()).toBe(applied);
  });

  it('registra o desfecho com as contagens da validação', async () => {
    const screen = await previewReady();

    await apply();
    await pass(1000);

    expect(resolutionsOf(screen)).toEqual([
      {
        resolution: 'applied',
        validation: {
          errors: expect.any(Number),
          warnings: expect.any(Number),
        },
      },
    ]);
  });

  it('aplica em parte sem o bloco desmarcado', async () => {
    const screen = await previewReady();

    fireEvent.click(
      body().getByRole('checkbox', { name: /Aprovação Diretoria/ }),
    );
    await apply();
    await press('Salvar rascunho');
    await pass(1000);

    expect(savedDraft(screen.processes)).toContain('Informar pedido');
    expect(savedDraft(screen.processes)).not.toContain('Aprovação Diretoria');
    expect(resolutionsOf(screen)[0]?.resolution).toBe('partial');
  });

  it('grava o pendente com a lista vazia, que sobrevive a reabrir', async () => {
    const screen = await previewReady();
    await apply();
    await press('Salvar rascunho');
    await pass(1000);
    expect(savedDraft(screen.processes)).toContain('"candidates":[]');
    expect(savedDraft(screen.processes)).not.toContain('"assignee"');
    screen.view.unmount();
    vi.useRealTimers();

    const reopened = await openWorkspace({
      processes: screen.processes,
      lastActive: createdId(screen.processes),
    });
    await pressNow('Inserir Anotação', reopened.scope);
    await act(async () => {
      fireEvent.click(
        reopened.scope.getByRole('button', { name: 'Salvar rascunho' }),
      );
    });

    expect(savedDraft(screen.processes)).toContain('"candidates":[]');
  });

  it('grava como candidato o responsável escolhido na prévia', async () => {
    const reader = vi
      .spyOn(defaultWorkspaceReader, 'workspace')
      .mockResolvedValue(
        succeeded({
          roles: [{ id: 'r-1', name: 'Diretoria' }],
          members: [{ personId: 'p-1', name: 'Bruno' }],
        }),
      );
    try {
      const screen = await previewReady();
      const field = await until(() =>
        body().getByRole('combobox', {
          name: 'Responsável de Aprovação Diretoria',
        }),
      );
      await until(() => within(field).getByRole('option', { name: 'Bruno' }));

      await act(async () => {
        fireEvent.change(field, { target: { value: 'person:p-1' } });
      });
      await apply();
      await press('Salvar rascunho');
      await pass(1000);

      expect(savedCandidates(screen, 'Aprovação Diretoria')).toEqual([
        { kind: 'person', id: 'p-1' },
      ]);
    } finally {
      reader.mockRestore();
    }
  });

  it('não trava o aplicar quando o desfecho não é registrado', async () => {
    const screen = await previewReady();
    screen.assistance.resolveSuggestion.mockResolvedValue(
      failed({ kind: 'unexpected', status: 500 }),
    );

    await apply();

    expect(canvasText()).toContain('Aprovação Diretoria');
  });

  it('não aplica sem a resposta da validação', async () => {
    const screen = await previewReady();
    screen.processes.failNext('validateDocument', {
      ok: false,
      error: { kind: 'unexpected', message: 'Sem resposta.', status: 500 },
    });

    await press(APPLY);
    await pass(1000);

    expect(button('Desfazer').disabled).toBe(true);
    expect(resolutionsOf(screen)).toEqual([]);
  });

  it('desativa o aplicar quando o rascunho lido tem chave desconhecida', async () => {
    const processes = fakeProcessApi(twoProcesses());
    const readDraft = processes.readDraft;
    const withExtra: FakeProcessApi = {
      ...processes,
      readDraft: async (reading) => {
        const result = await readDraft(reading);
        if (!result.ok || reading.processId === 'p-1') {
          return result;
        }
        const document = { ...result.value.document, extra: 1 };
        return { ...result, value: { ...result.value, document } };
      },
    };

    await previewReady({ processes: withExtra });

    expect(button(APPLY).disabled).toBe(true);
  });

  it('descartar não muda o desenho nem grava', async () => {
    const screen = await previewReady();

    await press('Descartar');

    expect(body().queryByRole('region', { name: /proposta/i })).toBeNull();
    expect(canvasText()).not.toContain('Informar pedido');
    expect(button('Desfazer').disabled).toBe(true);
    expect(saves(screen.processes)).toEqual([]);
    expect(resolutionsOf(screen)).toEqual([{ resolution: 'discarded' }]);
  });
});

const OBSOLETE = 'O rascunho mudou. A proposta foi descartada.';

async function expectDiscardedAsObsolete(screen: Screen) {
  await until(() => body().getByText(new RegExp(OBSOLETE)));
  expect(body().getByRole('button', { name: 'Pedir de novo' })).toBeTruthy();
  expect(body().queryByRole('button', { name: APPLY })).toBeNull();
  expect(resolutionsOf(screen)).toEqual([{ resolution: 'obsolete' }]);
}

describe('Descrever processo: proposta obsoleta', () => {
  it('descarta a resposta que chega depois de uma edição', async () => {
    const screen = await describing();
    await press('Inserir Anotação');

    send(screen);
    finish(screen);
    await pass(5000);

    await expectDiscardedAsObsolete(screen);
    expect(canvasText()).not.toContain('Aprovação Diretoria');
  });

  it('descarta depois de desfazer uma edição anterior ao pedido', async () => {
    const screen = await openWorkspace();
    await createForDescription(screen);
    await pressNow('Inserir Anotação');
    await ask();

    await press('Desfazer');
    send(screen);
    finish(screen);
    await pass(5000);

    await expectDiscardedAsObsolete(screen);
  });

  it('descarta no aplicar quando o servidor tem revisão nova', async () => {
    const screen = await previewReady();
    const processId = createdId(screen.processes);
    const draft = screen.processes.draftOf(processId);
    await screen.processes.saveDraft({
      workspaceId: 'w-1',
      processId,
      document: draft?.document as ProcessDocumentPayload,
      revisionId: draft?.revision.id as string,
      idempotencyKey: 'outra-aba',
    });

    await press(APPLY);

    await expectDiscardedAsObsolete(screen);
  });

  it('descarta quando outra instância grava antes do aplicar', async () => {
    const first = await previewReady();
    vi.useRealTimers();
    const second = await openWorkspace({
      processes: first.processes,
      lastActive: createdId(first.processes),
    });
    await act(async () => {
      fireEvent.click(
        second.scope.getByRole('button', { name: 'Inserir Anotação' }),
      );
    });
    await act(async () => {
      fireEvent.click(
        second.scope.getByRole('button', { name: 'Salvar rascunho' }),
      );
    });

    await act(async () => {
      fireEvent.click(first.scope.getByRole('button', { name: APPLY }));
    });

    expect(await first.scope.findByText(new RegExp(OBSOLETE))).toBeTruthy();
    expect(savedDraft(first.processes)).not.toContain('Aprovação Diretoria');
  });
});

describe('Descrever processo: abandono', () => {
  it('relata a ação abandonada ao sair com a prévia aberta', async () => {
    const events: object[] = [];
    const deactivate = activateReporter({
      report: (event) => events.push(event),
      screenRoute: () => '/processos',
      leave: () => undefined,
      stop: () => undefined,
    });
    const screen = await previewReady();

    screen.view.unmount();
    deactivate();

    expect(events).toContainEqual(
      expect.objectContaining({ kind: 'action_abandoned' }),
    );
  });
});
