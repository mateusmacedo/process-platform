import { fireEvent, screen, within } from '@testing-library/react';

import type { ProcessRun } from '@/shared/process/run';

import { mockReactFlow } from '../react-flow-test-setup';
import {
  boardWith,
  diagramRun,
  diagramServer,
  openAddress,
  renderDiagram,
} from './run-diagram-test-kit';

mockReactFlow();

/** O bloco da etapa atual, que só aparece depois que o diagrama foi medido e desenhado. */
function currentStep(): Promise<HTMLElement> {
  return screen.findByRole('group', { name: 'Etapa: Separar, etapa atual' });
}

/** NOTE: o índice usa os nomes do roteiro, que neste teste são os ids das etapas (`start`, `a`, `b`). */
function stepIndex(): Promise<HTMLElement> {
  return screen.findByRole('complementary', { name: 'Etapas da execução' });
}

describe('RunDiagram, na situação lida do quadro', () => {
  beforeEach(() => {
    openAddress('?ref=board-1:card-1');
  });

  afterEach(() => {
    openAddress('');
  });

  it('mostra a hora em que a situação foi lida', async () => {
    const before = Date.now();

    renderDiagram();
    await screen.findByRole('heading', { name: diagramRun.name });

    const shown = document.querySelector('time')?.getAttribute('dateTime');
    const readAt = Date.parse(shown ?? '');
    expect(readAt).toBeGreaterThanOrEqual(before);
    expect(readAt).toBeLessThanOrEqual(Date.now());
  });

  it('destaca no desenho os estados calculados a partir da execução', async () => {
    renderDiagram();

    expect(
      await screen.findByRole('group', { name: 'Início, concluída' }),
    ).toBeTruthy();
    expect(await currentStep()).toBeTruthy();
    expect(
      await screen.findByRole('group', { name: 'Etapa: Entregar' }),
    ).toBeTruthy();
  });

  it('mostra no painel, ao selecionar o bloco, o que a etapa produziu', async () => {
    const withData: ProcessRun = {
      ...diagramRun,
      data: { a: { values: { volumes: 3 }, note: 'Conferido' } },
    };
    const setup = diagramServer();
    setup.service.put(boardWith(withData));
    renderDiagram(setup);

    fireEvent.click(await currentStep());

    const panel = await screen.findByRole('complementary', { name: 'Separar' });
    expect(within(panel).getByText('volumes')).toBeTruthy();
    expect(within(panel).getByText('Conferido')).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: /Dados do processo/ }),
    ).toBeNull();
  });

  it('sem bloco selecionado, o painel lista as etapas da execução e leva a cada uma', async () => {
    renderDiagram();
    await currentStep();

    const index = await stepIndex();
    expect(within(index).getByRole('button', { name: 'Início' })).toBeTruthy();
    expect(
      within(index).queryByRole('button', { name: 'Entregar' }),
    ).toBeNull();

    fireEvent.click(within(index).getByRole('button', { name: 'Separar' }));

    expect(
      await screen.findByRole('complementary', { name: 'Separar' }),
    ).toBeTruthy();
  });
});
