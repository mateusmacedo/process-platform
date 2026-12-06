import { CButton, CFormInput, CFormSelect, CFormTextarea } from '@coreui/react';
import { type SubmitEvent, useId, useState } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import type { CardFieldDefinition } from '../model/board';
import {
  EMPTY_FIELD_FORM,
  FIELD_FORMATS,
  type FieldForm,
  type FieldFormat,
  type FieldPart,
  type FormProblems,
  formOf,
  formProblems,
  hasProblems,
  optionsOf,
} from './card-field-drafts';

/** O motivo do serviço para cada parte do campo do formulário. */
export type PartRefusals = Readonly<Partial<Record<FieldPart, string>>>;

const TITLE_MAX_LENGTH = 80;
const TEXT_MAX_LENGTH = 1000;
const NO_DEFAULT = 'Sem valor inicial';

export interface CardTypeFieldFormProps {
  /** O campo em edição; sem ele, o formulário cria um campo. */
  readonly field?: CardFieldDefinition;
  /** Uma gravação está a caminho. */
  readonly busy: boolean;
  readonly refusals: PartRefusals;
  readonly onSubmit: (form: FieldForm) => void;
  readonly onCancel: () => void;
}

interface DefaultValueInputProps {
  readonly form: FieldForm;
  readonly refusal?: string;
  readonly onChange: (defaultValue: string) => void;
}

function inputTypeOf(format: FieldFormat): string {
  if (format === 'number') {
    return 'number';
  }
  return format === 'date' ? 'date' : 'text';
}

/** O valor inicial na forma do campo: lista para sim ou não e para as opções; campo de texto, número ou data no resto. */
function DefaultValueInput({
  form,
  refusal,
  onChange,
}: Readonly<DefaultValueInputProps>) {
  const id = useId();
  const common = {
    id,
    label: 'Valor inicial',
    value: form.defaultValue,
    invalid: refusal !== undefined,
    feedbackInvalid: refusal,
  };
  if (form.format === 'boolean' || form.format === 'options') {
    const choices =
      form.format === 'boolean'
        ? [
            { value: 'true', name: 'Sim' },
            { value: 'false', name: 'Não' },
          ]
        : optionsOf(form.options).map((option) => ({
            value: option,
            name: option,
          }));
    return (
      <CFormSelect
        {...common}
        size="sm"
        onChange={(event) => onChange(event.target.value)}
      >
        <option value="">{NO_DEFAULT}</option>
        {choices.map((choice) => (
          <option key={choice.value} value={choice.value}>
            {choice.name}
          </option>
        ))}
      </CFormSelect>
    );
  }
  return (
    <CFormInput
      {...common}
      size="sm"
      type={inputTypeOf(form.format)}
      step={form.format === 'number' ? 'any' : undefined}
      maxLength={form.format === 'text' ? TEXT_MAX_LENGTH : undefined}
      onChange={(event) => onChange(event.target.value)}
    />
  );
}

/**
 * Rótulo, formato, opções, valor inicial e obrigatório de um campo do tipo. Confere só o que impede montar o campo
 * (rótulo vazio, lista sem opções); o resto quem decide é o serviço, e o motivo dele aparece na parte recusada.
 */
export function CardTypeFieldForm({
  field,
  busy,
  refusals,
  onSubmit,
  onCancel,
}: Readonly<CardTypeFieldFormProps>) {
  const headingId = useId();
  const titleId = useId();
  const formatId = useId();
  const optionsId = useId();
  const requiredId = useId();
  const [form, setForm] = useState<FieldForm>(
    field ? formOf(field) : EMPTY_FIELD_FORM,
  );
  const [problems, setProblems] = useState<FormProblems>({});
  const titleProblem = problems.title ?? refusals.title;
  const optionsProblem = problems.options ?? refusals.options;

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const found = formProblems(form);
    setProblems(found);
    if (!hasProblems(found)) {
      onSubmit(form);
    }
  }

  return (
    <form
      aria-labelledby={headingId}
      className="d-grid gap-2 border rounded p-2"
      onSubmit={submit}
    >
      <p id={headingId} className="fw-semibold mb-0">
        {field ? `Editar o campo ${field.title}` : 'Novo campo'}
      </p>
      <CFormInput
        id={titleId}
        size="sm"
        label="Rótulo"
        maxLength={TITLE_MAX_LENGTH}
        value={form.title}
        invalid={titleProblem !== undefined}
        feedbackInvalid={titleProblem}
        onChange={(event) => {
          setForm({ ...form, title: event.target.value });
          setProblems({ ...problems, title: undefined });
        }}
      />
      <CFormSelect
        id={formatId}
        size="sm"
        label="Formato"
        value={form.format}
        invalid={refusals.format !== undefined}
        feedbackInvalid={refusals.format}
        onChange={(event) =>
          setForm({
            ...form,
            format: event.target.value as FieldFormat,
            defaultValue: '',
          })
        }
      >
        {FIELD_FORMATS.map((option) => (
          <option key={option.format} value={option.format}>
            {option.name}
          </option>
        ))}
      </CFormSelect>
      {form.format === 'options' ? (
        <CFormTextarea
          id={optionsId}
          className="form-control-sm"
          label="Opções, uma por linha"
          rows={3}
          value={form.options}
          invalid={optionsProblem !== undefined}
          feedbackInvalid={optionsProblem}
          onChange={(event) => {
            setForm({ ...form, options: event.target.value });
            setProblems({ ...problems, options: undefined });
          }}
        />
      ) : null}
      <DefaultValueInput
        form={form}
        refusal={refusals.defaultValue}
        onChange={(defaultValue) => setForm({ ...form, defaultValue })}
      />
      <CheckField
        id={requiredId}
        label="Obrigatório"
        checked={form.required}
        onChange={(required) => setForm({ ...form, required })}
      />
      <div className="d-flex gap-2">
        <CButton type="submit" color="primary" size="sm" disabled={busy}>
          {field ? 'Salvar campo' : 'Adicionar campo'}
        </CButton>
        {field ? (
          <CButton
            type="button"
            color="secondary"
            variant="ghost"
            size="sm"
            onClick={onCancel}
          >
            Cancelar
          </CButton>
        ) : null}
      </div>
    </form>
  );
}
