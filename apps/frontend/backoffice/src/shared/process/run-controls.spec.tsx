import { fireEvent, render, screen, within } from '@testing-library/react';

import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { fakeChildRun } from '@/shared/api/run-child-fake';
import type { RunData } from '@/shared/api/run-contract';

import { RunControls } from './run-controls';

const PAUSE = { name: 'Pausar processo' };
const RESUME = { name: 'Retomar processo' };
const CANCEL = { name: 'Cancelar processo' };
const CHILD_NOTICE =
  'Esta é uma execução filha: pausar e retomar valem na execução mãe, e as filhas acompanham. Cancelar vale e abre uma intervenção na mãe.';
const CHILD_CANCEL =
  'Como esta é uma execução filha, o cancelamento abre uma intervenção na execução mãe, e uma pessoa decide lá o que fazer com a etapa.';

function renderControls(run: RunData) {
  const runs = fakeRunApi([run]);
  const onChanged = vi.fn();
  render(
    <PanelApiProvider value={{ runs } as unknown as PanelApi}>
      <RunControls run={run} workspaceId="w-1" onChanged={onChanged} />
    </PanelApiProvider>,
  );
  return { runs, onChanged };
}

describe('RunControls', () => {
  it('numa execução comum, oferece pausar e cancelar, sem aviso de filha', () => {
    renderControls(fakeRun());

    expect(screen.getByRole('button', PAUSE)).toBeTruthy();
    expect(screen.getByRole('button', CANCEL)).toBeTruthy();
    expect(screen.queryByText(CHILD_NOTICE)).toBeNull();
  });

  it('numa execução pausada, oferece retomar no lugar de pausar', () => {
    renderControls(fakeRun({ lifecycle: 'paused' }));

    expect(screen.getByRole('button', RESUME)).toBeTruthy();
    expect(screen.queryByRole('button', PAUSE)).toBeNull();
  });

  it.each([
    ['em andamento', fakeChildRun()],
    ['pausada', fakeChildRun({ lifecycle: 'paused' })],
  ])(
    'numa execução filha %s, não oferece pausar nem retomar e explica por quê',
    (_name, run) => {
      renderControls(run);

      expect(screen.queryByRole('button', PAUSE)).toBeNull();
      expect(screen.queryByRole('button', RESUME)).toBeNull();
      expect(screen.getByRole('button', CANCEL)).toBeTruthy();
      expect(screen.getByText(CHILD_NOTICE)).toBeTruthy();
    },
  );

  it('cancelar uma filha avisa que o cancelamento abre uma intervenção na mãe, e o pedido segue', async () => {
    const { runs, onChanged } = renderControls(fakeChildRun());

    fireEvent.click(screen.getByRole('button', CANCEL));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText(CHILD_CANCEL)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('button', CANCEL));

    await vi.waitFor(() => expect(onChanged).toHaveBeenCalledTimes(1));
    expect(runs.interventions).toMatchObject([
      { runId: 'run-2', kind: 'cancel' },
    ]);
  });

  it('avisa, no aceite do cancelamento, que o processo encerra quando as etapas a desfazer, se houver, terminarem', async () => {
    const { onChanged } = renderControls(fakeRun());

    fireEvent.click(screen.getByRole('button', CANCEL));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', CANCEL));

    await vi.waitFor(() =>
      expect(onChanged).toHaveBeenCalledWith(
        'Cancelamento pedido. O processo encerra quando as etapas a desfazer, se houver, terminarem.',
      ),
    );
  });

  it('cancelar uma execução comum não fala de mãe', async () => {
    renderControls(fakeRun());

    fireEvent.click(screen.getByRole('button', CANCEL));
    const dialog = await screen.findByRole('dialog');

    expect(within(dialog).queryByText(CHILD_CANCEL)).toBeNull();
  });
});
