import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { expect, type Mock, vi } from 'vitest';

import { fieldKeys } from '@/shared/process/field-keys';
import type { StepField } from '@/shared/process/fields';

import type { BlockKind, Graph } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import type { StepRepetition } from '../model/repetition';
import { reviewStepFields } from '../model/step-field-review';
import type { StepFieldPatch } from '../model/step-fields';
import { block, sequentialIds } from '../model/test-graph';
import { useProcessEditor } from '../use-process-editor';
import { FieldSettings } from './field-settings';
import { FormBuilderDialog } from './form-builder-dialog';

export const STEP_ID = 'step';

export const DIALOG_NAME = 'Formulário de "Pedido"';

export const amount: StepField = {
  id: 'amount',
  label: 'Valor aprovado',
  type: 'number',
  required: true,
};

export const origin: StepField = {
  id: 'origin',
  label: 'Origem do pedido',
  type: 'choice',
  required: false,
  options: ['Loja', 'Site'],
};

export const note: StepField = {
  id: 'note',
  label: 'Observação',
  type: 'long-text',
  required: false,
};

/** Canvas com uma etapa humana, "Pedido"; sem os campos, é a etapa que ainda não tem nenhum. */
export function stepGraph(fields?: readonly StepField[]): Graph {
  return {
    nodes: [
      block({
        id: STEP_ID,
        type: 'human-task',
        data: { label: 'Pedido', fields },
      }),
    ],
    edges: [],
  };
}

interface BuilderHarnessProps {
  readonly initial: Graph;
  readonly createId: () => string;
  readonly issues: readonly ProcessIssue[];
  readonly readOnly: boolean;
  readonly onClose: () => void;
}

function BuilderHarness({
  initial,
  createId,
  issues,
  readOnly,
  onClose,
}: Readonly<BuilderHarnessProps>) {
  const editor = useProcessEditor({ initial, createId });
  return (
    <FormBuilderDialog
      node={editor.graph.nodes[0]}
      issues={issues}
      editor={editor}
      readOnly={readOnly}
      onClose={onClose}
    />
  );
}

export interface OpenBuilderParams {
  readonly fields?: readonly StepField[];
  readonly issues?: readonly ProcessIssue[];
  readonly readOnly?: boolean;
}

export interface OpenedBuilder {
  readonly dialog: HTMLElement;
  readonly onClose: Mock<() => void>;
}

/**
 * O construtor aberto sobre o editor de verdade, com o histórico.
 *
 * WHY: a janela leva o foco para si quando termina de abrir; agir antes disso deixaria o teste de foco à mercê do tempo.
 */
export async function openBuilder({
  fields,
  issues = [],
  readOnly = false,
}: Readonly<OpenBuilderParams>): Promise<OpenedBuilder> {
  const onClose = vi.fn<() => void>();
  render(
    <BuilderHarness
      initial={stepGraph(fields)}
      createId={sequentialIds('new')}
      issues={issues}
      readOnly={readOnly}
      onClose={onClose}
    />,
  );
  const dialog = await screen.findByRole('dialog', { name: DIALOG_NAME });
  await waitFor(() => expect(document.activeElement).toBe(dialog));
  return { dialog, onClose };
}

export interface RenderSettingsParams {
  readonly field: StepField;
  /** Campos do bloco que vêm antes do campo em teste. */
  readonly before?: readonly StepField[];
  readonly kind?: BlockKind;
  readonly repetition?: StepRepetition;
  readonly issues?: readonly ProcessIssue[];
  readonly readOnly?: boolean;
}

/** As propriedades de um campo, com a conferência e a chave que a montagem calcula. */
export function renderSettings({
  field,
  before = [],
  kind = 'human-task',
  repetition,
  issues = [],
  readOnly = false,
}: Readonly<RenderSettingsParams>): Mock<(patch: StepFieldPatch) => void> {
  const fields = [...before, field];
  const reviews = reviewStepFields({ fields, issues, nodeId: STEP_ID });
  const onChange = vi.fn<(patch: StepFieldPatch) => void>();
  render(
    <FieldSettings
      nodeId={STEP_ID}
      kind={kind}
      repetition={repetition}
      review={reviews[before.length]}
      currentKey={fieldKeys(fields).get(field.id) as string}
      issues={issues}
      readOnly={readOnly}
      onChange={onChange}
      createId={sequentialIds('sub')}
      fields={fields}
      onRuleChange={vi.fn()}
    />,
  );
  return onChange;
}

export interface IssueParams {
  readonly key: string;
  readonly message: string;
}

export function issueOf({ key, message }: Readonly<IssueParams>): ProcessIssue {
  return { key, message, severity: 'error', nodeId: STEP_ID };
}

export function input(name: string): HTMLInputElement {
  return screen.getByLabelText<HTMLInputElement>(name);
}

/** A mensagem que o leitor de tela lê junto do controle com problema. */
export function problemOf(name: string): string {
  const control = screen.getByLabelText(name);
  expect(control.getAttribute('aria-invalid')).toBe('true');
  const messageId = control.getAttribute('aria-describedby') as string;
  return (document.getElementById(messageId) as HTMLElement).textContent;
}

export interface ChangeParams {
  /** Nome acessível do controle. */
  readonly name: string;
  readonly value: string;
}

export function change({ name, value }: Readonly<ChangeParams>) {
  fireEvent.change(screen.getByLabelText(name), { target: { value } });
}
