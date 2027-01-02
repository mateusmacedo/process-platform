import { fireEvent } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { mockReactFlow } from '../react-flow-test-setup';
import {
  APPLY,
  body,
  button,
  canvasText,
  finish,
  openWorkspace,
  operation,
  pass,
  press,
  preview,
  reveal,
  type Screen,
  send,
  step,
  until,
} from './description-test-kit';

mockReactFlow();

afterEach(() => {
  vi.useRealTimers();
  window.sessionStorage.clear();
  window.history.replaceState(null, '', '/');
});

const VISIT = {
  nodes: [
    {
      id: 'agendar',
      type: 'human-task',
      position: { x: 0, y: 0 },
      data: { label: 'Agendar visita' },
    },
    {
      id: 'vistoria',
      type: 'human-task',
      position: { x: 0, y: 160 },
      data: { label: 'Vistoria prévia' },
    },
    {
      id: 'fim',
      type: 'end',
      position: { x: 0, y: 320 },
      data: { label: 'Encerrada' },
    },
  ],
  edges: [
    { id: 'e-1', source: 'agendar', target: 'vistoria', sourceHandle: 'out' },
    { id: 'e-2', source: 'vistoria', target: 'fim', sourceHandle: 'out' },
  ],
};

const FIELD = 'O que mudar no processo';

function instruction() {
  const field = body().getByRole('textbox', { name: FIELD });
  return (field as HTMLTextAreaElement).value;
}

async function assisting(
  setup: Parameters<typeof openWorkspace>[0] = {},
): Promise<Screen> {
  const screen = await openWorkspace({
    processes: fakeProcessApi([
      { name: 'Visita', document: { version: 2, lanes: [], graph: VISIT } },
    ]),
    ...setup,
  });
  fireEvent.click(await body().findByRole('button', { name: 'Assistência' }));
  return screen;
}

async function instruct(text: string) {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  fireEvent.change(body().getByRole('textbox', { name: FIELD }), {
    target: { value: text },
  });
  await press(/^gerar/i);
}

/** Tira a vistoria e religa a visita ao fim. */
const WITHOUT_INSPECTION = [
  [operation({ type: 'removeStep', nodeId: 'vistoria' }), ''],
  [operation({ type: 'reconnect', edgeId: 'e-1', targetId: 'fim' }), ''],
] as const;

describe('assistência no processo aberto', () => {
  it('fica na barra do editor e abre com o foco na instrução', async () => {
    await assisting();

    expect(document.activeElement).toBe(
      body().getByRole('textbox', { name: FIELD }),
    );
    expect(button('Assistência').disabled).toBe(true);
    expect(body().getByRole('region', { name: 'Assistência' })).toBeTruthy();
  });

  it('não aparece para quem só lê nem com a chave desligada', async () => {
    const reader = await openWorkspace({ permissions: ['processes:read'] });
    await reader.scope.findByLabelText('Canvas do processo');
    expect(body().queryByRole('button', { name: 'Assistência' })).toBeNull();
    reader.view.unmount();

    await openWorkspace({ enabled: false });
    expect(body().queryByRole('button', { name: 'Assistência' })).toBeNull();
  });

  it('mostra o que sai, aplica, desfaz de uma vez e aceita outra instrução', async () => {
    const screen = await assisting();
    await instruct('Tire a vistoria prévia');
    send(screen, WITHOUT_INSPECTION);
    finish(screen);
    await reveal(2);

    expect(screen.assistance.requestSuggestion).toHaveBeenCalledWith(
      expect.objectContaining({
        request: expect.objectContaining({
          intent: 'changeProcess',
          text: 'Tire a vistoria prévia',
        }),
      }),
    );
    const shown = await until(preview);
    expect(shown.getByText('Vistoria prévia: Bloco')).toBeTruthy();
    expect(shown.getByText('Removido')).toBeTruthy();
    expect(shown.getByText('Agendar visita: Ligação')).toBeTruthy();

    await until(() => expect(button(APPLY).disabled).toBe(false));
    await press(APPLY);
    await until(() => body().getByText(/Mudança aplicada ao rascunho/));
    expect(canvasText()).not.toContain('Vistoria prévia');
    expect(instruction()).toBe('');

    await press('Desfazer');
    await until(() => expect(canvasText()).toContain('Vistoria prévia'));

    await instruct('Inclua o registro das fotos');
    send(screen, [[step('n1', 'human-task', 'Registrar fotos'), '']], 's-2');
    finish(screen, 's-2');
    await reveal(1);
    await until(() => preview().getByText('Registrar fotos'));
    expect(body().queryByText(/Mudança aplicada ao rascunho/)).toBeNull();
    expect(screen.assistance.requestSuggestion).toHaveBeenCalledTimes(2);
  });

  it('descarta a proposta sem fechar e guarda o texto', async () => {
    const screen = await assisting();
    await instruct('Tire a vistoria prévia');
    send(screen, WITHOUT_INSPECTION);
    finish(screen);
    await reveal(2);
    await press('Descartar');

    expect(screen.assistance.resolveSuggestion).toHaveBeenCalledWith(
      expect.objectContaining({ body: { resolution: 'discarded' } }),
    );
    expect(instruction()).toBe('Tire a vistoria prévia');
    expect(canvasText()).toContain('Vistoria prévia');

    await press('Fechar');
    expect(body().queryByRole('region', { name: 'Assistência' })).toBeNull();
    expect(button('Assistência').disabled).toBe(false);
  });

  it('mostra o que ficou de fora e devolve a instrução quando nada muda', async () => {
    const screen = await assisting();
    await instruct('Avise o morador por carta');
    screen.fake.addPart('s-1', {
      kind: 'explanation',
      content: {
        operations: [],
        openQuestions: [],
        explanation: { limitations: ['Não há atividade que envie carta.'] },
      },
    });
    finish(screen);
    await reveal(1);

    await until(() => body().getByText('Não há atividade que envie carta.'));
    expect(body().getByText('Ficou de fora')).toBeTruthy();
    await until(() => body().getByText(/não trouxe nenhuma mudança/));
    expect(body().queryByRole('button', { name: APPLY })).toBeNull();

    await press('Mudar a instrução');
    expect(instruction()).toBe('Avise o morador por carta');
  });

  it('avisa a conexão que a pessoa ainda precisa escolher', async () => {
    const screen = await assisting();
    await instruct('Publique no mural');
    send(screen, [
      [step('n1', 'automated-task', 'Publicar no mural'), ''],
      [
        operation({
          type: 'setActivity',
          nodeId: 'n1',
          value: 'mural.publicar.v1',
        }),
        '',
      ],
    ]);
    finish(screen);
    await reveal(2);

    const missing = await until(() =>
      body().getByText('Conexão a escolher no editor: Publicar no mural.'),
    );
    expect(missing).toBeTruthy();
  });

  it('volta como assistência depois de recarregar a página', async () => {
    const before = await assisting({ personId: 'p-ana' });
    await instruct('Tire a vistoria prévia');
    send(before, WITHOUT_INSPECTION);
    await reveal(2);
    before.view.unmount();

    await openWorkspace({
      processes: before.processes,
      assistance: before.fake,
      personId: 'p-ana',
    });
    await reveal(2);

    expect(body().getByRole('region', { name: 'Assistência' })).toBeTruthy();
    expect(preview().getByText('Removido')).toBeTruthy();
  });

  it('deixa corrigir a instrução quando o pedido falha', async () => {
    const screen = await assisting();
    await instruct('Tire a vistoria prévia');
    screen.fake.finish('s-1', { status: 'failed', failure: 'unknown_data' });
    await pass(2_000);

    await until(() => expect(instruction()).toBe('Tire a vistoria prévia'));
    expect(body().queryByRole('button', { name: 'Tentar de novo' })).toBeNull();
  });
});
