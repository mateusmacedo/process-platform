import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { failed, succeeded } from '@/shared/api/api-result';
import {
  type FakeAutomationApi,
  fakeAutomation,
  fakeAutomationApi,
  fakeInvalidRefusal,
  fakeTemplate,
} from '@/shared/api/automation-api-fake';
import type {
  AutomationData,
  AutomationTemplateData,
} from '@/shared/api/automation-contract';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { ToastProvider } from '@/shared/ui/toast';
import type { BindingsReading } from '../bindings/use-board-bindings';
import { AutomationEditor } from './automation-editor';
import {
  fakeAccess,
  fakeBoardDetails,
  TEST_BOARD_ID,
} from './automations-test-kit';

const WORKSPACE = 'w-1';

interface EditorParams {
  readonly bindings?: BindingsReading;
  readonly canStartProcess?: boolean;
  readonly automations?: FakeAutomationApi;
  readonly automation?: AutomationData | null;
  readonly template?: AutomationTemplateData | null;
  readonly templates?: readonly AutomationTemplateData[];
}

function renderEditor(params: EditorParams = {}) {
  const automations = params.automations ?? fakeAutomationApi([]);
  const onClose = vi.fn();
  const onSaved = vi.fn();
  const api = {
    board: { viewBoard: async () => succeeded(fakeBoardDetails()) },
    automations,
  } as unknown as PanelApi;
  render(
    <PanelApiProvider value={api}>
      <ToastProvider>
        <AutomationEditor
          access={fakeAccess()}
          automation={params.automation ?? null}
          bindings={params.bindings}
          board={fakeBoardDetails()}
          boardId={TEST_BOARD_ID}
          canStartProcess={params.canStartProcess ?? false}
          onClose={onClose}
          onSaved={onSaved}
          template={params.template ?? null}
          templates={params.templates ?? [fakeTemplate()]}
          workspaceId={WORKSPACE}
        />
      </ToastProvider>
    </PanelApiProvider>,
  );
  return { automations, onClose, onSaved };
}

function dialog(): HTMLElement {
  return screen.getByRole('dialog');
}

function typeName(name: string) {
  fireEvent.change(within(dialog()).getByLabelText('Nome'), {
    target: { value: name },
  });
}

function confirm(label: string) {
  fireEvent.click(within(dialog()).getByRole('button', { name: label }));
}

describe('AutomationEditor: criação', () => {
  it('cria a automação com o nome, o gatilho, a condição e a ação do formulário', async () => {
    const { automations, onSaved, onClose } = renderEditor();
    typeName('  Etiquetar urgente  ');
    fireEvent.change(within(dialog()).getByLabelText('Quando'), {
      target: { value: 'card.created' },
    });
    fireEvent.change(within(dialog()).getByLabelText('Condição (opcional)'), {
      target: { value: 'entrada.cartao.pai != ""' },
    });
    fireEvent.change(within(dialog()).getByLabelText('Destino'), {
      target: { value: 'done' },
    });

    confirm('Criar automação');

    await waitFor(() => expect(onSaved).toHaveBeenCalledTimes(1));
    expect(onClose).toHaveBeenCalledTimes(1);
    expect(automations.definitions[0]).toMatchObject({
      name: 'Etiquetar urgente',
      enabled: true,
      trigger: { type: 'card.created', version: 1 },
      condition: 'entrada.cartao.pai != ""',
      actions: [{ type: 'move_card', target: { kind: 'done', id: null } }],
    });
  });

  it('começa do modelo escolhido e manda a definição dele', async () => {
    const template = fakeTemplate({ name: 'Pai acompanha os filhos' });
    const { automations } = renderEditor({ templates: [template] });
    fireEvent.change(within(dialog()).getByLabelText('Começar de um modelo'), {
      target: { value: template.key },
    });
    typeName('Pai');

    confirm('Criar automação');

    await waitFor(() => expect(automations.definitions).toHaveLength(1));
    expect(automations.definitions[0]).toMatchObject({
      trigger: template.definition.trigger,
      name: 'Pai',
    });
  });

  it('desliga a automação antes de criar', async () => {
    const { automations } = renderEditor();
    typeName('Desligada');
    fireEvent.click(within(dialog()).getByLabelText('Ligada'));

    confirm('Criar automação');

    await waitFor(() =>
      expect(automations.definitions[0]?.enabled).toBe(false),
    );
  });

  it('cria a agenda com o intervalo digitado e a coluna de origem escolhida', async () => {
    const { automations, onSaved } = renderEditor();
    typeName('Varredura');
    fireEvent.change(within(dialog()).getByLabelText('Quando'), {
      target: { value: 'schedule' },
    });
    fireEvent.change(within(dialog()).getByLabelText('Intervalo'), {
      target: { value: '10' },
    });
    fireEvent.change(within(dialog()).getByLabelText('Unidade'), {
      target: { value: 'minutes' },
    });
    const column = within(dialog()).getByLabelText(
      'Coluna de origem',
    ) as HTMLSelectElement;
    const firstColumn = column.options[1].value;
    fireEvent.change(column, { target: { value: firstColumn } });
    fireEvent.change(within(dialog()).getByLabelText('Destino'), {
      target: { value: 'done' },
    });

    confirm('Criar automação');

    await waitFor(() => expect(onSaved).toHaveBeenCalledTimes(1));
    expect(automations.definitions[0]).toMatchObject({
      trigger: {
        kind: 'schedule',
        intervalSeconds: 600,
        sourceColumnId: firstColumn,
      },
    });
  });

  it('mostra o motivo de cada campo que o board recusou, no campo e na ação', async () => {
    const automations = fakeAutomationApi([], {
      refuse: (operation) =>
        operation === 'createAutomation'
          ? fakeInvalidRefusal([
              {
                name: 'condition',
                message: 'A condição não compila: sintaxe.',
              },
              {
                name: 'actions[0].target',
                message: 'Escolha a coluna de destino.',
              },
            ])
          : null,
    });
    renderEditor({ automations });
    typeName('Recusada');

    confirm('Criar automação');

    expect(
      await within(dialog()).findByText('A condição não compila: sintaxe.'),
    ).toBeTruthy();
    expect(
      within(dialog()).getByText('Escolha a coluna de destino.'),
    ).toBeTruthy();
    expect(within(dialog()).getByRole('alert').textContent).toMatch(
      'A automação não confere com o quadro',
    );
  });

  it('mostra a mensagem geral quando a gravação falha sem campos', async () => {
    const automations = fakeAutomationApi([], {
      refuse: (operation) =>
        operation === 'createAutomation'
          ? { kind: 'server', status: 500 }
          : null,
    });
    renderEditor({ automations });
    typeName('Falha');

    confirm('Criar automação');

    expect((await within(dialog()).findByRole('alert')).textContent).toMatch(
      /O servidor encontrou um problema/,
    );
  });

  it('tira a marca do campo quando a pessoa mexe nele de novo', async () => {
    const automations = fakeAutomationApi([], {
      refuse: (operation) =>
        operation === 'createAutomation'
          ? fakeInvalidRefusal([
              {
                name: 'name',
                message: 'Já existe uma automação com esse nome.',
              },
            ])
          : null,
    });
    renderEditor({ automations });
    typeName('Repetida');
    confirm('Criar automação');
    expect(
      await within(dialog()).findByText(
        'Já existe uma automação com esse nome.',
      ),
    ).toBeTruthy();

    typeName('Outra');

    expect(
      within(dialog()).queryByText('Já existe uma automação com esse nome.'),
    ).toBeNull();
  });
});

describe('AutomationEditor: ações', () => {
  it('adiciona, sobe, desce e remove ações na ordem da tela', async () => {
    const { automations } = renderEditor();
    typeName('Ordem');
    fireEvent.change(within(dialog()).getByLabelText('Adicionar ação'), {
      target: { value: 'add_label' },
    });
    fireEvent.change(within(dialog()).getByLabelText('Adicionar ação'), {
      target: { value: 'set_field' },
    });

    fireEvent.click(
      within(dialog()).getAllByRole('button', {
        name: 'Mover ação para baixo',
      })[0] as HTMLElement,
    );
    fireEvent.click(
      within(dialog()).getAllByRole('button', {
        name: 'Mover ação para cima',
      })[1] as HTMLElement,
    );
    fireEvent.click(
      within(dialog()).getAllByRole('button', {
        name: 'Remover',
      })[0] as HTMLElement,
    );

    confirm('Criar automação');
    await waitFor(() => expect(automations.definitions).toHaveLength(1));
    expect(
      automations.definitions[0]?.actions.map((action) => action.type),
    ).toEqual(['add_label', 'set_field']);
  });

  it('não sobe a primeira ação nem desce a última', () => {
    renderEditor();

    expect(
      (
        within(dialog()).getByRole('button', {
          name: 'Mover ação para cima',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
    expect(
      (
        within(dialog()).getByRole('button', {
          name: 'Mover ação para baixo',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
  });

  it('não move a ação para fora da lista', () => {
    renderEditor();
    fireEvent.click(
      within(dialog()).getByRole('button', { name: 'Mover ação para cima' }),
    );

    expect(within(dialog()).getAllByLabelText('Destino')).toHaveLength(1);
  });

  it('grava uma alteração de campo com o campo escolhido e o valor digitado', async () => {
    const { automations } = renderEditor();
    typeName('Campo');
    fireEvent.change(within(dialog()).getByLabelText('Adicionar ação'), {
      target: { value: 'set_field' },
    });
    fireEvent.change(within(dialog()).getByLabelText('Campo'), {
      target: { value: 'prazo' },
    });
    fireEvent.change(within(dialog()).getByLabelText('Valor'), {
      target: { value: '3' },
    });

    confirm('Criar automação');

    await waitFor(() => expect(automations.definitions).toHaveLength(1));
    expect(automations.definitions[0]?.actions.at(-1)).toMatchObject({
      type: 'set_field',
      field: 'prazo',
      value: '3',
    });
  });

  it('atribui a pessoa escolhida na busca de pessoas', async () => {
    const { automations } = renderEditor();
    typeName('Pessoa');
    fireEvent.change(within(dialog()).getByLabelText('Adicionar ação'), {
      target: { value: 'assign_card' },
    });
    fireEvent.change(lastTarget(), { target: { value: 'fixed' } });
    fireEvent.change(
      within(dialog()).getByLabelText('Buscar pessoa por nome ou e-mail'),
      { target: { value: 'Ana' } },
    );
    fireEvent.click(within(dialog()).getByRole('button', { name: 'Buscar' }));
    fireEvent.click(
      await within(dialog()).findByRole('button', { name: /Ana Souza/ }),
    );

    confirm('Criar automação');

    await waitFor(() => expect(automations.definitions).toHaveLength(1));
    expect(automations.definitions[0]?.actions.at(-1)?.target).toEqual({
      kind: 'fixed',
      id: 'pessoa-1',
    });
  });

  it('etiqueta com a etiqueta do quadro escolhida', async () => {
    const { automations } = renderEditor();
    typeName('Etiqueta');
    fireEvent.change(within(dialog()).getByLabelText('Adicionar ação'), {
      target: { value: 'add_label' },
    });
    fireEvent.change(lastTarget(), { target: { value: 'fixed' } });
    fireEvent.change(within(dialog()).getByLabelText('Etiqueta'), {
      target: { value: 'lab-1' },
    });

    confirm('Criar automação');

    await waitFor(() => expect(automations.definitions).toHaveLength(1));
    expect(automations.definitions[0]?.actions.at(-1)?.target).toEqual({
      kind: 'fixed',
      id: 'lab-1',
    });
  });

  it('move o cartão para a coluna escolhida', async () => {
    const { automations } = renderEditor();
    typeName('Coluna');
    fireEvent.change(lastTarget(), { target: { value: 'fixed' } });
    fireEvent.change(within(dialog()).getByLabelText('Coluna'), {
      target: { value: 'col-1' },
    });

    confirm('Criar automação');

    await waitFor(() => expect(automations.definitions).toHaveLength(1));
    expect(automations.definitions[0]?.actions[0]?.target).toEqual({
      kind: 'fixed',
      id: 'col-1',
    });
  });
});

describe('AutomationEditor: alteração', () => {
  it('lê a revisão da automação e altera com ela no If-Match', async () => {
    const automations = fakeAutomationApi([fakeAutomation()]);
    const { onSaved } = renderEditor({
      automations,
      automation: fakeAutomation(),
    });

    expect(
      (
        (await within(dialog()).findByRole('button', {
          name: 'Salvar alterações',
        })) as HTMLButtonElement
      ).disabled,
    ).toBe(false);
    fireEvent.click(within(dialog()).getByLabelText('Ligada'));
    confirm('Salvar alterações');

    await waitFor(() => expect(onSaved).toHaveBeenCalledTimes(1));
    expect(automations.automations()[0]?.enabled).toBe(false);
  });

  it('desabilita a gravação quando a revisão não chega', async () => {
    const automations = fakeAutomationApi([fakeAutomation()], {
      refuse: (operation) =>
        operation === 'getAutomation' ? { kind: 'server', status: 500 } : null,
    });
    renderEditor({ automations, automation: fakeAutomation() });

    expect((await within(dialog()).findByRole('alert')).textContent).toMatch(
      /O servidor encontrou um problema/,
    );
    expect(
      (
        within(dialog()).getByRole('button', {
          name: 'Salvar alterações',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
  });

  it('mostra a carga enquanto a revisão é lida', () => {
    renderEditor({ automation: fakeAutomation() });

    expect(screen.getByText('Carregando a automação…')).toBeTruthy();
  });

  it('avisa quando o quadro não manda a revisão da automação', async () => {
    const base = fakeAutomationApi([fakeAutomation()]);
    const automations = {
      ...base,
      getAutomation: async () =>
        succeeded({ automation: fakeAutomation(), revision: null }),
    };
    renderEditor({ automations, automation: fakeAutomation() });

    expect((await within(dialog()).findByRole('alert')).textContent).toMatch(
      'O quadro não informou a versão da automação',
    );
    expect(
      (
        within(dialog()).getByRole('button', {
          name: 'Salvar alterações',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
  });

  it('mostra a falha da gravação quando a revisão mudou em outro lugar', async () => {
    const base = fakeAutomationApi([fakeAutomation()]);
    const automations = {
      ...base,
      changeAutomation: async () =>
        failed({
          kind: 'conflict',
          status: 412,
          problem: { type: 'precondition_failed', title: 'p', status: 412 },
        }),
    };
    renderEditor({ automations, automation: fakeAutomation() });
    await within(dialog()).findByRole('button', { name: 'Salvar alterações' });

    confirm('Salvar alterações');

    expect((await within(dialog()).findByRole('alert')).textContent).toMatch(
      /mudou em outro lugar/,
    );
  });
});

/** O seletor de destino da ação mais recente, a última linha da lista. */
function lastTarget(): HTMLElement {
  const targets = within(dialog()).getAllByLabelText('Destino');
  return targets[targets.length - 1] as HTMLElement;
}

describe('ação de início de processo', () => {
  const READY: BindingsReading = {
    kind: 'ready',
    bindings: [
      {
        bindingKey: 'contrato',
        version: 1,
        trigger: { triggerColumnId: 'col-1', cardTypeMatch: 'any' },
        processId: 'proc-1',
        processVersion: 2,
        milestones: [],
        guardedColumnIds: [],
        manualColumnChangesDuringRun: 'ALLOWED',
        onAutomatedMoveAtCapacity: 'REFUSE',
        activatedBy: 'p-ana',
        activatedAt: '2026-12-01T10:00:00Z',
      },
    ],
  } as unknown as BindingsReading;

  function addStartProcess() {
    fireEvent.change(screen.getByLabelText('Adicionar ação'), {
      target: { value: 'start_process' },
    });
  }

  it('deixa a opção desabilitada e explica a permissão para quem não tem executions:start', () => {
    renderEditor({ bindings: READY, canStartProcess: false });
    const option = screen.getByRole('option', {
      name: /Iniciar processo \(exige executions:start\)/,
    });
    expect(option).toHaveProperty('disabled', true);
  });

  it('lista os vínculos do quadro para escolher o processo da ação', () => {
    renderEditor({ bindings: READY, canStartProcess: true });
    addStartProcess();
    expect(
      screen.getByRole('combobox', { name: 'Vínculo do processo' }),
    ).toBeTruthy();
    expect(screen.getByRole('option', { name: /contrato/ })).toBeTruthy();
  });

  it('não oferece o vínculo por evento, que o quadro recusaria', () => {
    const [byColumn] = READY.kind === 'ready' ? READY.bindings : [];
    const byEvent = {
      ...byColumn,
      bindingKey: 'compras',
      trigger: { ...byColumn.trigger, kind: 'event' },
    } as const;
    renderEditor({
      bindings: { kind: 'ready', bindings: [byColumn, byEvent] },
      canStartProcess: true,
    });

    addStartProcess();

    expect(screen.getByRole('option', { name: /contrato/ })).toBeTruthy();
    expect(screen.queryByRole('option', { name: /compras/ })).toBeNull();
  });

  it('mostra o carregamento enquanto os vínculos são lidos', () => {
    renderEditor({ bindings: { kind: 'loading' }, canStartProcess: true });
    addStartProcess();
    expect(screen.getByText('Carregando vínculos…')).toBeTruthy();
  });

  it('mostra a falha da leitura dos vínculos no lugar do seletor', () => {
    renderEditor({
      bindings: { kind: 'failed', message: 'Falha ao ler os vínculos.' },
      canStartProcess: true,
    });
    addStartProcess();
    expect(screen.getByText('Falha ao ler os vínculos.')).toBeTruthy();
  });

  it('avisa que a ação não salva sem executions:start', () => {
    renderEditor({ bindings: READY, canStartProcess: false });
    addStartProcess();
    expect(
      screen.getByText(
        'Sem a permissão executions:start, a ação não pode ser salva.',
      ),
    ).toBeTruthy();
  });
});
