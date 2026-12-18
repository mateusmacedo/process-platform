import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { fakeTemplate } from '@/shared/api/automation-api-fake';
import { emptyAction, emptyDraft } from './automation-draft';
import {
  AutomationEditorFields,
  type AutomationEditorFieldsProps,
} from './automation-editor-fields';
import {
  fakeAccess,
  fakeBoardDetails,
  TEST_PERSON,
} from './automations-test-kit';

function renderFields(overrides: Partial<AutomationEditorFieldsProps> = {}) {
  const props: AutomationEditorFieldsProps = {
    draft: emptyDraft(),
    board: fakeBoardDetails(),
    access: fakeAccess(),
    fieldNames: [],
    pickedPeople: {},
    templates: [],
    messages: {},
    bindings: { kind: 'ready', bindings: [] },
    canStartProcess: true,
    onChange: vi.fn(),
    onTemplate: vi.fn(),
    onActionsChange: vi.fn(),
    onPickPerson: vi.fn(),
    ...overrides,
  };
  render(<AutomationEditorFields {...props} />);
  return props;
}

describe('AutomationEditorFields: modelo', () => {
  it('aplica o modelo escolhido no seletor', () => {
    const template = fakeTemplate({
      key: 'processEndMovesCard',
      name: 'Fim do processo move o cartão',
    });
    const props = renderFields({ templates: [template] });

    fireEvent.change(screen.getByLabelText('Começar de um modelo'), {
      target: { value: 'processEndMovesCard' },
    });

    expect(props.onTemplate).toHaveBeenCalledWith(template);
  });

  it('com "Do zero" selecionado, não aplica modelo nenhum', () => {
    const props = renderFields({ templates: [fakeTemplate()] });

    fireEvent.change(screen.getByLabelText('Começar de um modelo'), {
      target: { value: '' },
    });

    expect(props.onTemplate).not.toHaveBeenCalled();
  });

  it('sem modelos, não mostra o seletor', () => {
    renderFields({ templates: [] });

    expect(screen.queryByLabelText('Começar de um modelo')).toBeNull();
  });
});

describe('AutomationEditorFields: gatilho e agenda', () => {
  it('troca o evento pelo tipo escolhido', () => {
    const props = renderFields();

    fireEvent.change(screen.getByLabelText('Quando'), {
      target: { value: 'card.created' },
    });

    expect(props.onChange).toHaveBeenCalledWith({
      triggerKind: 'event',
      eventType: 'card.created',
    });
  });

  it('a opção de agenda troca o gatilho para agenda', () => {
    const props = renderFields();

    fireEvent.change(screen.getByLabelText('Quando'), {
      target: { value: 'schedule' },
    });

    expect(props.onChange).toHaveBeenCalledWith({ triggerKind: 'schedule' });
  });

  it('com a agenda, mostra intervalo, unidade e coluna de origem', () => {
    const props = renderFields({
      draft: { ...emptyDraft(), triggerKind: 'schedule' },
    });

    fireEvent.change(screen.getByLabelText('Intervalo'), {
      target: { value: '3' },
    });
    fireEvent.change(screen.getByLabelText('Unidade'), {
      target: { value: 'days' },
    });
    fireEvent.change(screen.getByLabelText('Coluna de origem'), {
      target: { value: 'col-2' },
    });

    expect(props.onChange).toHaveBeenCalledWith({ intervalValue: '3' });
    expect(props.onChange).toHaveBeenCalledWith({ intervalUnit: 'days' });
    expect(props.onChange).toHaveBeenCalledWith({ sourceColumnId: 'col-2' });
  });

  it('mostra o motivo do gatilho recusado pelo board', () => {
    renderFields({ messages: { trigger: 'O gatilho não existe.' } });

    expect(screen.getByText('O gatilho não existe.')).toBeTruthy();
  });
});

describe('AutomationEditorFields: nome, ligada e condição', () => {
  it('grava o nome e a troca da ligada no rascunho', () => {
    const props = renderFields();

    fireEvent.change(screen.getByLabelText('Nome'), {
      target: { value: 'Mover ao concluir' },
    });
    fireEvent.click(screen.getByLabelText('Ligada'));

    expect(props.onChange).toHaveBeenCalledWith({ name: 'Mover ao concluir' });
    expect(props.onChange).toHaveBeenCalledWith({ enabled: false });
  });

  it('mostra o motivo do nome e da condição recusados pelo board', () => {
    renderFields({
      messages: {
        name: 'O nome é obrigatório.',
        condition: 'A expressão não compila.',
      },
    });

    expect(screen.getByText('O nome é obrigatório.')).toBeTruthy();
    expect(screen.getByText('A expressão não compila.')).toBeTruthy();
  });

  it('a condição grava o texto digitado', () => {
    const props = renderFields();

    fireEvent.change(screen.getByLabelText('Condição (opcional)'), {
      target: { value: 'entrada.cartao.pai != ""' },
    });

    expect(props.onChange).toHaveBeenCalledWith({
      condition: 'entrada.cartao.pai != ""',
    });
  });
});

describe('AutomationEditorFields: ações', () => {
  it('adiciona uma ação do tipo escolhido ao fim da lista', () => {
    const existing = emptyAction('move_card');
    const props = renderFields({
      draft: { ...emptyDraft(), actions: [existing] },
    });

    fireEvent.change(screen.getByLabelText('Adicionar ação'), {
      target: { value: 'add_label' },
    });

    expect(props.onActionsChange).toHaveBeenCalledWith([
      existing,
      expect.objectContaining({ type: 'add_label' }),
    ]);
  });

  it('move a ação para baixo trocando a ordem com a seguinte', () => {
    const first = emptyAction('move_card');
    const second = emptyAction('add_label');
    const props = renderFields({
      draft: { ...emptyDraft(), actions: [first, second] },
    });

    fireEvent.click(
      screen.getAllByRole('button', {
        name: 'Mover ação para baixo',
      })[0] as HTMLElement,
    );

    expect(props.onActionsChange).toHaveBeenCalledWith([second, first]);
  });

  it('escolher a opção vazia de "Adicionar ação" não adiciona nada', () => {
    const props = renderFields({
      draft: { ...emptyDraft(), actions: [emptyAction('move_card')] },
    });

    fireEvent.change(screen.getByLabelText('Adicionar ação'), {
      target: { value: '' },
    });

    expect(props.onActionsChange).not.toHaveBeenCalled();
  });

  it('a linha de uma ação de atribuição mostra o campo de pessoa com a pessoa escolhida', () => {
    const assign = emptyAction('assign_card');
    renderFields({
      draft: { ...emptyDraft(), actions: [assign] },
      pickedPeople: { [assign.key]: TEST_PERSON },
    });

    expect(screen.getByText('Pessoa')).toBeTruthy();
  });

  it('a ação que inicia processo fica desabilitada sem executions:start', () => {
    renderFields({ canStartProcess: false });

    const option = screen.getByRole('option', {
      name: 'Iniciar processo (exige executions:start)',
    }) as HTMLOptionElement;

    expect(option.disabled).toBe(true);
  });

  it('com executions:start, a ação que inicia processo fica habilitada', () => {
    renderFields({ canStartProcess: true });

    const option = screen.getByRole('option', {
      name: 'Iniciar processo',
    }) as HTMLOptionElement;

    expect(option.disabled).toBe(false);
  });

  it('mostra o motivo da lista de ações recusado pelo board', () => {
    renderFields({
      messages: { actions: 'Escolha pelo menos uma ação.' },
    });

    expect(screen.getByText('Escolha pelo menos uma ação.')).toBeTruthy();
  });
});
