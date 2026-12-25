import { fireEvent, render, screen, within } from '@testing-library/react';

import type { ValidationIssue } from '@/shared/api/process-contract';

import { memoryDraftStore } from './memory-draft-store-test-kit';
import { SHOP_COLLABORATION } from './model/collaboration-test-kit';
import type { Declarations } from './model/declarations';
import { EVENT_DECLARATIONS } from './model/declarations-test-kit';
import { DOCUMENT_VERSION } from './model/document';
import { serializeDocument } from './model/draft';
import { sampleProcess } from './model/sample-process';
import { ProcessEditor } from './process-editor';
import { mockReactFlow } from './react-flow-test-setup';

mockReactFlow();

const DEFINITIONS = { name: 'Definições do processo' };

function problemOf(itemId: string, message: string): ValidationIssue {
  return {
    key: `problema:${itemId}`,
    code: 'problema',
    severity: 'error',
    itemId,
    message,
  };
}

interface RenderEditorParams {
  readonly declarations?: Declarations;
  readonly issues?: readonly ValidationIssue[];
  readonly processName?: string;
}

async function renderEditor({
  declarations,
  issues = [],
  processName,
}: RenderEditorParams) {
  const text = serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: sampleProcess,
    declarations,
  });
  render(
    <ProcessEditor
      initial={sampleProcess}
      store={memoryDraftStore(text)}
      validator={async () => ({ ok: true, value: { issues, levels: [] } })}
      processName={processName}
    />,
  );
  await within(screen.getByLabelText('Canvas do processo')).findByText(
    'Primeira etapa',
  );
}

const selectedTab = (dialog: HTMLElement) =>
  within(dialog).getByRole('tab', { selected: true }).textContent;

describe('ProcessEditor: do problema à definição', () => {
  const declarations: Declarations = {
    ...EVENT_DECLARATIONS,
    collaboration: SHOP_COLLABORATION,
  };
  const issues = [
    problemOf('p-fornecedor', 'O participante repete o próprio processo.'),
    problemOf('e-estoque', 'O erro não tem código.'),
    problemOf('s-pago', 'O nome do sinal se repete.'),
    problemOf('pedido_invalido.motivo', 'O título do campo é longo demais.'),
    problemOf('x-atraso', 'A escalação não tem nome.'),
  ];

  it.each([
    [issues[0].message, 'Colaboração'],
    [issues[1].message, 'Erros'],
    [issues[2].message, 'Sinais'],
    [issues[3].message, 'Itens de dados'],
    [issues[4].message, 'Escalações'],
  ])('clicar em "%s" abre as definições na aba %s', async (message, tab) => {
    await renderEditor({ declarations, issues });
    const panel = screen.getByRole('region', { name: 'Propriedades' });

    fireEvent.click(
      await within(panel).findByRole('button', { name: new RegExp(message) }),
    );

    const dialog = await screen.findByRole('dialog', DEFINITIONS);
    expect(selectedTab(dialog)).toBe(tab);
    expect(within(dialog).getByText(message)).toBeTruthy();
  });

  it('o botão "Definições" não fica preso ao problema visto antes', async () => {
    await renderEditor({ declarations, issues });
    const panel = screen.getByRole('region', { name: 'Propriedades' });
    fireEvent.click(
      await within(panel).findByRole('button', { name: /não tem código/ }),
    );
    const first = await screen.findByRole('dialog', DEFINITIONS);
    fireEvent.click(within(first).getByRole('button', { name: 'Fechar' }));

    fireEvent.click(screen.getByRole('button', { name: /^Definições/ }));

    const second = await screen.findByRole('dialog', DEFINITIONS);
    expect(selectedTab(second)).toBe('Itens de dados');
  });
});

describe('ProcessEditor: nome do processo na colaboração', () => {
  it('dá o nome do processo aberto ao participante que é ele mesmo', async () => {
    await renderEditor({ processName: 'Comprar' });
    fireEvent.click(screen.getByRole('button', { name: /^Definições/ }));
    const dialog = await screen.findByRole('dialog', DEFINITIONS);

    fireEvent.click(within(dialog).getByRole('tab', { name: 'Colaboração' }));
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Novo participante' }),
    );

    expect(
      within(dialog).getByRole('region', { name: 'Participante: Comprar' }),
    ).toBeTruthy();
  });
});
