import { CFormInput } from '@coreui/react';
import { useId, useState } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import { correlationName, keyUsage } from '../model/correlation';
import {
  changeCorrelationKey,
  removeCorrelationKey,
  withKeyProperty,
} from '../model/correlation-edits';
import type {
  CorrelationKey,
  CorrelationProperty,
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

interface KeyPropertiesProps {
  readonly correlationKey: CorrelationKey;
  readonly properties: readonly CorrelationProperty[];
  readonly readOnly: boolean;
  readonly onToggle: (propertyId: string, included: boolean) => void;
}

/** As propriedades do processo, com as da chave marcadas; a referência ao que não existe continua à vista. */
function KeyProperties({
  correlationKey,
  properties,
  readOnly,
  onToggle,
}: Readonly<KeyPropertiesProps>) {
  const baseId = useId();
  const chosen = new Set(correlationKey.correlationPropertyRefs);
  const known = new Set(properties.map((property) => property.id));
  const missing = [...chosen].filter((ref) => !known.has(ref));
  return (
    <fieldset className="mb-2">
      <legend className="fs-6">Propriedades da chave</legend>
      {properties.length === 0 ? (
        <p className="small text-body-secondary mb-0">
          Crie antes uma propriedade de correlação.
        </p>
      ) : null}
      {properties.map((property) => (
        <CheckField
          key={property.id}
          id={`${baseId}-${property.id}`}
          label={correlationName(property)}
          disabled={readOnly}
          checked={chosen.has(property.id)}
          onChange={(included) => onToggle(property.id, included)}
        />
      ))}
      {missing.map((ref) => (
        <CheckField
          key={ref}
          id={`${baseId}-${ref}`}
          label="Propriedade que não existe"
          disabled={readOnly}
          checked
          onChange={() => onToggle(ref, false)}
        />
      ))}
    </fieldset>
  );
}

export interface CorrelationKeyCardProps extends DefinitionsTabProps {
  readonly correlationKey: CorrelationKey;
}

/** Uma chave de correlação: nome, as propriedades que a formam e documentação. */
export function CorrelationKeyCard({
  correlationKey,
  declarations,
  issues,
  editor,
  readOnly,
}: Readonly<CorrelationKeyCardProps>) {
  const headingId = useId();
  const nameId = useId();
  const [refusal, setRefusal] = useState<string | null>(null);
  const { id } = correlationKey;
  const shownName = correlationName(correlationKey);

  function update(
    change: (current: CorrelationKey) => CorrelationKey,
    typing?: string,
  ) {
    editor.changeDeclarations({
      key: typing === undefined ? undefined : `correlation-key:${id}:${typing}`,
      update: (current) =>
        changeCorrelationKey({ declarations: current, id, change }),
    });
  }

  function remove() {
    const usage = keyUsage({ declarations, id });
    if (usage.length > 0) {
      setRefusal(inUseMessage(usage));
      return;
    }
    editor.changeDeclarations({
      update: (current) => removeCorrelationKey({ declarations: current, id }),
    });
  }

  return (
    <section aria-labelledby={headingId} className="border rounded p-3 mb-3">
      <h4 id={headingId} className="h6">
        {`Chave de correlação ${shownName}`}
      </h4>
      <CFormInput
        id={nameId}
        label="Nome"
        size="sm"
        className="mb-2"
        maxLength={CORRELATION_NAME_LIMIT}
        disabled={readOnly}
        value={correlationKey.name ?? ''}
        onChange={(event) => {
          const name = event.target.value || undefined;
          update((current) => ({ ...current, name }), 'name');
        }}
      />
      <KeyProperties
        correlationKey={correlationKey}
        properties={declarations.correlationProperties}
        readOnly={readOnly}
        onToggle={(propertyId, included) =>
          update((current) =>
            withKeyProperty({ key: current, propertyId, included }),
          )
        }
      />
      <DocumentationField
        element={correlationKey}
        readOnly={readOnly}
        onUpdate={(change) => update(change, 'documentation')}
      />
      <IssueList issues={declarationIssues(issues, id)} />
      <RemoveAction
        label="Remover chave"
        accessibleName={`Remover a chave de correlação ${shownName}`}
        refusal={refusal}
        readOnly={readOnly}
        onRemove={remove}
      />
    </section>
  );
}
