import { CFormInput } from '@coreui/react';
import { useId, useState } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import {
  addOperation,
  changeInterface,
  removeInterface,
  withOfferedInterface,
} from '../model/interface-edits';
import { operationUsage } from '../model/interface-usage';
import { type InterfaceDeclaration, serviceName } from '../model/interfaces';
import { declarationIssues } from '../model/issues';
import { IssueList } from '../properties/issue-list';
import { AddButton } from './add-button';
import {
  type DefinitionsTabProps,
  inUseMessage,
  SERVICE_NAME_LIMIT,
} from './definitions-types';
import { DocumentationField } from './documentation-field';
import { OperationCard } from './operation-card';
import { RemoveAction } from './remove-action';

export interface InterfaceCardProps extends DefinitionsTabProps {
  readonly declared: InterfaceDeclaration;
}

/** Uma interface de serviço: o nome, se o processo a oferece, as operações e a documentação. */
export function InterfaceCard({
  declared,
  ...props
}: Readonly<InterfaceCardProps>) {
  const headingId = useId();
  const nameId = useId();
  const offeredId = useId();
  const [refusal, setRefusal] = useState<string | null>(null);
  const { declarations, graph, issues, editor, readOnly } = props;
  const { id, operations } = declared;
  const shownName = serviceName(declared);

  function update(
    change: (current: InterfaceDeclaration) => InterfaceDeclaration,
    typing: string,
  ) {
    editor.changeDeclarations({
      key: `interface:${id}:${typing}`,
      update: (current) =>
        changeInterface({ declarations: current, id, change }),
    });
  }

  function remove() {
    const operationIds = operations.map((operation) => operation.id);
    const usage = operationUsage({ graph, declarations, operationIds });
    if (usage.length > 0) {
      setRefusal(inUseMessage(usage));
      return;
    }
    editor.changeDeclarations({
      update: (current) => removeInterface({ declarations: current, id }),
    });
  }

  return (
    <section aria-labelledby={headingId} className="border rounded p-3 mb-3">
      <h4 id={headingId} className="h6">{`Interface ${shownName}`}</h4>
      <CFormInput
        id={nameId}
        label="Nome da interface"
        size="sm"
        className="mb-2"
        maxLength={SERVICE_NAME_LIMIT}
        disabled={readOnly}
        value={declared.name}
        onChange={(event) => {
          const name = event.target.value;
          update((current) => ({ ...current, name }), 'name');
        }}
      />
      <CheckField
        id={offeredId}
        label="O próprio processo oferece esta interface"
        disabled={readOnly}
        checked={declarations.supportedInterfaceRefs.includes(id)}
        onChange={(offered) =>
          editor.changeDeclarations({
            update: (current) =>
              withOfferedInterface({ declarations: current, id, offered }),
          })
        }
      />
      <DocumentationField
        element={declared}
        label="Documentação da interface"
        readOnly={readOnly}
        onUpdate={(change) => update(change, 'documentation')}
      />
      <IssueList issues={declarationIssues(issues, id)} />
      {operations.map((operation) => (
        <OperationCard
          key={operation.id}
          {...props}
          interfaceId={id}
          operation={operation}
        />
      ))}
      {operations.length === 0 ? (
        <p className="small text-body-secondary">
          Nenhuma operação nesta interface.
        </p>
      ) : null}
      {readOnly ? null : (
        <AddButton
          label="Nova operação"
          onClick={() =>
            editor.changeDeclarations({
              update: (current) =>
                addOperation({
                  declarations: current,
                  interfaceId: id,
                  id: editor.createId(),
                }),
            })
          }
        />
      )}
      <RemoveAction
        label="Remover interface"
        accessibleName={`Remover a interface ${shownName}`}
        refusal={refusal}
        readOnly={readOnly}
        onRemove={remove}
      />
    </section>
  );
}
