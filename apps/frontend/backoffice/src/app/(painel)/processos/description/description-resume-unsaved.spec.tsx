import { failed } from '@/shared/api/api-result';

import { mockReactFlow } from '../react-flow-test-setup';
import {
  ask,
  body,
  createdId,
  createForDescription,
  inPreview,
  openWorkspace,
  pass,
  press,
  pressNow,
  reveal,
  type Screen,
  send,
  step,
} from './description-test-kit';

mockReactFlow();

afterEach(() => {
  vi.useRealTimers();
  window.sessionStorage.clear();
  window.history.replaceState(null, '', '/');
});

const BEYOND_POLL_LIMIT_MS = 140_000;

interface Interruption {
  readonly unsavedEdit: boolean;
}

/** O pedido com uma parte recebida, feito com ou sem edição não salva, e a aba fechada em seguida. */
async function interrupted({ unsavedEdit }: Interruption) {
  const screen = await openWorkspace({ personId: 'p-ana' });
  await createForDescription(screen);
  if (unsavedEdit) {
    await pressNow('Inserir Anotação');
  }
  await ask();
  send(screen, [
    [step('n2', 'human-task', 'Informar pedido'), 'informa o valor'],
  ]);
  await reveal(1);
  screen.view.unmount();
  return screen;
}

async function reload(before: Screen, assistance = before.fake) {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  const screen = await openWorkspace({
    processes: before.processes,
    assistance,
    personId: 'p-ana',
    lastActive: createdId(before.processes),
  });
  await reveal(1);
  return screen;
}

describe('Descrever processo: retomada', () => {
  it('descarta como obsoleta a proposta feita sobre desenho não salvo, e pede de novo pelo formulário', async () => {
    const first = await interrupted({ unsavedEdit: true });

    const again = await reload(first);
    const warned = body().queryByText(/A proposta foi descartada/);
    const previewed = inPreview('Informar pedido');
    await press('Pedir de novo');

    expect(warned).not.toBeNull();
    expect(previewed).toBeUndefined();
    expect(body().queryByRole('textbox', { name: /descri/i })).not.toBeNull();
    expect(again.assistance.requestSuggestion).not.toHaveBeenCalled();
    expect(again.assistance.resolveSuggestion.mock.calls[0]?.[0].body).toEqual({
      resolution: 'obsolete',
    });
  });

  it('retoma quando a rede falha na leitura, avisa e oferece tentar de novo', async () => {
    const first = await interrupted({ unsavedEdit: false });
    const offline = {
      ...first.fake,
      readSuggestion: async () => failed({ kind: 'network' }),
    };

    await reload(first, offline);
    const warning = body().queryByText(/Confira a conexão e tente de novo/);
    await pass(BEYOND_POLL_LIMIT_MS);

    expect(warning).not.toBeNull();
    expect(
      body().queryByRole('button', { name: 'Tentar de novo' }),
    ).not.toBeNull();
  });
});
