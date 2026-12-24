import { CButton, CFormInput } from '@coreui/react';
import { useId, useState } from 'react';
import type {
  OpenStep,
  SimulationAnswer,
} from '@/shared/api/process-simulation-contract';
import type { FieldInputValue, StepField } from '@/shared/process/fields';
import {
  type Declarations,
  type ItemProperty,
  propertiesOf,
} from './model/declarations';
import { FieldInput } from './simulation-field-input';

/** Os códigos dos erros declarados, para a pessoa escolher o que a atividade devolveria. */
function errorCodes(declarations: Declarations): readonly string[] {
  const codes = new Set<string>();
  for (const error of declarations.errors) {
    if (error.errorCode) {
      codes.add(error.errorCode);
    }
  }
  return [...codes];
}

interface CodeParams {
  readonly declarations: Declarations;
  readonly code: string;
}

/** Os campos da carga do primeiro erro declarado com o código e uma estrutura. */
function payloadProperties(params: CodeParams): readonly ItemProperty[] {
  const { declarations, code } = params;
  for (const error of declarations.errors) {
    const item = declarations.itemDefinitions.find(
      (candidate) => candidate.id === error.structureRef,
    );
    if (error.errorCode === code && item !== undefined) {
      return propertiesOf(item);
    }
  }
  return [];
}

function fieldOf(property: ItemProperty): StepField {
  return {
    id: property.name,
    label: property.title || property.name,
    type: property.type === 'boolean' ? 'checkbox' : property.type,
    required: property.required,
    options: property.options,
  };
}

interface ValuesParams {
  readonly properties: readonly ItemProperty[];
  readonly typed: Readonly<Record<string, FieldInputValue>>;
}

/** A carga no tipo de cada campo, como o `process` a confere; o campo em branco fica de fora. */
function payloadValues(params: ValuesParams): Record<string, unknown> {
  const { properties, typed } = params;
  const values: Record<string, unknown> = {};
  for (const property of properties) {
    const value = typed[property.name];
    if (property.type === 'boolean') {
      values[property.name] = value === true;
    } else if (typeof value === 'string' && value !== '') {
      values[property.name] =
        property.type === 'number' ? Number(value) : value;
    }
  }
  return values;
}

export interface ActivityFailureProps {
  readonly open: OpenStep;
  readonly busy: boolean;
  readonly declarations: Declarations;
  readonly onAct: (answer: SimulationAnswer) => void;
}

/** A falha definitiva da atividade: o código que a borda captura e os dados que o erro leva. */
export function ActivityFailure({
  open,
  busy,
  declarations,
  onAct,
}: Readonly<ActivityFailureProps>) {
  const id = useId();
  const [code, setCode] = useState('');
  const [typed, setTyped] = useState<Readonly<Record<string, FieldInputValue>>>(
    {},
  );
  const trimmed = code.trim();
  const properties = payloadProperties({ declarations, code: trimmed });

  function fail() {
    const values = payloadValues({ properties, typed });
    onAct({
      type: 'activity-failed',
      step: open.step,
      token: open.token,
      code: trimmed,
      ...(properties.length > 0 && { values }),
    });
  }

  return (
    <details>
      <summary className="small">Falha da atividade</summary>
      <div className="d-grid gap-2 pt-2">
        <CFormInput
          id={`${id}-code`}
          size="sm"
          label="Código da falha"
          list={`${id}-codes`}
          className="font-monospace"
          value={code}
          onChange={(event) => setCode(event.target.value)}
        />
        <datalist id={`${id}-codes`}>
          {errorCodes(declarations).map((option) => (
            <option key={option} value={option} />
          ))}
        </datalist>
        {properties.map((property) => (
          <FieldInput
            key={property.name}
            id={`${id}-${property.name}`}
            field={fieldOf(property)}
            value={typed[property.name]}
            onChange={(value) =>
              setTyped((current) => ({ ...current, [property.name]: value }))
            }
          />
        ))}
        <CButton
          size="sm"
          color="danger"
          variant="outline"
          type="button"
          disabled={busy || trimmed === ''}
          onClick={fail}
        >
          Informar falha
        </CButton>
      </div>
    </details>
  );
}
