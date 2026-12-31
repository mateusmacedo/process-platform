import { act, fireEvent, within } from '@testing-library/react';

import { mockReactFlow } from '../react-flow-test-setup';
import {
  body,
  describing,
  inPreview,
  pass,
  reveal,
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

/** O pedido que passou do limite de acompanhamento sem desfecho. */
async function stalled() {
  const screen = await describing();
  send(screen, [
    [step('n2', 'human-task', 'Informar pedido'), 'informa o valor'],
  ]);
  await reveal(1);
  await pass(BEYOND_POLL_LIMIT_MS);
  const reads = screen.assistance.readSuggestion.mock.calls.length;
  await pass(60_000);
  expect(screen.assistance.readSuggestion.mock.calls).toHaveLength(reads);
  return { screen, reads };
}

function panel() {
  return within(body().getByRole('region', { name: 'Descrever processo' }));
}

describe('Descrever processo: acompanhamento parado', () => {
  it('avisa e oferece tentar de novo, sem perder o que chegou', async () => {
    await stalled();

    expect(panel().queryByRole('alert')).not.toBeNull();
    expect(
      panel().queryByRole('button', { name: 'Tentar de novo' }),
    ).not.toBeNull();
    expect(inPreview('Informar pedido')).toBe(true);
  });

  it('tentar de novo lê o mesmo pedido, sem criar outro', async () => {
    const { screen, reads } = await stalled();
    send(screen, [
      [step('n3', 'approval', 'Aprovação Diretoria'), 'valor alto'],
    ]);

    const again = panel().queryByRole('button', { name: 'Tentar de novo' });
    expect(again).not.toBeNull();
    await act(async () => {
      fireEvent.click(again as HTMLElement);
    });
    await reveal(1);

    expect(screen.assistance.requestSuggestion).toHaveBeenCalledTimes(1);
    expect(screen.assistance.readSuggestion.mock.calls.length).toBeGreaterThan(
      reads,
    );
    expect(
      screen.assistance.readSuggestion.mock.calls.at(-1)?.[0].suggestionId,
    ).toBe('s-1');
    expect(inPreview('Aprovação Diretoria')).toBe(true);
  });
});
