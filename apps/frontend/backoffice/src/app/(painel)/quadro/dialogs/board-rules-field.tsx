import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';
import type { BoardRules } from '../model/board';
import { BOARD_RULES, type BoardRule } from '../model/rules';

interface RuleText {
  readonly label: string;
  /** O que a barreira faz, em uma frase. */
  readonly help: string;
}

const RULE_TEXT: Readonly<Record<BoardRule, RuleText>> = {
  parentWaitsChildren: {
    label: 'Card pai espera os filhos',
    help: 'O card pai só entra na coluna de conclusão depois de todos os filhos.',
  },
  doneWaitsProcess: {
    label: 'Conclusão espera o processo',
    help: 'O card com processo em andamento não entra na coluna de conclusão.',
  },
  doneWaitsBlockers: {
    label: 'Conclusão espera as dependências',
    help: 'O card bloqueado por outro ainda não concluído não entra na coluna de conclusão.',
  },
};

const NEEDS_DONE_LANE =
  'Depende da coluna de conclusão: escolha uma acima para usar esta regra.';

const AUTOMATIONS_HINT =
  'As reações, como o card pai que segue os filhos ou o filho que herda do pai, são automações: configure-as na tela Automações, no menu Quadro.';

export interface BoardRulesFieldProps {
  readonly rules: BoardRules;
  /** O quadro tem coluna de conclusão escolhida na janela. */
  readonly hasDoneLane: boolean;
  readonly onChange: (rules: BoardRules) => void;
}

/**
 * Política do movimento do quadro, todas desligadas até alguém ligar. Todas dependem da coluna de conclusão: travadas,
 * com o motivo, enquanto o quadro não tem uma; a regra continua como estava, para voltar a valer quando a coluna for
 * escolhida.
 */
export function BoardRulesField({
  rules,
  hasDoneLane,
  onChange,
}: Readonly<BoardRulesFieldProps>) {
  const legendId = useId();
  const baseId = useId();

  return (
    <fieldset aria-labelledby={legendId}>
      <legend id={legendId} className="fs-6 fw-semibold">
        Política do movimento
      </legend>
      <div className="d-grid gap-2">
        {BOARD_RULES.map((rule) => {
          const text = RULE_TEXT[rule];
          const locked = !hasDoneLane;
          const helpId = `${baseId}-${rule}-help`;
          return (
            <div key={rule}>
              <CheckField
                id={`${baseId}-${rule}`}
                label={text.label}
                describedBy={helpId}
                checked={rules[rule] === true}
                disabled={locked}
                onChange={(checked) => onChange({ ...rules, [rule]: checked })}
              />
              <div id={helpId} className="form-text mt-0">
                {text.help}
                {locked ? ` ${NEEDS_DONE_LANE}` : null}
              </div>
            </div>
          );
        })}
      </div>
      <p className="form-text mb-0">{AUTOMATIONS_HINT}</p>
    </fieldset>
  );
}
