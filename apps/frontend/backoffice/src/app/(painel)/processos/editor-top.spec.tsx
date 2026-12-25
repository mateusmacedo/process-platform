import { fireEvent, render, screen, within } from '@testing-library/react';

import { useEditorDialogs } from './editor-dialogs';
import { EditorTop } from './editor-top';
import type { Graph } from './model/blocks';
import { block, link } from './model/test-graph';
import { mockReactFlow } from './react-flow-test-setup';
import { useProcessEditor } from './use-process-editor';

mockReactFlow();

const PROCESS: Graph = {
  nodes: [
    block({ id: 'start', type: 'start', data: { label: 'Início' } }),
    block({
      id: 'billing',
      type: 'subprocess',
      data: {
        label: 'Cobrança',
        process: {
          nodes: [
            block({ id: 'charge', type: 'task', data: { label: 'Cobrar' } }),
          ],
          edges: [],
        },
      },
    }),
  ],
  edges: [link({ source: 'start', target: 'billing' })],
};

/** A barra ligada ao estado de verdade do editor, com um botão no lugar do canvas para entrar no subprocesso. */
function EditorWithTop() {
  const editor = useProcessEditor({ initial: PROCESS });
  const dialogs = useEditorDialogs(editor.graph);
  return (
    <>
      <EditorTop
        editor={editor}
        dialogs={dialogs}
        onFitView={() => undefined}
      />
      <button type="button" onClick={() => editor.openSubprocess('billing')}>
        Entrar na cobrança
      </button>
    </>
  );
}

function openPrint() {
  fireEvent.click(screen.getByRole('button', { name: 'Imprimir' }));
  return screen.getByRole('dialog', { name: 'Imprimir o diagrama' });
}

/** Os níveis marcados na janela, na ordem em que aparecem. */
function chosenLevels(dialog: HTMLElement) {
  const fields = within(dialog).getAllByRole('checkbox', { checked: true });
  return fields.map(
    (field) => (field as HTMLInputElement).labels?.[0]?.textContent,
  );
}

describe('EditorTop', () => {
  it('abre a janela de impressão pelo botão da barra, com o desenho do editor', async () => {
    render(<EditorWithTop />);

    const dialog = openPrint();

    expect(
      await within(dialog).findByText('A impressão tem 1 folha.'),
    ).toBeTruthy();
    expect(chosenLevels(dialog)).toEqual(['Processo principal']);

    fireEvent.click(within(dialog).getByRole('button', { name: 'Fechar' }));
    expect(
      screen.queryByRole('dialog', { name: 'Imprimir o diagrama' }),
    ).toBeNull();
  });

  it('abre a impressão com o subprocesso aberto na tela já marcado', () => {
    render(<EditorWithTop />);
    fireEvent.click(screen.getByRole('button', { name: 'Entrar na cobrança' }));

    const dialog = openPrint();

    expect(chosenLevels(dialog)).toEqual(['Cobrança']);
  });
});
