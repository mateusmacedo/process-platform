import { CButton, CFormInput, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import { isDataKey } from '@/shared/process/data-keys';

import { useDeclarations } from '../declarations-context';
import { kindOf } from '../model/block-specs';
import { FIELD_LABEL } from '../model/conversion';
import { propertiesOf } from '../model/declarations';
import { EVENT_TYPE_SPECS, messageStructure } from '../model/event-types';
import type { ProcessIssue } from '../model/issues';
import {
  messageChange,
  sentByPlatform,
  withoutInput,
} from '../model/message-tasks';
import type { ProcessNode } from '../process-graph';
import { KEY_FORMAT_HELP } from './data-fields';
import { blockIssue, itemIssue } from './expression-input';
import { MessageCriterionNote } from './message-criterion-note';
import { NewDeclarationForm } from './new-declaration-form';
import type { PanelCommands } from './panel-commands';
import { type PayloadRow, PayloadRows } from './payload-rows';

const MESSAGE = EVENT_TYPE_SPECS.message;
const NO_MESSAGE = 'Sem mensagem: o bloco executa uma atividade';

/** Os problemas que a validação do `process` prende à escolha da mensagem. */
const CHOICE_CODES = [
  'missing-message-reference',
  'unknown-message',
  'message-with-activity',
];

const KEY_CODES = [
  'data-key-format',
  'data-key-repeated',
  'event-output-without-structure',
];

const MAPPING_CODES = [
  'payload-blank',
  'payload-expression',
  'repeated-payload-property',
];

export interface MessageFieldsProps {
  readonly node: ProcessNode;
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommands;
}

/** A mensagem declarada que a tarefa envia ou espera, com o atalho para criar uma nova. */
function MessageChoice({
  node,
  issues,
  commands,
}: Readonly<MessageFieldsProps>) {
  const id = useId();
  const noteId = useId();
  const [creating, setCreating] = useState(false);
  const declarations = useDeclarations();
  const { data } = node;
  const value = data.messageRef ?? '';
  const { messages } = declarations;
  const stray = value !== '' && messages.every((item) => item.id !== value);
  const issue = blockIssue({ issues, codes: CHOICE_CODES, nodeId: node.id });
  const sends = kindOf(node) === 'send-message';

  function choose(messageRef: string | undefined) {
    commands.updateBlock({
      nodeId: node.id,
      patch: messageChange({ node, messageRef, declarations }),
      typing: null,
    });
  }

  return (
    <div className="mb-3">
      <CFormSelect
        id={id}
        label={FIELD_LABEL.messageRef}
        aria-describedby={issue ? noteId : undefined}
        aria-invalid={issue ? true : undefined}
        invalid={issue !== undefined}
        value={value}
        onChange={(event) => choose(event.target.value || undefined)}
      >
        <option value="">{sends ? NO_MESSAGE : MESSAGE.chooseOption}</option>
        {messages.map((message) => (
          <option key={message.id} value={message.id}>
            {message.name || MESSAGE.unnamedOption}
          </option>
        ))}
        {stray ? <option value={value}>{MESSAGE.missingOption}</option> : null}
      </CFormSelect>
      {issue ? (
        <div id={noteId} className="invalid-feedback d-block">
          {issue.message}
        </div>
      ) : null}
      {sentByPlatform(node) && data.activityType !== undefined ? (
        <CButton
          color="link"
          size="sm"
          className="p-0 d-block"
          onClick={() => choose(value)}
        >
          Ficar só com a mensagem
        </CButton>
      ) : null}
      {creating ? (
        <NewDeclarationForm
          type="message"
          codeRequired={false}
          onCancel={() => setCreating(false)}
          onCreate={({ name, code }) => {
            commands.createDeclarationFor({
              nodeId: node.id,
              type: 'message',
              name,
              code,
            });
            setCreating(false);
          }}
        />
      ) : (
        <CButton
          color="link"
          size="sm"
          className="p-0"
          onClick={() => setCreating(true)}
        >
          {MESSAGE.createButton}
        </CButton>
      )}
    </div>
  );
}

/** A expressão de cada campo da mensagem enviada. */
function SentData({ node, issues, commands }: Readonly<MessageFieldsProps>) {
  const declarations = useDeclarations();
  const { data } = node;
  const { messageRef, inputMappings = [] } = data;
  const item = messageStructure({ messageRef, declarations });
  const properties = item === undefined ? [] : propertiesOf(item);

  function issueOf({ property, mapping }: PayloadRow) {
    const missing = itemIssue({
      issues,
      codes: ['missing-payload-property'],
      nodeId: node.id,
      itemId: property.name,
    });
    return mapping === undefined
      ? missing
      : itemIssue({
          issues,
          codes: MAPPING_CODES,
          nodeId: node.id,
          itemId: mapping.id,
        });
  }

  return (
    <fieldset className="mb-3">
      <legend className="fs-6 fw-semibold">Dados da mensagem</legend>
      {properties.length === 0 ? (
        <p className="small text-body-secondary mb-0">
          A mensagem não leva dados. A estrutura dela se escolhe em Definições.
        </p>
      ) : null}
      <PayloadRows
        properties={properties}
        mappings={inputMappings}
        owner="da mensagem"
        issueOf={issueOf}
        onWrite={(property, expression) =>
          commands.setActivityInput({
            nodeId: node.id,
            key: property.name,
            expression,
          })
        }
        onRemove={(mapping) =>
          commands.updateBlock({
            nodeId: node.id,
            patch: withoutInput(data, mapping.id),
            typing: null,
          })
        }
      />
    </fieldset>
  );
}

/** A chave com que as etapas seguintes leem os dados recebidos; sem ela, eles não saem da tarefa. */
function ReceivedKey({ node, issues, commands }: Readonly<MessageFieldsProps>) {
  const id = useId();
  const noteId = useId();
  const declarations = useDeclarations();
  const { messageRef, outputKey } = node.data;
  const item = messageStructure({ messageRef, declarations });
  if (item === undefined && outputKey === undefined) {
    return null;
  }
  const key = outputKey ?? '';
  const invalid = key.trim() !== '' && !isDataKey(key.trim());
  const issue = blockIssue({ issues, codes: KEY_CODES, nodeId: node.id });
  const first = item === undefined ? undefined : propertiesOf(item)[0]?.name;
  const example =
    isDataKey(key) && first !== undefined
      ? ` Eles ficam em etapas.${key}.${first}.`
      : '';
  const help = invalid
    ? KEY_FORMAT_HELP
    : `As etapas seguintes leem os dados da mensagem por esta chave; sem ela, eles não saem da tarefa.${example}`;
  return (
    <div className="mb-3">
      <CFormInput
        id={id}
        label={`${FIELD_LABEL.outputKey} (opcional)`}
        className="font-monospace"
        aria-describedby={noteId}
        aria-invalid={invalid ? true : undefined}
        invalid={invalid}
        spellCheck={false}
        autoCapitalize="none"
        value={key}
        onChange={(event) =>
          commands.updateBlock({
            nodeId: node.id,
            patch: { outputKey: event.target.value || undefined },
          })
        }
      />
      <div
        id={noteId}
        className={invalid ? 'invalid-feedback d-block' : 'form-text'}
      >
        {issue?.message ?? help}
      </div>
    </div>
  );
}

/**
 * A mensagem de uma tarefa: a que o envio leva, com a expressão de cada campo quando é a plataforma que a publica, ou a que
 * a tarefa de recebimento espera, com o critério que a faz chegar a ela e a chave dos dados recebidos.
 */
export function MessageFields(props: Readonly<MessageFieldsProps>) {
  const { node } = props;
  const declarations = useDeclarations();
  const { messageRef } = node.data;
  const sends = kindOf(node) === 'send-message';
  return (
    <>
      <MessageChoice {...props} />
      {sentByPlatform(node) ? <SentData {...props} /> : null}
      {sends ? null : (
        <>
          <MessageCriterionNote
            messageRef={messageRef}
            declarations={declarations}
          />
          <ReceivedKey {...props} />
        </>
      )}
    </>
  );
}
