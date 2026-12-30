import { CButton, CFormInput, CFormSelect, CFormTextarea } from '@coreui/react';
import { type SubmitEvent, useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { CheckField } from '@/shared/ui/check-field';
import type { CardFieldDefinition } from '../model/card-field-types';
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

interface TitleInputProps {
  readonly title: string;
  readonly problem?: string;
  readonly onChange: (title: string) => void;
}

function TitleInput({ title, problem, onChange }: Readonly<TitleInputProps>) {
  const id = useId();
  return (
    <CFormInput
      id={id}
      size="sm"
      label="Rótulo"
      maxLength={TITLE_MAX_LENGTH}
      value={title}
      invalid={problem !== undefined}
      feedbackInvalid={problem}
      onChange={(event) => onChange(event.target.value)}
    />
  );
}

interface FormatSelectProps {
  readonly format: FieldFormat;
  readonly refusal?: string;
  readonly onChange: (format: FieldFormat) => void;
}

function FormatSelect({
  format,
  refusal,
  onChange,
}: Readonly<FormatSelectProps>) {
  const id = useId();
  return (
    <CFormSelect
      id={id}
      size="sm"
      label="Formato"
      value={format}
      invalid={refusal !== undefined}
      feedbackInvalid={refusal}
      onChange={(event) => onChange(event.target.value as FieldFormat)}
    >
      {FIELD_FORMATS.map((option) => (
        <option key={option.format} value={option.format}>
          {option.name}
        </option>
      ))}
    </CFormSelect>
  );
}

interface OptionsInputProps {
  /** As opções, uma por linha. */
  readonly options: string;
  readonly problem?: string;
  readonly onChange: (options: string) => void;
}

function OptionsInput({
  options,
  problem,
  onChange,
}: Readonly<OptionsInputProps>) {
  const id = useId();
  return (
    <CFormTextarea
      id={id}
      className="form-control-sm"
      label="Opções, uma por linha"
      rows={3}
      value={options}
      invalid={problem !== undefined}
      feedbackInvalid={problem}
      onChange={(event) => onChange(event.target.value)}
    />
  );
}

interface FieldFormActionsProps {
  /** Editando um campo que já existe, e não criando um. */
  readonly editing: boolean;
  readonly busy: boolean;
  readonly onCancel: () => void;
}

function FieldFormActions({
  editing,
  busy,
  onCancel,
}: Readonly<FieldFormActionsProps>) {
  return (
    <div className="d-flex gap-2">
      <CButton type="submit" color="primary" size="sm" disabled={busy}>
        {editing ? 'Salvar campo' : 'Adicionar campo'}
      </CButton>
      {editing ? (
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
  const requiredId = useId();
  const [form, setForm] = useState<FieldForm>(
    field ? formOf(field) : EMPTY_FIELD_FORM,
  );
  const [problems, setProblems] = useState<FormProblems>({});
  useFormGuard({ value: form });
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
      <TitleInput
        title={form.title}
        problem={titleProblem}
        onChange={(title) => {
          setForm({ ...form, title });
          setProblems({ ...problems, title: undefined });
        }}
      />
      <FormatSelect
        format={form.format}
        refusal={refusals.format}
        onChange={(format) => setForm({ ...form, format, defaultValue: '' })}
      />
      {form.format === 'options' ? (
        <OptionsInput
          options={form.options}
          problem={optionsProblem}
          onChange={(options) => {
            setForm({ ...form, options });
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
      <FieldFormActions
        editing={field !== undefined}
        busy={busy}
        onCancel={onCancel}
      />
    </form>
  );
}
