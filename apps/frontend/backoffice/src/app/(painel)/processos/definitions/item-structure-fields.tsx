import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useId } from 'react';

import { numberedName } from '../model/declaration-edits';
import type { ProcessIssue } from '../model/issues';
import { newField, withInnerFields } from '../model/structure-field-edits';
import {
  countFields,
  holdsFields,
  innerFieldsOf,
  type StructureField,
} from '../model/structure-fields';
import { innerPrefix } from '../model/structure-issues';
import { type FieldChange, PropertyFields } from './property-fields';
import {
  addingRefusal,
  type FieldListTexts,
  innerTexts,
  ROOT_TEXTS,
} from './structure-texts';

type FieldsWriter = (
  fields: readonly StructureField[],
  typing?: string,
) => void;

/** O que todos os níveis da estrutura enxergam igual. */
interface StructureView {
  /** Os problemas de cada campo, pelo caminho dele. */
  readonly issues: ReadonlyMap<string, readonly ProcessIssue[]>;
  /** Quantos campos a estrutura inteira tem. */
  readonly total: number;
  readonly readOnly: boolean;
}

interface AddFieldProps {
  readonly label: string;
  /** Por que não cabe mais um campo; ausente quando cabe. */
  readonly refusal: string | undefined;
  readonly onAdd: () => void;
}

function AddField({ label, refusal, onAdd }: Readonly<AddFieldProps>) {
  const refusalId = useId();
  return (
    <>
      <CButton
        color="secondary"
        variant="outline"
        size="sm"
        aria-label={label}
        aria-describedby={refusal === undefined ? undefined : refusalId}
        disabled={refusal !== undefined}
        onClick={onAdd}
      >
        <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
        Adicionar campo
      </CButton>
      {refusal === undefined ? null : (
        <div id={refusalId} className="form-text">
          {refusal}
        </div>
      )}
    </>
  );
}

interface FieldListProps {
  readonly view: StructureView;
  readonly fields: readonly StructureField[];
  /** O começo do caminho destes campos: vazio na raiz, `endereco.` ou `itens[].` dentro de um grupo. */
  readonly prefix: string;
  /** O nível destes campos; os da raiz são o primeiro. */
  readonly level: number;
  readonly texts: FieldListTexts;
  readonly onWrite: FieldsWriter;
}

interface FieldRow {
  readonly position: number;
  readonly field: StructureField;
}

/**
 * Os campos de um nível, com o campo novo no fim; o campo que guarda outros mostra os de dentro no lugar.
 *
 * WHY: a posição, e não o nome, identifica o campo, porque renomear troca o nome e o campo não pode perder o foco.
 */
function FieldList(props: Readonly<FieldListProps>) {
  const { view, fields, prefix, level, texts, onWrite } = props;
  const names = new Set(fields.map((field) => field.name));
  const rows: FieldRow[] = [];
  for (const field of fields) {
    rows.push({ position: rows.length, field });
  }

  function change(position: number, { field, typing }: FieldChange) {
    const next = fields.map((current, index) =>
      index === position ? field : current,
    );
    onWrite(next, typing && `${position}:${typing}`);
  }

  function add() {
    const name = numberedName({ base: 'campo', taken: names });
    onWrite([...fields, newField(name)]);
  }

  return (
    <fieldset className="mb-2">
      <legend className="fs-6 fw-semibold">{texts.legend}</legend>
      {fields.length === 0 ? (
        <p className="small text-body-secondary mb-2">{texts.empty}</p>
      ) : (
        <ul className="list-unstyled d-grid gap-2 mb-2">
          {rows.map(({ position, field }) => {
            const path = `${prefix}${field.name}`;
            return (
              <PropertyFields
                key={position}
                field={field}
                path={path}
                level={level}
                names={
                  new Set([...names].filter((name) => name !== field.name))
                }
                issues={view.issues.get(path) ?? []}
                readOnly={view.readOnly}
                onChange={(changed) => change(position, changed)}
                onRemove={() =>
                  onWrite(fields.filter((_, index) => index !== position))
                }
              >
                {holdsFields(field) ? (
                  <FieldList
                    view={view}
                    fields={innerFieldsOf(field)}
                    prefix={innerPrefix({ field, path })}
                    level={level + 1}
                    texts={innerTexts({ field, path })}
                    onWrite={(inner, typing) =>
                      change(position, {
                        field: withInnerFields({ field, fields: inner }),
                        typing,
                      })
                    }
                  />
                ) : null}
              </PropertyFields>
            );
          })}
        </ul>
      )}
      {view.readOnly ? null : (
        <AddField
          label={texts.add}
          refusal={addingRefusal({
            level,
            count: fields.length,
            total: view.total,
          })}
          onAdd={add}
        />
      )}
    </fieldset>
  );
}

export interface ItemStructureFieldsProps {
  readonly fields: readonly StructureField[];
  /** Os problemas de cada campo, pelo caminho dele. */
  readonly issues: ReadonlyMap<string, readonly ProcessIssue[]>;
  readonly readOnly: boolean;
  readonly onWrite: FieldsWriter;
}

/** Os campos da estrutura do item, em todos os níveis. */
export function ItemStructureFields({
  fields,
  issues,
  readOnly,
  onWrite,
}: Readonly<ItemStructureFieldsProps>) {
  return (
    <FieldList
      view={{ issues, total: countFields(fields), readOnly }}
      fields={fields}
      prefix=""
      level={1}
      texts={ROOT_TEXTS}
      onWrite={onWrite}
    />
  );
}
