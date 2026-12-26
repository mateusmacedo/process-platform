import { cilPlus, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import { FIELD_LABEL } from '../model/conversion';
import {
  addReusableDefinition,
  changeReusableDefinition,
  definitionUsage,
  removeReusableDefinition,
} from '../model/declaration-edits';
import type {
  DeclaredEventDefinition,
  EventDeclaration,
  EventDefinition,
  EventDefinitionType,
} from '../model/declarations';
import {
  declaredOfType,
  definitionRef,
  EVENT_TYPE_SPECS,
  reusableDefinitionLabel,
  withDefinitionRef,
} from '../model/event-types';
import { declarationIssues } from '../model/issues';
import { withMessageOperation } from '../model/operation-choice';
import { DefinitionOperation } from '../properties/definition-operation';
import { IssueList } from '../properties/issue-list';
import { DECLARATION_TEXTS } from './declaration-texts';
import { type DefinitionsTabProps, inUseMessage } from './definitions-types';
import { DocumentationField } from './documentation-field';

interface DeclarationChoiceProps {
  readonly type: EventDefinitionType;
  readonly label: string;
  readonly declared: readonly EventDeclaration[];
  readonly value: string;
  readonly readOnly: boolean;
  readonly onChange: (ref: string) => void;
}

function DeclarationChoice({
  type,
  label,
  declared,
  value,
  readOnly,
  onChange,
}: Readonly<DeclarationChoiceProps>) {
  const id = useId();
  const spec = EVENT_TYPE_SPECS[type];
  const stray = value !== '' && declared.every((item) => item.id !== value);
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
      <option value="">{spec.anyOption}</option>
      {declared.map((declaration) => (
        <option key={declaration.id} value={declaration.id}>
          {declaration.name || spec.unnamedOption}
        </option>
      ))}
      {stray ? <option value={value}>{spec.missingOption}</option> : null}
    </CFormSelect>
  );
}

interface ReusableRowProps extends DefinitionsTabProps {
  readonly definition: DeclaredEventDefinition;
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

  function chooseOperation(operationRef: string | undefined) {
    update((current) =>
      current.type === 'message'
        ? withMessageOperation({
            definition: current,
            operationRef,
            sends: false,
            declarations,
          })
        : current,
    );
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
      <DeclarationChoice
        type={definition.type}
        label={label}
        declared={declaredOfType(declarations, definition.type)}
        value={definitionRef(definition) ?? ''}
        readOnly={readOnly}
        onChange={(ref) =>
          update((current) => withDefinitionRef(current, ref || undefined))
        }
      />
      {definition.type === 'message' ? (
        <DefinitionOperation
          label={FIELD_LABEL.operationRef}
          definition={definition}
          declarations={declarations}
          disabled={readOnly}
          onChoose={chooseOperation}
        />
      ) : null}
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

export interface ReusableDefinitionsProps extends DefinitionsTabProps {
  readonly type: EventDefinitionType;
}

/** As definições de evento do tipo, que vários eventos do processo podem referir. */
export function ReusableDefinitions({
  type,
  ...props
}: Readonly<ReusableDefinitionsProps>) {
  const { declarations, editor, readOnly } = props;
  const headingId = useId();
  const definitions = declarations.eventDefinitions.filter(
    (definition): definition is DeclaredEventDefinition =>
      definition.type === type,
  );
  if (readOnly && definitions.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={headingId} className="mt-4">
      <h3 id={headingId} className="h6">
        Definições reutilizáveis
      </h3>
      <p className="small text-body-secondary">
        {`Uma definição reutilizável pode ser referida por vários eventos, que passam a capturar ou lançar ${DECLARATION_TEXTS[type].same}.`}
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
                  type,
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
