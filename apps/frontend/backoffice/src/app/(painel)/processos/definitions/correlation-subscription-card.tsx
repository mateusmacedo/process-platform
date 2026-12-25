import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import {
  correlationName,
  subscriptionName,
  typeStructureRef,
} from '../model/correlation';
import {
  bindingRows,
  changeBinding,
  changeSubscription,
  freeKeys,
  type LooseBinding,
  looseBindings,
  removeSubscription,
  withBindingPath,
  withoutBinding,
  withSubscriptionKey,
} from '../model/correlation-subscription-edits';
import type { OfferedStep } from '../model/data-catalog';
import type {
  CorrelationSubscription,
  Declarations,
} from '../model/declarations';
import { declarationIssues, type ProcessIssue } from '../model/issues';
import { AvailableData } from '../properties/available-data';
import { IssueList } from '../properties/issue-list';
import { BindingFields } from './binding-fields';
import type { DefinitionsTabProps } from './definitions-types';
import { DocumentationField } from './documentation-field';
import { RemoveAction } from './remove-action';

const NO_PROCESS_DATA =
  'Nenhum bloco do processo principal oferece dados. Um bloco oferece os campos que tem, o caminho que seguiu ou as saídas do subprocesso.';

interface KeySelectProps {
  readonly subscription: CorrelationSubscription;
  readonly declarations: Declarations;
  readonly readOnly: boolean;
  readonly onChoose: (correlationKeyRef: string) => void;
}

/** A chave que a assinatura calcula: a dela e as que ainda não têm assinatura; a que não existe continua à vista. */
function KeySelect({
  subscription,
  declarations,
  readOnly,
  onChoose,
}: Readonly<KeySelectProps>) {
  const id = useId();
  const { correlationKeyRef } = subscription;
  const free = new Set(freeKeys(declarations));
  const offered = declarations.correlationKeys.filter(
    (key) => key.id === correlationKeyRef || free.has(key),
  );
  const known = offered.some((key) => key.id === correlationKeyRef);
  return (
    <CFormSelect
      id={id}
      label="Chave"
      size="sm"
      className="mb-2"
      disabled={readOnly}
      value={correlationKeyRef}
      onChange={(event) => onChoose(event.target.value)}
    >
      {offered.map((key) => (
        <option key={key.id} value={key.id}>
          {correlationName(key)}
        </option>
      ))}
      {known ? null : (
        <option value={correlationKeyRef}>Chave que não existe</option>
      )}
    </CFormSelect>
  );
}

interface LooseBindingsProps {
  readonly bindings: readonly LooseBinding[];
  readonly readOnly: boolean;
  readonly onRemove: (position: number) => void;
}

/** Os vínculos que a execução não usa e a validação recusa, para a pessoa poder tirá-los. */
function LooseBindings({
  bindings,
  readOnly,
  onRemove,
}: Readonly<LooseBindingsProps>) {
  const titleId = useId();
  if (bindings.length === 0) {
    return null;
  }
  return (
    <div className="mb-2">
      <p id={titleId} className="small fw-semibold mb-1">
        Vínculos que não valem
      </p>
      <ul
        className="list-unstyled small d-grid gap-1 mb-0"
        aria-labelledby={titleId}
      >
        {bindings.map(({ position, name, dataPath, repeated }) => (
          <li
            key={position}
            className="d-flex align-items-center justify-content-between gap-2"
          >
            <span className="text-break">
              {`${name}: `}
              <code>{dataPath || 'sem expressão'}</code>
              {repeated
                ? ', repetido (vale o primeiro)'
                : ', de uma propriedade que não é da chave'}
            </span>
            {readOnly ? null : (
              <CButton
                color="danger"
                variant="ghost"
                size="sm"
                aria-label={`Remover o vínculo que não vale de ${name}`}
                onClick={() => onRemove(position)}
              >
                <CIcon icon={cilTrash} aria-hidden="true" />
              </CButton>
            )}
          </li>
        ))}
      </ul>
    </div>
  );
}

export interface CorrelationSubscriptionCardProps extends DefinitionsTabProps {
  readonly subscription: CorrelationSubscription;
  /** Os dados do processo principal, que as expressões podem ler. */
  readonly steps: readonly OfferedStep[];
}

/** Uma assinatura de correlação: a chave, de qual dado do processo sai cada propriedade dela e a documentação. */
export function CorrelationSubscriptionCard({
  subscription,
  steps,
  declarations,
  issues,
  editor,
  readOnly,
}: Readonly<CorrelationSubscriptionCardProps>) {
  const headingId = useId();
  const { id } = subscription;
  const shownName = subscriptionName({ subscription, declarations });
  const rows = bindingRows({ subscription, declarations });
  const ownIssues = declarationIssues(issues, id);
  const issueOf = (propertyId: string) =>
    ownIssues.find((issue) => issue.itemId === `${id}.${propertyId}`);
  const onRows = new Set<ProcessIssue | undefined>(
    rows.map((row) => issueOf(row.propertyId)),
  );
  const structured = new Set(
    declarations.correlationProperties
      .filter((property) => typeStructureRef(property) !== undefined)
      .map((property) => property.id),
  );

  function update(
    change: (current: CorrelationSubscription) => CorrelationSubscription,
    typing?: string,
  ) {
    editor.changeDeclarations({
      key:
        typing === undefined
          ? undefined
          : `correlation-subscription:${id}:${typing}`,
      update: (current) =>
        changeSubscription({ declarations: current, id, change }),
    });
  }

  function write(propertyId: string, dataPath: string) {
    const bindingId = editor.createId();
    update(
      (current) =>
        withBindingPath({
          subscription: current,
          propertyId,
          id: bindingId,
          dataPath,
        }),
      `binding-${propertyId}`,
    );
  }

  return (
    <section aria-labelledby={headingId} className="border rounded p-3 mb-3">
      <h4 id={headingId} className="h6">
        {`Assinatura da chave ${shownName}`}
      </h4>
      <KeySelect
        subscription={subscription}
        declarations={declarations}
        readOnly={readOnly}
        onChoose={(correlationKeyRef) =>
          update((current) =>
            withSubscriptionKey({
              subscription: current,
              declarations,
              correlationKeyRef,
            }),
          )
        }
      />
      <fieldset className="mb-2">
        <legend className="fs-6">De onde sai cada propriedade</legend>
        {rows.length === 0 ? (
          <p className="small text-body-secondary mb-0">
            A chave ainda não tem propriedades: escolha-as no cartão dela.
          </p>
        ) : (
          <ul className="list-unstyled d-grid gap-2 mb-0">
            {rows.map((row) => (
              <BindingFields
                key={row.propertyId}
                row={row}
                structured={structured.has(row.propertyId)}
                issue={issueOf(row.propertyId)}
                readOnly={readOnly}
                onWrite={(dataPath) => write(row.propertyId, dataPath)}
                onDocument={(change) =>
                  update(
                    (current) =>
                      changeBinding({
                        subscription: current,
                        propertyId: row.propertyId,
                        change,
                      }),
                    `binding-documentation-${row.propertyId}`,
                  )
                }
              />
            ))}
          </ul>
        )}
      </fieldset>
      <LooseBindings
        bindings={looseBindings({ subscription, declarations })}
        readOnly={readOnly}
        onRemove={(position) =>
          update((current) =>
            withoutBinding({ subscription: current, position }),
          )
        }
      />
      {readOnly ? null : (
        <AvailableData
          steps={steps}
          inputs={[]}
          emptyText={NO_PROCESS_DATA}
          onPick={editor.pinDataKeys}
        />
      )}
      <DocumentationField
        element={subscription}
        readOnly={readOnly}
        onUpdate={(change) => update(change, 'documentation')}
      />
      <IssueList issues={ownIssues.filter((issue) => !onRows.has(issue))} />
      <RemoveAction
        label="Remover assinatura"
        accessibleName={`Remover a assinatura da chave ${shownName}`}
        refusal={null}
        readOnly={readOnly}
        onRemove={() =>
          editor.changeDeclarations({
            update: (current) =>
              removeSubscription({ declarations: current, id }),
          })
        }
      />
    </section>
  );
}
