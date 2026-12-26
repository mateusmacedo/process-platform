import { useId } from 'react';

import type { FieldInputValue, StepField } from '@/shared/process/fields';
import { ListFieldInput } from '@/shared/process/list-field-input';
import {
  AddItemButton,
  RemoveItemButton,
} from '@/shared/process/list-item-buttons';

import type { PropertyType } from './model/declarations';
import type { ListItem, StructureField } from './model/structure-fields';
import { fieldTitle } from './model/structure-paths';
import {
  type PayloadValuesParams,
  type TypedItem,
  type TypedPayload,
  type TypedValue,
  typedFields,
  typedItems,
  typedLines,
  withChangedItem,
  withNewItem,
} from './model/typed-payload';
import { FieldInput } from './simulation-field-input';

/** O controle de um valor: o texto digitado ou a marca da caixa. */
function typedSimple(
  value: TypedValue | FieldInputValue | undefined,
): string | boolean {
  return typeof value === 'string' ? value : value === true;
}

interface TypedInputProps {
  readonly id: string;
  readonly value: TypedValue | undefined;
  readonly onChange: (value: TypedValue) => void;
}

interface SimpleInputProps extends TypedInputProps {
  readonly label: string;
  readonly type: PropertyType;
  readonly options: readonly string[];
  readonly required: boolean;
}

/** Um valor simples, no mesmo controle do campo de uma etapa. */
function SimpleInput({
  id,
  label,
  type,
  options,
  required,
  value,
  onChange,
}: Readonly<SimpleInputProps>) {
  const field: StepField = {
    id,
    label,
    type: type === 'boolean' ? 'checkbox' : type,
    required,
    options,
  };
  return (
    <FieldInput
      id={id}
      field={field}
      value={typedSimple(value)}
      onChange={(typed) => onChange(typedSimple(typed))}
    />
  );
}

interface GroupInputProps extends TypedInputProps {
  readonly label: string;
  readonly fields: readonly StructureField[];
}

/** Os campos de um grupo, cercados pelo nome dele. */
function GroupInput({
  id,
  label,
  fields,
  value,
  onChange,
}: Readonly<GroupInputProps>) {
  return (
    <fieldset className="border rounded p-2">
      <legend className="float-none w-auto px-1 fs-6 mb-0">{label}</legend>
      <div className="d-grid gap-2">
        <FieldInputs
          id={id}
          fields={fields}
          typed={typedFields(value)}
          onType={(typed) => onChange({ kind: 'group', fields: typed })}
        />
      </div>
    </fieldset>
  );
}

interface ItemsInputProps extends TypedInputProps {
  readonly label: string;
  readonly item: ListItem;
}

/** Um item da lista: os campos do grupo ou o valor simples. */
function ItemInput({
  id,
  label,
  item,
  value,
  onChange,
}: Readonly<ItemsInputProps>) {
  const shared = { id, label, value, onChange };
  return item.type === 'group' ? (
    <GroupInput {...shared} fields={item.fields} />
  ) : (
    <SimpleInput
      {...shared}
      type={item.type}
      options={item.options}
      required={false}
    />
  );
}

/** A lista de grupos, de opções ou de caixas: acrescentar e tirar itens, até o teto da lista. */
function ItemsInput({
  id,
  label,
  item,
  value,
  onChange,
}: Readonly<ItemsInputProps>) {
  const items = typedItems(value);
  const change = (next: readonly TypedItem[]) =>
    onChange({ kind: 'items', items: next });
  return (
    <fieldset>
      <legend className="form-label fs-6 mb-1">{label}</legend>
      {items.length === 0 ? (
        <p className="small text-body-secondary mb-1">Nenhum item.</p>
      ) : (
        <ol className="list-unstyled d-grid gap-2 mb-1">
          {items.map(({ key, value: typed }, index) => (
            <li key={key} className="d-flex align-items-start gap-1">
              <div className="flex-grow-1">
                <ItemInput
                  id={`${id}-${key}`}
                  label={`${label}, item ${index + 1}`}
                  item={item}
                  value={typed}
                  onChange={(next) =>
                    change(
                      withChangedItem({ items, changed: { key, value: next } }),
                    )
                  }
                />
              </div>
              <RemoveItemButton
                label={label}
                position={index + 1}
                onRemove={() =>
                  change(items.filter((current) => current.key !== key))
                }
              />
            </li>
          ))}
        </ol>
      )}
      <AddItemButton
        count={items.length}
        onAdd={() => change(withNewItem(items))}
      />
    </fieldset>
  );
}

/** NOTE: a lista de texto, número ou data usa a mesma entrada do campo de lista de uma etapa. */
function ListInput(props: Readonly<ItemsInputProps>) {
  const { label, item, value, onChange } = props;
  switch (item.type) {
    case 'text':
    case 'number':
    case 'date':
      return (
        <ListFieldInput
          label={label}
          itemType={item.type}
          initial={typedLines(value)}
          onChange={(lines) => onChange({ kind: 'lines', lines })}
        />
      );
    default:
      return <ItemsInput {...props} />;
  }
}

interface FieldInputProps extends TypedInputProps {
  readonly field: StructureField;
}

function StructureFieldInput({ field, ...shared }: Readonly<FieldInputProps>) {
  const title = fieldTitle(field);
  const label = field.required ? `${title} (obrigatório)` : title;
  switch (field.type) {
    case 'group':
      return <GroupInput {...shared} label={label} fields={field.fields} />;
    case 'list':
      return <ListInput {...shared} label={label} item={field.item} />;
    default:
      return (
        <SimpleInput
          {...shared}
          label={title}
          type={field.type}
          options={field.options}
          required={field.required}
        />
      );
  }
}

export interface PayloadInputsProps extends PayloadValuesParams {
  readonly onType: (typed: TypedPayload) => void;
}

interface FieldInputsProps extends PayloadInputsProps {
  readonly id: string;
}

function FieldInputs({
  id,
  fields,
  typed,
  onType,
}: Readonly<FieldInputsProps>) {
  return (
    <>
      {fields.map((field) => (
        <StructureFieldInput
          key={field.name}
          id={`${id}-${field.name}`}
          field={field}
          value={typed[field.name]}
          onChange={(value) => onType({ ...typed, [field.name]: value })}
        />
      ))}
    </>
  );
}

/** Uma entrada por campo da carga, no tipo dele, inclusive os de dentro de um grupo e os itens de uma lista. */
export function PayloadInputs(props: Readonly<PayloadInputsProps>) {
  const id = useId();
  return <FieldInputs id={id} {...props} />;
}
