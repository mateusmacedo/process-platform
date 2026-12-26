import { CAlert, CButton } from '@coreui/react';
import { useId } from 'react';

import { isStartEventKind } from '@/shared/process/start-text';

import { definitionsOf } from '../model/declarations';
import {
  convertedTrigger,
  isPlainStart,
  newStartEvent,
  oldTriggerText,
  type StartChoice,
  startChoice,
  withoutOldTrigger,
  withoutTrigger,
  withStartEvent,
} from '../model/start-trigger';
import { applyDefinitionStep, applyStep, type EventBlock } from './event-block';
import { EventDefinitionRow } from './event-definition-row';
import { blockIssue } from './expression-input';
import { Choice, type ChoiceOption } from './field-controls';

/** Os problemas do gatilho inteiro, e não de uma definição dele. */
const TRIGGER_ISSUES = [
  'start-with-many-events',
  'conflicting-start-trigger',
  'start-event-in-subprocess',
];

const TRIGGERS: readonly ChoiceOption<StartChoice>[] = [
  { value: 'none', label: 'Sem gatilho: início manual ou por coluna' },
  { value: 'timer', label: 'Tempo' },
  { value: 'signal', label: 'Sinal' },
  { value: 'message', label: 'Mensagem' },
];

const PLAIN_HELP =
  'Uma pessoa inicia o processo pelo cartão, ou o cartão que entra na coluna do vínculo o inicia.';

const EVENT_HELP =
  'O processo começa sozinho depois que a versão é publicada e um quadro tem um vínculo por evento com ela.';

const NESTED_HELP =
  'O Início de um subprocesso não tem gatilho: ele começa quando a execução chega ao bloco do Subprocesso.';

interface OldTriggerNoteProps {
  readonly block: EventBlock;
  /** O gatilho antigo por extenso. */
  readonly text: string;
  /** O Início ainda pode virar um Início por evento. */
  readonly convertible: boolean;
}

/**
 * O que o gatilho do formato antigo faz e como ele passa a começar o processo.
 *
 * WHY: a conversão espera a escolha da pessoa. Ela tira o início manual e por coluna, e a primeira data sai do dia e do
 * fuso de quem converte.
 */
function OldTriggerNote({
  block,
  text,
  convertible,
}: Readonly<OldTriggerNoteProps>) {
  const { node, declarations, commands } = block;

  function convert() {
    const id = commands.createId();
    const { patch, newMessage } = convertedTrigger({
      data: node.data,
      declarations,
      id,
      now: new Date(),
    });
    if (newMessage === undefined) {
      applyDefinitionStep(block, patch);
      return;
    }
    commands.createDeclarationFor({
      nodeId: node.id,
      definitionId: id,
      type: 'message',
      name: newMessage,
      code: '',
      patch,
    });
  }

  return (
    <CAlert color="warning" className="small">
      <p className="mb-2">
        <strong>{text}</strong>: este gatilho é do formato antigo e não começa o
        processo sozinho.
      </p>
      <div className="d-flex flex-wrap gap-2">
        {convertible ? (
          <CButton color="primary" size="sm" onClick={convert}>
            Converter para começar sozinho
          </CButton>
        ) : null}
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          onClick={() => applyStep(block, withoutOldTrigger())}
        >
          Tirar o gatilho antigo
        </CButton>
      </div>
    </CAlert>
  );
}

interface StartEventsProps {
  readonly block: EventBlock;
}

/** O evento do Início; mais de um só vem de um documento importado, e cada um pode ser removido. */
function StartEvents({ block }: Readonly<StartEventsProps>) {
  const { node, declarations } = block;
  const contained = (node.data.eventDefinitions ?? []).map((item) => item.id);
  const refs = node.data.eventDefinitionRefs ?? [];
  return (
    <ul className="list-unstyled mb-0">
      {definitionsOf(node.data, declarations).map((definition, index) => {
        const reusable = !contained.includes(definition.id);
        return (
          <EventDefinitionRow
            key={definition.id}
            block={block}
            definition={definition}
            position={index + 1}
            reusable={reusable}
            siblings={reusable ? refs : contained}
          />
        );
      })}
    </ul>
  );
}

export interface StartTriggerFieldsProps {
  readonly block: EventBlock;
  /** O Início é o do canvas de um subprocesso. */
  readonly nested: boolean;
}

/** O gatilho do Início: quem o começa ou o evento que o faz começar sozinho. */
export function StartTriggerFields({
  block,
  nested,
}: Readonly<StartTriggerFieldsProps>) {
  const titleId = useId();
  const { node, declarations, types, issues, commands } = block;
  const plain = isPlainStart(node.data);
  const oldText = oldTriggerText(node.data);
  const issue = blockIssue({ issues, codes: TRIGGER_ISSUES, nodeId: node.id });
  const offered = TRIGGERS.filter(
    ({ value }) => value === 'none' || (!nested && types.includes(value)),
  );

  function choose(choice: StartChoice) {
    if (!isStartEventKind(choice)) {
      applyStep(block, withoutTrigger());
      return;
    }
    const definition = newStartEvent({
      id: commands.createId(),
      kind: choice,
    });
    applyDefinitionStep(block, withStartEvent(definition));
  }

  return (
    <section aria-labelledby={titleId} className="mb-3">
      <h3 id={titleId} className="small fw-semibold mb-1">
        Como o processo começa
      </h3>
      {nested && plain ? null : (
        <Choice
          label="Gatilho"
          value={plain ? 'none' : startChoice(node.data, declarations)}
          options={offered}
          onChange={choose}
        />
      )}
      {plain ? (
        <p className="form-text">{nested ? NESTED_HELP : PLAIN_HELP}</p>
      ) : (
        <StartEvents block={block} />
      )}
      {plain || nested ? null : <p className="form-text">{EVENT_HELP}</p>}
      {issue === undefined ? null : (
        <p className="invalid-feedback d-block">{issue.message}</p>
      )}
      {oldText === undefined ? null : (
        <OldTriggerNote
          block={block}
          text={oldText}
          convertible={plain && !nested && types.length > 0}
        />
      )}
    </section>
  );
}
