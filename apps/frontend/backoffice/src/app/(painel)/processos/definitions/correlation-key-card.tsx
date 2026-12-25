import { CFormInput } from '@coreui/react';
import { useId, useState } from 'react';

import { correlationName, keyUsage } from '../model/correlation';
import {
  changeCorrelationKey,
  removeCorrelationKey,
  withKeyProperty,
} from '../model/correlation-edits';
import type { CorrelationKey } from '../model/declarations';
import { declarationIssues } from '../model/issues';
import { IssueList } from '../properties/issue-list';
import {
  CORRELATION_NAME_LIMIT,
  type DefinitionsTabProps,
  inUseMessage,
} from './definitions-types';
import { DocumentationField } from './documentation-field';
import { ReferenceChecks } from './reference-checks';
import { RemoveAction } from './remove-action';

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
      <ReferenceChecks
        legend="Propriedades da chave"
        empty="Crie antes uma propriedade de correlação."
        options={declarations.correlationProperties.map((property) => ({
          id: property.id,
          label: correlationName(property),
        }))}
        chosen={correlationKey.correlationPropertyRefs}
        missingLabel="Propriedade que não existe"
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
