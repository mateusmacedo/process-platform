import { CFormInput, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import type {
  ErrorDeclaration,
  MessageDeclaration,
} from '../model/declarations';
import { EVENT_TYPE_SPECS } from '../model/event-types';
import {
  changeOperation,
  removeOperation,
  withOperationError,
} from '../model/interface-edits';
import { operationUsage } from '../model/interface-usage';
import { type OperationDeclaration, serviceName } from '../model/interfaces';
import { declarationIssues } from '../model/issues';
import { IssueList } from '../properties/issue-list';
import {
  type DefinitionsTabProps,
  inUseMessage,
  SERVICE_NAME_LIMIT,
} from './definitions-types';
import { DocumentationField } from './documentation-field';
import { OperationTransport } from './operation-transport';
import { ReferenceChecks } from './reference-checks';
import { RemoveAction } from './remove-action';

const MESSAGE = EVENT_TYPE_SPECS.message;
const ERROR = EVENT_TYPE_SPECS.error;

interface MessageSelectProps {
  readonly label: string;
  /** O texto da opção sem mensagem. */
  readonly noneOption: string;
  readonly messages: readonly MessageDeclaration[];
  readonly value: string;
  readonly readOnly: boolean;
  readonly onChange: (messageRef: string) => void;
}

/** Uma mensagem do processo; a referência à que não existe continua à vista. */
function MessageSelect({
  label,
  noneOption,
  messages,
  value,
  readOnly,
  onChange,
}: Readonly<MessageSelectProps>) {
  const id = useId();
  const stray = value !== '' && messages.every((item) => item.id !== value);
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
      <option value="">{noneOption}</option>
      {messages.map((message) => (
        <option key={message.id} value={message.id}>
          {message.name || MESSAGE.unnamedOption}
        </option>
      ))}
      {stray ? <option value={value}>{MESSAGE.missingOption}</option> : null}
    </CFormSelect>
  );
}

function errorLabel({ name, errorCode }: ErrorDeclaration): string {
  const shown = name || ERROR.unnamedOption;
  return errorCode ? `${shown} (${errorCode})` : shown;
}

export interface OperationCardProps extends DefinitionsTabProps {
  readonly interfaceId: string;
  readonly operation: OperationDeclaration;
}

/** Uma operação da interface: o nome, a mensagem que recebe, a que devolve, os erros e a documentação. */
export function OperationCard({
  interfaceId,
  operation,
  declarations,
  graph,
  issues,
  editor,
  readOnly,
}: Readonly<OperationCardProps>) {
  const headingId = useId();
  const nameId = useId();
  const [refusal, setRefusal] = useState<string | null>(null);
  const { id } = operation;
  const shownName = serviceName(operation);
  const { messages, errors } = declarations;

  function update(
    change: (current: OperationDeclaration) => OperationDeclaration,
    typing?: string,
  ) {
    editor.changeDeclarations({
      key: typing === undefined ? undefined : `operation:${id}:${typing}`,
      update: (current) =>
        changeOperation({ declarations: current, interfaceId, id, change }),
    });
  }

  function remove() {
    const usage = operationUsage({ graph, declarations, operationIds: [id] });
    if (usage.length > 0) {
      setRefusal(inUseMessage(usage));
      return;
    }
    editor.changeDeclarations({
      update: (current) =>
        removeOperation({ declarations: current, interfaceId, id }),
    });
  }

  return (
    <section aria-labelledby={headingId} className="border rounded p-3 mb-2">
      <h5 id={headingId} className="h6">{`Operação ${shownName}`}</h5>
      <OperationTransport declarations={declarations} operation={operation} />
      <CFormInput
        id={nameId}
        label="Nome da operação"
        size="sm"
        className="mb-2"
        maxLength={SERVICE_NAME_LIMIT}
        disabled={readOnly}
        value={operation.name}
        onChange={(event) => {
          const name = event.target.value;
          update((current) => ({ ...current, name }), 'name');
        }}
      />
      <MessageSelect
        label="Mensagem de entrada"
        noneOption="Escolha a mensagem que a operação recebe"
        messages={messages}
        value={operation.inMessageRef}
        readOnly={readOnly}
        onChange={(inMessageRef) =>
          update((current) => ({ ...current, inMessageRef }))
        }
      />
      <MessageSelect
        label="Mensagem de resposta (opcional)"
        noneOption="Nenhuma: a operação não responde"
        messages={messages}
        value={operation.outMessageRef ?? ''}
        readOnly={readOnly}
        onChange={(ref) =>
          update((current) => ({ ...current, outMessageRef: ref || undefined }))
        }
      />
      <ReferenceChecks
        legend="Erros que a operação pode devolver"
        empty="O processo não tem erro definido. Crie na aba Erros o que a operação pode devolver."
        options={errors.map((error) => ({
          id: error.id,
          label: errorLabel(error),
        }))}
        chosen={operation.errorRefs}
        missingLabel={ERROR.missingOption}
        readOnly={readOnly}
        onToggle={(errorId, included) =>
          update((current) =>
            withOperationError({ operation: current, errorId, included }),
          )
        }
      />
      <DocumentationField
        element={operation}
        readOnly={readOnly}
        onUpdate={(change) => update(change, 'documentation')}
      />
      <IssueList issues={declarationIssues(issues, id)} />
      <RemoveAction
        label="Remover operação"
        accessibleName={`Remover a operação ${shownName}`}
        refusal={refusal}
        readOnly={readOnly}
        onRemove={remove}
      />
    </section>
  );
}
