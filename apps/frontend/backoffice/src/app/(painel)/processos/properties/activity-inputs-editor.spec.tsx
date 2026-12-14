import { fireEvent, screen, within } from '@testing-library/react';

import { readyChoices } from '../activity-choices-test-kit';
import { MISSING_INPUT } from '../activity-problems';
import type { Graph } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import { block, link } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

const graph: Graph = {
  nodes: [
    block({
      id: 'call',
      type: 'automated-task',
      data: {
        label: 'Registrar',
        activityType: 'http.request.v1',
        connectionId: 'c-erp',
        inputMappings: [{ id: 'i1', key: 'method', expression: '"POST"' }],
      },
    }),
    block({ id: 'next', type: 'task', data: { label: 'Conferir' } }),
  ],
  edges: [link({ source: 'call', target: 'next' })],
};

function inputs(): HTMLElement {
  return screen.getByRole('group', { name: 'Entrada da atividade' });
}

const METHOD_EXPRESSION_ISSUE: ProcessIssue = {
  key: 'activity-input-expression:call:method',
  nodeId: 'call',
  severity: 'error',
  message:
    'Registrar: o campo "Método" da entrada da atividade: o bloco Pedido não tem o dado "metodo".',
};

const BODY_MISSING_ISSUE: ProcessIssue = {
  key: 'activity-input-missing:call:body',
  nodeId: 'call',
  severity: 'error',
  message: 'Registrar: o campo "Corpo" da entrada da atividade é obrigatório.',
};

const PATH_MISSING_ISSUE: ProcessIssue = {
  key: 'activity-input-missing:call:path',
  nodeId: 'call',
  severity: 'error',
  message:
    'Registrar: o campo "Caminho" da entrada da atividade é obrigatório.',
};

describe('ActivityInputsEditor', () => {
  it('mostra uma expressão por campo da entrada, com o nome, o tipo e se é obrigatório', () => {
    renderBlock({ graph, nodeId: 'call', choices: readyChoices() });

    const method = within(inputs()).getByLabelText(
      'Expressão de Método',
    ) as HTMLInputElement;
    expect(method.value).toBe('"POST"');
    expect(
      within(inputs()).getByLabelText('Expressão de Caminho'),
    ).toBeTruthy();
    expect(within(inputs()).getByLabelText('Expressão de Corpo')).toBeTruthy();
    expect(
      within(inputs()).getByText(
        '· opção da lista · obrigatório. Valores aceitos: GET, POST, PUT, PATCH, DELETE.',
      ),
    ).toBeTruthy();
    expect(within(inputs()).getByText('· texto · opcional.')).toBeTruthy();
  });

  it('aponta o campo obrigatório que ainda não tem expressão', () => {
    renderBlock({ graph, nodeId: 'call', choices: readyChoices() });

    const path = within(inputs()).getByLabelText('Expressão de Caminho');

    expect(within(inputs()).getAllByText(MISSING_INPUT)).toHaveLength(1);
    expect(path.getAttribute('aria-invalid')).toBe('true');
  });

  it('mostra junto do campo o problema da expressão que a validação do process aponta', () => {
    renderBlock({
      graph,
      nodeId: 'call',
      choices: readyChoices(),
      issues: [METHOD_EXPRESSION_ISSUE],
    });

    const method = within(inputs()).getByLabelText('Expressão de Método');

    expect(
      within(inputs()).getByText(METHOD_EXPRESSION_ISSUE.message),
    ).toBeTruthy();
    expect(method.getAttribute('aria-invalid')).toBe('true');
  });

  it('mostra junto do campo o obrigatório que a validação do process aponta e o painel ainda não conhecia', () => {
    renderBlock({
      graph,
      nodeId: 'call',
      choices: readyChoices(),
      issues: [BODY_MISSING_ISSUE],
    });

    const body = within(inputs()).getByLabelText('Expressão de Corpo');

    expect(within(inputs()).getByText(BODY_MISSING_ISSUE.message)).toBeTruthy();
    expect(body.getAttribute('aria-invalid')).toBe('true');
    expect(
      within(inputs())
        .getByLabelText('Expressão de Método')
        .getAttribute('aria-invalid'),
    ).toBeNull();
  });

  it('mostra um aviso só quando o aviso do painel e o da validação são do mesmo campo obrigatório', () => {
    renderBlock({
      graph,
      nodeId: 'call',
      choices: readyChoices(),
      issues: [PATH_MISSING_ISSUE],
    });

    expect(within(inputs()).getAllByText(MISSING_INPUT)).toHaveLength(1);
    expect(within(inputs()).queryByText(PATH_MISSING_ISSUE.message)).toBeNull();
  });

  it('não mostra no campo o problema de outro bloco', () => {
    renderBlock({
      graph,
      nodeId: 'call',
      choices: readyChoices(),
      issues: [
        {
          ...METHOD_EXPRESSION_ISSUE,
          key: 'activity-input-expression:next:method',
          nodeId: 'next',
        },
      ],
    });

    expect(
      within(inputs()).queryByText(METHOD_EXPRESSION_ISSUE.message),
    ).toBeNull();
  });

  it('grava a expressão digitada no campo da entrada', () => {
    const commands = renderBlock({
      graph,
      nodeId: 'call',
      choices: readyChoices(),
    });

    fireEvent.change(within(inputs()).getByLabelText('Expressão de Caminho'), {
      target: { value: '"/pedidos"' },
    });

    expect(commands.setActivityInput).toHaveBeenCalledWith({
      nodeId: 'call',
      key: 'path',
      expression: '"/pedidos"',
    });
  });
});

describe('ActivityResult', () => {
  it('mostra os campos do resultado só para leitura, com o caminho das expressões', () => {
    renderBlock({ graph, nodeId: 'call', choices: readyChoices() });

    const result = screen.getByRole('group', { name: 'Campos do resultado' });

    expect(within(result).getByText('etapas.registrar.status')).toBeTruthy();
    expect(within(result).getByText('etapas.registrar.body')).toBeTruthy();
    expect(within(result).queryByRole('textbox')).toBeNull();
  });

  it('oferece os campos do resultado aos blocos seguintes', () => {
    renderBlock({ graph, nodeId: 'next', choices: readyChoices() });

    expect(
      screen.getByRole('button', { name: 'Copiar etapas.registrar.status' }),
    ).toBeTruthy();
    expect(
      screen.getByRole('button', { name: 'Copiar etapas.registrar.body' }),
    ).toBeTruthy();
  });
});
