import { CFormInput, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import {
  correlationName,
  isSimpleKeyType,
  propertyUsage,
  SIMPLE_KEY_TYPE_LABEL,
  SIMPLE_KEY_TYPES,
  typeStructureRef,
} from '../model/correlation';
import {
  changeCorrelationProperty,
  removeCorrelationProperty,
} from '../model/correlation-edits';
import type {
  CorrelationProperty,
  ItemDefinition,
} from '../model/declarations';
import { declarationIssues } from '../model/issues';
import { IssueList } from '../properties/issue-list';
import {
  CORRELATION_NAME_LIMIT,
  type DefinitionsTabProps,
  inUseMessage,
} from './definitions-types';
import { DocumentationField } from './documentation-field';
import { RemoveAction } from './remove-action';
import {
  expressionItemId,
  RetrievalExpressions,
} from './retrieval-expressions';

interface KeyTypeSelectProps {
  readonly property: CorrelationProperty;
  readonly items: readonly ItemDefinition[];
  readonly readOnly: boolean;
  readonly onChange: (type: string | undefined) => void;
}

/** O tipo do valor: um simples ou uma estrutura do processo que não seja coleção; o que não serve continua à vista. */
function KeyTypeSelect({
  property,
  items,
  readOnly,
  onChange,
}: Readonly<KeyTypeSelectProps>) {
  const id = useId();
  const structureRef = typeStructureRef(property);
  const offered = items.filter(
    (item) => item.collection !== true && !isSimpleKeyType(item.id),
  );
  const stray =
    structureRef !== undefined &&
    offered.every((item) => item.id !== structureRef);
  return (
    <CFormSelect
      id={id}
      label="Tipo"
      size="sm"
      className="mb-2"
      disabled={readOnly}
      value={property.type ?? ''}
      onChange={(event) => onChange(event.target.value || undefined)}
    >
      <option value="">Qualquer valor simples</option>
      {SIMPLE_KEY_TYPES.map((type) => (
        <option key={type} value={type}>
          {SIMPLE_KEY_TYPE_LABEL[type]}
        </option>
      ))}
      {offered.map((item) => (
        <option key={item.id} value={item.id}>
          {`Estrutura ${item.id}`}
        </option>
      ))}
      {stray ? (
        <option value={structureRef}>{`${structureRef} (inválido)`}</option>
      ) : null}
    </CFormSelect>
  );
}

export interface CorrelationPropertyCardProps extends DefinitionsTabProps {
  readonly property: CorrelationProperty;
}

/** Uma propriedade de correlação: nome, tipo, a expressão que tira o valor de cada mensagem e documentação. */
export function CorrelationPropertyCard({
  property,
  declarations,
  issues,
  editor,
  readOnly,
}: Readonly<CorrelationPropertyCardProps>) {
  const headingId = useId();
  const nameId = useId();
  const [refusal, setRefusal] = useState<string | null>(null);
  const { id } = property;
  const shownName = correlationName(property);
  const onRows = new Set(
    property.retrievalExpressions.map((expression) =>
      expressionItemId({ property, expression }),
    ),
  );
  const ownIssues = declarationIssues(issues, id).filter(
    (issue) => !onRows.has(issue.itemId ?? ''),
  );

  function update(
    change: (current: CorrelationProperty) => CorrelationProperty,
    typing?: string,
  ) {
    editor.changeDeclarations({
      key:
        typing === undefined
          ? undefined
          : `correlation-property:${id}:${typing}`,
      update: (current) =>
        changeCorrelationProperty({ declarations: current, id, change }),
    });
  }

  function remove() {
    const usage = propertyUsage({ declarations, id });
    if (usage.length > 0) {
      setRefusal(inUseMessage(usage));
      return;
    }
    editor.changeDeclarations({
      update: (current) =>
        removeCorrelationProperty({ declarations: current, id }),
    });
  }

  return (
    <section aria-labelledby={headingId} className="border rounded p-3 mb-3">
      <h4 id={headingId} className="h6">
        {`Propriedade de correlação ${shownName}`}
      </h4>
      <CFormInput
        id={nameId}
        label="Nome"
        size="sm"
        className="mb-2"
        maxLength={CORRELATION_NAME_LIMIT}
        disabled={readOnly}
        value={property.name ?? ''}
        onChange={(event) => {
          const name = event.target.value || undefined;
          update((current) => ({ ...current, name }), 'name');
        }}
      />
      <KeyTypeSelect
        property={property}
        items={declarations.itemDefinitions}
        readOnly={readOnly}
        onChange={(type) => update((current) => ({ ...current, type }))}
      />
      <RetrievalExpressions
        property={property}
        declarations={declarations}
        issues={issues}
        readOnly={readOnly}
        createId={editor.createId}
        onUpdate={update}
      />
      <DocumentationField
        element={property}
        readOnly={readOnly}
        onUpdate={(change) => update(change, 'documentation')}
      />
      <IssueList issues={ownIssues} />
      <RemoveAction
        label="Remover propriedade"
        accessibleName={`Remover a propriedade de correlação ${shownName}`}
        refusal={refusal}
        readOnly={readOnly}
        onRemove={remove}
      />
    </section>
  );
}
