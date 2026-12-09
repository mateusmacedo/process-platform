import { useEffect, useId, useRef, useState } from 'react';
import type { BoardCommands } from '../board-commands';
import type { Announce } from '../board-notices';
import type { Board, BoardCard } from '../model/board';
import { delegatedStepOf } from '../model/delegated-step';
import { processData } from '../model/process-data';
import { processSummary } from '../model/process-summary';
import { stepName } from '../model/process-text';
import { stepKindText } from '../model/step-kind-text';
import type { AdvanceRequest } from '../use-card-process';
import { useProcessBoard } from '../use-process-board';
import { StepFacts } from './process-step';
import { ProcessStepActions } from './process-step-actions';

export interface DelegatedStepSectionProps {
  /** Card filho, que executa a etapa do processo de outro card. */
  readonly card: BoardCard;
  readonly board: Board;
  readonly commands: Pick<BoardCommands, 'resolveDelegatedStep'>;
  /** Quem age na etapa: o mesmo nome que assina os comentários. */
  readonly author: string;
  readonly onOpenCard: (cardId: string) => void;
  /** Diz ao leitor de tela o que a ação mudou. */
  readonly onAnnounce?: Announce;
}

/**
 * Seção "Etapa do processo" do card filho: a etapa que ele executa para o card dono, com as instruções, os campos e
 * os botões. É o único lugar em que a etapa entregue é resolvida; resolvê-la segue o processo do dono e conclui este
 * card. Sem etapa entregue, a seção não aparece.
 *
 * NOTE: `resolved` é o nome da etapa que acabou de ser resolvida aqui: a seção fica, para o foco e a confirmação terem
 * onde ficar.
 */
export function DelegatedStepSection({
  card,
  board,
  commands,
  author,
  onOpenCard,
  onAnnounce,
}: Readonly<DelegatedStepSectionProps>) {
  const headingId = useId();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const { now } = useProcessBoard();
  const [resolved, setResolved] = useState<string | null>(null);
  const acted = useRef(false);

  useEffect(() => {
    if (acted.current) {
      acted.current = false;
      headingRef.current?.focus();
    }
  });

  const delegated = delegatedStepOf({ board, card });

  if (delegated === undefined) {
    if (resolved === null) {
      return null;
    }
    return (
      <section aria-labelledby={headingId} className="kanban-process">
        <h3 id={headingId} ref={headingRef} tabIndex={-1} className="h6">
          Etapa do processo
        </h3>
        <p className="small mb-0">
          Etapa {resolved} resolvida. O processo do card dono seguiu.
        </p>
      </section>
    );
  }

  const { owner, active } = delegated;
  const tokenId = active.token.id;
  const planStep = active.step;
  const name = stepName(planStep.label);
  const summary = processSummary({ board, card: owner, now });
  const step = summary?.steps.find((item) => item.active.token.id === tokenId);
  const initial = processData({ board, card: owner }).initials[tokenId];

  async function advance(request: AdvanceRequest): Promise<string | undefined> {
    const refusal = await commands.resolveDelegatedStep({
      cardId: card.id,
      action: request.action,
      by: author,
    });
    if (refusal === undefined) {
      acted.current = true;
      setResolved(name);
      onAnnounce?.(request.announcement);
    }
    return refusal;
  }

  return (
    <section aria-labelledby={headingId} className="kanban-process">
      <h3 id={headingId} ref={headingRef} tabIndex={-1} className="h6">
        Etapa do processo
      </h3>
      <div className="kanban-process__step border rounded p-2 d-grid gap-2">
        <div>
          <h4 className="h6 mb-1">{name}</h4>
          <p className="small text-body-secondary mb-0">
            {stepKindText(planStep.kind)}
            {planStep.role ? ` · Papel: ${planStep.role}` : null}
          </p>
        </div>
        <p className="small mb-0">
          Este card executa a etapa do processo {owner.process?.name} do card{' '}
          <button
            type="button"
            className="btn btn-link btn-sm p-0 align-baseline"
            onClick={() => onOpenCard(owner.id)}
          >
            {owner.title}
          </button>
          . Resolver a etapa conclui este card.
        </p>
        {planStep.description ? (
          <p className="small mb-0">{planStep.description}</p>
        ) : null}
        {step ? <StepFacts step={step} /> : null}
        <ProcessStepActions
          active={active}
          actions={{ advance }}
          initial={initial}
        />
      </div>
    </section>
  );
}
