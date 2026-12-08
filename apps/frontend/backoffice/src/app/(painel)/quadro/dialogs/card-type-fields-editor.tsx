import { CSpinner } from '@coreui/react';
import { useState } from 'react';

import type { BoardCommands } from '../board-commands';
import type { BoardCardType } from '../model/board';
import type { CardFieldDefinition } from '../model/card-field-types';
import {
  type FieldForm,
  type FieldPart,
  fieldNameOf,
  fieldOfForm,
  movedField,
  type PlacedRefusal,
  placeRefusal,
  withField,
  withoutField,
} from './card-field-drafts';
import { CardTypeFieldForm, type PartRefusals } from './card-type-field-form';
import { CardTypeFieldRow } from './card-type-field-row';

type FieldCommands = Pick<BoardCommands, 'defineCardTypeFields'>;

/** Onde está a gravação dos campos: parada, a caminho ou recusada, com o motivo e o campo do formulário, se veio dele. */
type SavePhase =
  | { readonly kind: 'idle' }
  | { readonly kind: 'saving' }
  | {
      readonly kind: 'refused';
      readonly message: string;
      readonly refused: readonly PlacedRefusal[];
      readonly formField?: CardFieldDefinition;
    };

const IDLE: SavePhase = { kind: 'idle' };
const SAVING: SavePhase = { kind: 'saving' };

/** As partes do campo do formulário que o serviço recusou. */
function formRefusalsOf(phase: SavePhase): PartRefusals {
  const refusals: Partial<Record<FieldPart, string>> = {};
  if (phase.kind !== 'refused' || phase.formField === undefined) {
    return refusals;
  }
  for (const refused of phase.refused) {
    if (refused.name === phase.formField.name && refused.part !== undefined) {
      refusals[refused.part] = refused.message;
    }
  }
  return refusals;
}

interface RefusedTitleParams {
  readonly name: string | undefined;
  readonly fields: readonly CardFieldDefinition[];
  readonly formField: CardFieldDefinition | undefined;
}

function refusedTitle({
  name,
  fields,
  formField,
}: RefusedTitleParams): string | undefined {
  if (name === undefined) {
    return undefined;
  }
  if (formField?.name === name) {
    return formField.title;
  }
  return fields.find((field) => field.name === name)?.title;
}

interface OtherRefusalsParams {
  readonly phase: SavePhase;
  readonly fields: readonly CardFieldDefinition[];
}

/** Os pontos recusados fora do formulário, cada um com o rótulo do campo, quando o caminho diz qual. */
function otherRefusalsOf({ phase, fields }: OtherRefusalsParams): string[] {
  if (phase.kind !== 'refused') {
    return [];
  }
  const { formField } = phase;
  const texts: string[] = [];
  for (const refused of phase.refused) {
    const inForm =
      refused.name === formField?.name && refused.part !== undefined;
    if (inForm) {
      continue;
    }
    const title = refusedTitle({ name: refused.name, fields, formField });
    texts.push(title ? `${title}: ${refused.message}` : refused.message);
  }
  return texts;
}

interface SaveParams {
  readonly next: readonly CardFieldDefinition[];
  /** O campo do formulário que a gravação leva, para marcar as partes dele que o serviço recusar. */
  readonly formField?: CardFieldDefinition;
}

export interface CardTypeFieldsEditorProps {
  readonly cardType: BoardCardType;
  readonly commands: FieldCommands;
}

interface FieldsSave {
  readonly phase: SavePhase;
  readonly setPhase: (phase: SavePhase) => void;
  /** Grava a lista inteira; `false` quando o serviço recusa. */
  readonly save: (params: SaveParams) => Promise<boolean>;
}

/** A gravação dos campos do tipo e a fase dela. */
function useFieldsSave({
  cardType,
  commands,
}: CardTypeFieldsEditorProps): FieldsSave {
  const [phase, setPhase] = useState<SavePhase>(IDLE);

  async function save({ next, formField }: SaveParams): Promise<boolean> {
    setPhase(SAVING);
    const refusal = await commands.defineCardTypeFields({
      typeId: cardType.id,
      fields: next,
    });
    if (refusal === undefined) {
      setPhase(IDLE);
      return true;
    }
    setPhase({
      kind: 'refused',
      message: refusal.message,
      refused: refusal.fields.map(placeRefusal),
      formField,
    });
    return false;
  }

  return { phase, setPhase, save };
}

interface FieldsSaveNoticeProps {
  readonly phase: SavePhase;
  readonly fields: readonly CardFieldDefinition[];
}

/** O aviso da gravação a caminho e o da recusa, com os pontos recusados fora do formulário. */
function FieldsSaveNotice({ phase, fields }: Readonly<FieldsSaveNoticeProps>) {
  const otherRefusals = otherRefusalsOf({ phase, fields });
  return (
    <>
      {phase.kind === 'saving' ? (
        <output className="d-block small">
          <CSpinner size="sm" className="me-2" aria-hidden="true" />
          Salvando os campos…
        </output>
      ) : null}
      {phase.kind === 'refused' ? (
        <div className="small text-danger" role="alert">
          <p className="mb-0">{phase.message}</p>
          {otherRefusals.length > 0 ? (
            <ul className="mb-0">
              {otherRefusals.map((text) => (
                <li key={text}>{text}</li>
              ))}
            </ul>
          ) : null}
        </div>
      ) : null}
    </>
  );
}

/**
 * Os campos de um tipo do serviço: criar, editar, mudar de lugar e remover. Cada ação grava a lista inteira, na ordem
 * da tela, e trava as outras até a resposta; a recusa aparece na parte recusada do formulário e no aviso.
 */
export function CardTypeFieldsEditor({
  cardType,
  commands,
}: Readonly<CardTypeFieldsEditorProps>) {
  const fields = cardType.fields ?? [];
  const [editing, setEditing] = useState<string | null>(null);
  const [formKey, setFormKey] = useState(0);
  const { phase, setPhase, save } = useFieldsSave({ cardType, commands });
  const busy = phase.kind === 'saving';
  const edited = fields.find((field) => field.name === editing);

  async function submit(form: FieldForm) {
    const taken = new Set(fields.map((field) => field.name));
    const name = edited?.name ?? fieldNameOf({ title: form.title, taken });
    const field = fieldOfForm({ form, name });
    const saved = await save({
      next: withField({ fields, field }),
      formField: field,
    });
    if (saved) {
      setEditing(null);
      setFormKey((key) => key + 1);
    }
  }

  function startEditing(name: string | null) {
    setEditing(name);
    setPhase(IDLE);
  }

  return (
    <fieldset className="d-grid gap-2">
      <legend className="fs-6 fw-semibold mb-0">
        Campos de {cardType.name}
      </legend>
      {fields.length === 0 ? (
        <p className="small text-body-secondary mb-0">
          Este tipo ainda não tem campos.
        </p>
      ) : (
        <ol className="list-unstyled d-grid gap-1 mb-0">
          {fields.map((field, index) => (
            <CardTypeFieldRow
              key={field.name}
              field={field}
              first={index === 0}
              last={index === fields.length - 1}
              busy={busy}
              onMove={(offset) =>
                void save({
                  next: movedField({ fields, name: field.name, offset }),
                })
              }
              onEdit={() => startEditing(field.name)}
              onRemove={() =>
                void save({ next: withoutField({ fields, name: field.name }) })
              }
            />
          ))}
        </ol>
      )}
      <FieldsSaveNotice phase={phase} fields={fields} />
      <CardTypeFieldForm
        key={`${edited?.name ?? 'novo'}:${formKey}`}
        field={edited}
        busy={busy}
        refusals={formRefusalsOf(phase)}
        onSubmit={(form) => void submit(form)}
        onCancel={() => startEditing(null)}
      />
    </fieldset>
  );
}
