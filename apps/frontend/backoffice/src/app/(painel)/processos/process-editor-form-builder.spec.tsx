import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { memoryDraftStore } from './memory-draft-store-test-kit';
import { sampleProcess } from './model/sample-process';
import { ProcessEditor } from './process-editor';
import { mockReactFlow } from './react-flow-test-setup';

mockReactFlow();

/** O bloco do processo de exemplo que tem formulário. */
const TASK = 'Primeira etapa';

const COPY: KeyboardEventInit = { key: 'c', ctrlKey: true };
const PASTE: KeyboardEventInit = { key: 'v', ctrlKey: true };
const DUPLICATE: KeyboardEventInit = { key: 'd', ctrlKey: true };
const DELETE: KeyboardEventInit = { key: 'Delete' };

function canvas() {
  return screen.getByLabelText('Canvas do processo');
}

function taskBlocks() {
  return within(canvas()).queryAllByText(TASK);
}

/** A tecla chega ao documento sem foco em nada, que é onde Delete apagaria o bloco selecionado. */
function press(init: KeyboardEventInit) {
  fireEvent.keyDown(document.body, init);
}

async function renderWithSelectedTask() {
  render(<ProcessEditor initial={sampleProcess} store={memoryDraftStore()} />);
  const title = await within(canvas()).findByText(TASK);
  const node = title.closest('.react-flow__node') as HTMLElement;
  fireEvent.keyDown(node, { key: 'Enter' });
}

async function openBuilder() {
  fireEvent.click(screen.getByRole('button', { name: 'Abrir o construtor' }));
  return screen.findByRole('dialog', { name: `Formulário de "${TASK}"` });
}

function closeBuilder(dialog: HTMLElement) {
  fireEvent.click(within(dialog).getByRole('button', { name: 'Fechar' }));
}

describe('ProcessEditor com o construtor do formulário', () => {
  it.each([
    ['Delete', DELETE],
    ['Backspace', { key: 'Backspace' }],
    ['Ctrl+D', DUPLICATE],
    ['Ctrl+V', PASTE],
  ])(
    'não deixa %s mexer no canvas com o construtor aberto',
    async (_, init) => {
      await renderWithSelectedTask();
      press(COPY);
      await openBuilder();

      press(init);

      expect(taskBlocks()).toHaveLength(1);
    },
  );

  it('não copia o bloco com o construtor aberto', async () => {
    await renderWithSelectedTask();
    const dialog = await openBuilder();

    press(COPY);
    closeBuilder(dialog);
    press(PASTE);

    expect(taskBlocks()).toHaveLength(1);
  });

  it('volta a copiar, colar, duplicar e excluir no canvas depois de fechar', async () => {
    await renderWithSelectedTask();
    closeBuilder(await openBuilder());

    press(COPY);
    press(PASTE);
    expect(taskBlocks()).toHaveLength(2);
    press(DUPLICATE);
    expect(taskBlocks()).toHaveLength(3);
    press(DELETE);
    expect(taskBlocks()).toHaveLength(2);
  });

  it('desfaz e refaz pelos atalhos o que mudou no construtor', async () => {
    await renderWithSelectedTask();
    const dialog = await openBuilder();
    const created = () =>
      within(dialog).queryByRole('button', {
        name: 'Selecionar o campo Campo 1',
      });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Incluir Texto curto' }),
    );
    expect(created()).toBeTruthy();

    press({ key: 'z', ctrlKey: true });
    expect(created()).toBeNull();
    press({ key: 'y', ctrlKey: true });

    expect(created()).toBeTruthy();
  });

  it('devolve o foco ao formulário quando o atalho de desfazer tira o campo com o foco', async () => {
    await renderWithSelectedTask();
    const dialog = await openBuilder();
    await waitFor(() => expect(document.activeElement).toBe(dialog));
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Incluir Texto curto' }),
    );
    within(dialog)
      .getByRole('button', { name: 'Selecionar o campo Campo 1' })
      .focus();

    press({ key: 'z', ctrlKey: true });

    expect(document.activeElement).toBe(
      within(dialog).getByRole('region', { name: 'Campos a preencher' }),
    );
  });

  it('mostra no painel o campo criado no construtor, depois de fechar', async () => {
    await renderWithSelectedTask();
    const dialog = await openBuilder();

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Incluir Número' }),
    );
    closeBuilder(dialog);

    const summary = screen.getByRole('group', { name: 'Campos a preencher' });
    expect(within(summary).getByRole('listitem').textContent).toBe(
      'Campo 1 (Número)',
    );
  });
});
