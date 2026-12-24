import { cilPlus, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import {
  addReusableDefinition,
  changeReusableDefinition,
  definitionUsage,
  removeReusableDefinition,
} from '../model/declaration-edits';
import {
  type ErrorDeclaration,
  type EventDefinition,
  reusableDefinitionLabel,
} from '../model/declarations';
import { declarationIssues } from '../model/issues';
import { IssueList } from '../properties/issue-list';
import { type DefinitionsTabProps, inUseMessage } from './definitions-types';
import { DocumentationField } from './documentation-field';

interface ErrorRefParams {
  readonly definition: EventDefinition;
  readonly errorRef: string;
}

// WHY: sem erro escolhido a definição não leva a referência, o que o documento lê como "qualquer erro".
function withErrorRef({ definition, errorRef }: ErrorRefParams) {
  const { errorRef: _previous, ...rest } = definition;
  return errorRef === '' ? rest : { ...rest, errorRef };
}

interface ErrorChoiceProps {
  readonly label: string;
  readonly errors: readonly ErrorDeclaration[];
  readonly value: string;
  readonly readOnly: boolean;
  readonly onChange: (errorRef: string) => void;
}

function ErrorChoice({
  label,
  errors,
  value,
  readOnly,
  onChange,
}: Readonly<ErrorChoiceProps>) {
  const id = useId();
  const stray = value !== '' && errors.every((error) => error.id !== value);
  return (
    <CFormSelect
      id={id}
      label={label}
      size="sm"
      className="mb-2"
      disabled={readOnly}
      value={value}
      onChange={(event) => onChange(event.target.value)}
    >
      <option value="">Qualquer erro</option>
      {errors.map((error) => (
        <option key={error.id} value={error.id}>
          {error.name || 'Erro sem nome'}
        </option>
      ))}
      {stray ? <option value={value}>Erro que não existe</option> : null}
    </CFormSelect>
  );
}

interface ReusableRowProps extends DefinitionsTabProps {
  readonly definition: EventDefinition;
}

function ReusableRow({
  definition,
  declarations,
  graph,
  issues,
  editor,
  readOnly,
}: Readonly<ReusableRowProps>) {
  const [refusal, setRefusal] = useState<string | null>(null);
  const label = reusableDefinitionLabel({
    declarations,
    definitionId: definition.id,
  });

  function update(
    change: (current: EventDefinition) => EventDefinition,
    typing?: string,
  ) {
    editor.changeDeclarations({
      key:
        typing === undefined
          ? undefined
          : `definition:${definition.id}:${typing}`,
      update: (current) =>
        changeReusableDefinition({
          declarations: current,
          id: definition.id,
          change,
        }),
    });
  }

  function remove() {
    const usage = definitionUsage({ graph, definitionId: definition.id });
    if (usage.length > 0) {
      setRefusal(inUseMessage(usage));
      return;
    }
    editor.changeDeclarations({
      update: (current) =>
        removeReusableDefinition({
          declarations: current,
          id: definition.id,
        }),
    });
  }

  return (
    <li aria-label={label} className="border rounded p-3 mb-2">
      <ErrorChoice
        label={label}
        errors={declarations.errors}
        value={definition.errorRef ?? ''}
        readOnly={readOnly}
        onChange={(errorRef) =>
          update((current) => withErrorRef({ definition: current, errorRef }))
        }
      />
      <DocumentationField
        element={definition}
        readOnly={readOnly}
        onUpdate={(change) => update(change, 'documentation')}
      />
      <IssueList issues={declarationIssues(issues, definition.id)} />
      {refusal === null ? null : (
        <p role="alert" className="small text-danger mb-2">
          {refusal}
        </p>
      )}
      {readOnly ? null : (
        <CButton
          color="danger"
          variant="ghost"
          size="sm"
          aria-label={`Remover: ${label}`}
          onClick={remove}
        >
          <CIcon icon={cilTrash} aria-hidden="true" className="me-1" />
          Remover definição
        </CButton>
      )}
    </li>
  );
}

/** As definições de evento que vários eventos do processo podem referir. */
export function ReusableDefinitions(props: Readonly<DefinitionsTabProps>) {
  const { declarations, editor, readOnly } = props;
  const headingId = useId();
  const definitions = declarations.eventDefinitions;
  if (readOnly && definitions.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={headingId} className="mt-4">
      <h3 id={headingId} className="h6">
        Definições reutilizáveis
      </h3>
      <p className="small text-body-secondary">
        Uma definição reutilizável pode ser referida por vários eventos, que
        passam a capturar ou lançar o mesmo erro.
      </p>
      {definitions.length === 0 ? null : (
        <ul className="list-unstyled">
          {definitions.map((definition) => (
            <ReusableRow
              key={definition.id}
              {...props}
              definition={definition}
            />
          ))}
        </ul>
      )}
      {readOnly ? null : (
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          onClick={() =>
            editor.changeDeclarations({
              update: (current) =>
                addReusableDefinition({
                  declarations: current,
                  id: editor.createId(),
                }),
            })
          }
        >
          <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
          Nova definição reutilizável
        </CButton>
      )}
    </section>
  );
}
