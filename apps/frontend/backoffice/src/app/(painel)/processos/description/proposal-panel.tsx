import { CAlert, CButton } from '@coreui/react';

import type { SuggestionPart } from '@/shared/api/assistance-contract';
import { fieldContentOf } from '@/shared/api/assistance-field-content';
import { AssigneeField } from './assignee-field';
import { isBlock } from './block-phrases';
import { GenerationControls } from './generation-controls';
import { assemblingBlock } from './model/assembling-block';
import { itemKey } from './model/item-ref';
import type { ProposalStep } from './model/proposal-steps';
import { OriginConfirmations } from './origin-confirmations';
import { ProposalChanges } from './proposal-changes';
import { ProposalList } from './proposal-list';
import { QuestionCard } from './question-card';
import type { DescriptionFlow } from './use-description-flow';
import { usePreviewAnnouncement } from './use-preview-announcement';

const LOST =
  'O rascunho tem propriedades que o editor perderia ao gravar, por isso não dá para aplicar.';

const DROPPED_NAMES: Readonly<Record<string, string>> = {
  addStep: 'blocos',
  insertStep: 'blocos',
  addBranch: 'ramos',
  connect: 'ligações',
  addField: 'campos',
  setBranchComparison: 'condições',
  setDefaultBranch: 'ramos padrão',
  setFieldRule: 'regras de campo',
  setAssignee: 'responsáveis',
  setDeadline: 'prazos',
  setOutcome: 'desfechos',
  setActivity: 'atividades',
  setActivityInput: 'entradas de atividade',
  renameStep: 'nomes',
  disconnect: 'ligações retiradas',
  reconnect: 'ligações mudadas',
  removeStep: 'blocos removidos',
};

function droppedSummary(dropped: readonly ProposalStep[]): string {
  const counts = new Map<string, number>();
  for (const { operation } of dropped) {
    const name = DROPPED_NAMES[operation.type] ?? 'itens';
    counts.set(name, (counts.get(name) ?? 0) + 1);
  }
  return [...counts].map(([name, count]) => `${name}: ${count}`).join(', ');
}

interface FlowProps {
  readonly flow: DescriptionFlow;
}

function assemblingId(flow: DescriptionFlow, parts: readonly SuggestionPart[]) {
  const temporary = assemblingBlock(parts);
  if (!flow.working || temporary === undefined) {
    return '';
  }
  return flow.full.identities.get(itemKey({ nodeId: temporary })) ?? temporary;
}

interface PartsProps {
  readonly parts: readonly SuggestionPart[];
}

function Understanding({ parts }: PartsProps) {
  return parts
    .filter((part) => part.kind === 'understanding')
    .map((part) => (
      <p key={part.seq} className="small mb-1">
        {part.understanding}
      </p>
    ));
}

function Assignees({ flow }: Readonly<FlowProps>) {
  return flow.full.pending.map((item) => {
    if (item.kind !== 'assignee') {
      return null;
    }
    const key = itemKey(item.ref);
    const origin = flow.full.origins.find(
      (entry) => itemKey(entry.ref) === key,
    );
    return (
      <AssigneeField
        key={key}
        blockName={origin?.label ?? flow.blockName(item.ref.nodeId)}
        text={item.text}
        choice={flow.choices.get(key)}
        onChoose={(choice) => flow.choose(key, choice)}
      />
    );
  });
}

function MissingConnections({ flow }: Readonly<FlowProps>) {
  const names: string[] = [];
  for (const item of flow.chosen.pending) {
    if (item.kind === 'connection') {
      names.push(item.text);
    }
  }
  return names.length === 0 ? null : (
    <p className="small mb-2">
      {`Conexão a escolher no editor: ${names.join(', ')}.`}
    </p>
  );
}

/** O que a resposta não conseguiu fazer, antes de a pessoa aplicar. */
function Limitations({ parts }: PartsProps) {
  const { limitations } = fieldContentOf(parts);
  return limitations.length === 0 ? null : (
    <CAlert color="warning" className="py-2 small">
      <p className="fw-semibold mb-1">Ficou de fora</p>
      <ul className="mb-0 ps-3">
        {limitations.map((limitation) => (
          <li key={limitation}>{limitation}</li>
        ))}
      </ul>
    </CAlert>
  );
}

/** As pendências, o que sai junto e o aplicar, que só liga depois que a última parte apareceu. */
function Review({ flow }: Readonly<FlowProps>) {
  const finished = flow.suggestion.phase === 'ready';
  const blocked = !finished || flow.applying || !flow.checked || flow.lost;
  return (
    <>
      <OriginConfirmations
        origins={flow.full.origins}
        excluded={flow.excluded}
        onInclude={flow.setIncluded}
      />
      <Assignees flow={flow} />
      <MissingConnections flow={flow} />
      {flow.dropped.length > 0 ? (
        <p className="small mb-2">{`Sai junto, ${droppedSummary(flow.dropped)}.`}</p>
      ) : null}
      {flow.lost ? (
        <CAlert color="warning" className="py-2 small">
          {LOST}
        </CAlert>
      ) : null}
      <div className="d-flex flex-wrap gap-2 mt-2">
        <CButton
          type="button"
          size="sm"
          color="primary"
          disabled={blocked}
          onClick={() => void flow.apply()}
        >
          Aplicar ao rascunho
        </CButton>
        <CButton
          type="button"
          size="sm"
          color="secondary"
          variant="outline"
          onClick={flow.discard}
        >
          Descartar
        </CButton>
      </div>
    </>
  );
}

function NothingProposed({ flow }: Readonly<FlowProps>) {
  return (
    <>
      <p className="small">{flow.words.nothing}</p>
      {flow.instructing ? (
        <CButton type="button" size="sm" color="primary" onClick={flow.discard}>
          Mudar a instrução
        </CButton>
      ) : null}
    </>
  );
}

/** A proposta: chega item a item, com os controles da geração, as perguntas e a revisão. */
export function ProposalPanel({ flow }: Readonly<FlowProps>) {
  const { suggestion, full, question } = flow;
  const { parts, phase } = suggestion;
  const finished = phase === 'ready';
  const announcement = usePreviewAnnouncement({
    origins: full.origins,
    finished,
  });
  const removed = flow.removed.filter(isBlock).map((item) => item.label);
  return (
    <>
      <output className="visually-hidden">{announcement}</output>
      {flow.working ? (
        <GenerationControls
          stage={suggestion.phaseLabel}
          paused={suggestion.paused}
          stopping={flow.stopping}
          heldCount={suggestion.heldCount}
          onPause={suggestion.pause}
          onResume={suggestion.unpause}
          onStop={flow.stop}
          onCancel={flow.cancel}
        />
      ) : null}
      {suggestion.testAnswer ? (
        <p className="small text-body-secondary mb-1">Resposta de teste</p>
      ) : null}
      {suggestion.partial ? (
        <p className="small mb-1">Parado: a proposta está incompleta.</p>
      ) : null}
      {flow.problem ? (
        <CAlert color="danger" className="py-2 small">
          {flow.problem}
        </CAlert>
      ) : null}
      <Understanding parts={parts} />
      <Limitations parts={parts} />
      {question ? (
        <QuestionCard
          key={`${flow.questionNumber}:${question.question}`}
          question={question}
          number={flow.questionNumber}
          total={flow.questionCount}
          onAnswer={flow.answer}
        />
      ) : null}
      {flow.hasProposal ? (
        <section aria-label="Proposta">
          <ProposalChanges
            document={flow.document}
            proposed={flow.chosen.document}
            levelPath={flow.levelPath}
          />
          <ProposalList
            origins={full.origins}
            pending={flow.chosen.pending}
            excluded={flow.excluded}
            assemblingId={assemblingId(flow, parts)}
            onInclude={flow.setIncluded}
          />
        </section>
      ) : null}
      {finished && !suggestion.partial && removed.length > 0 ? (
        <p className="small mb-1">{`Saíram da proposta: ${removed.join(', ')}.`}</p>
      ) : null}
      {!question && flow.hasProposal ? <Review flow={flow} /> : null}
      {finished && !question && !flow.hasProposal ? (
        <NothingProposed flow={flow} />
      ) : null}
    </>
  );
}
