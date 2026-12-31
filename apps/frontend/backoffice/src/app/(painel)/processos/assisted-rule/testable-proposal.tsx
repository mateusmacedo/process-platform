import { useState } from 'react';

import type { ProposedExample } from '@/shared/api/assistance-contract';
import { useExpectationsScope } from '../expectations/expectations-context';
import type { ProcessDocument } from '../model/document';
import { SimulationDialog } from '../simulation-dialog';
import type { RuleTarget } from './model/rule-target';
import { RuleProposal, type RuleProposalProps } from './rule-proposal';

export interface TestableProposalProps
  extends Omit<RuleProposalProps, 'onTest' | 'kind'> {
  readonly target: RuleTarget;
  /** O desenho de agora, sem a proposta. */
  readonly document: ProcessDocument;
  readonly examples?: readonly ProposedExample[];
}

/** A proposta, que na condição de um ramo pode ser simulada antes de aplicar. */
export function TestableProposal({
  target,
  document,
  examples,
  ...proposal
}: Readonly<TestableProposalProps>) {
  const simulator = useExpectationsScope()?.simulator;
  const [testing, setTesting] = useState(false);
  const testable = target.kind === 'branch' && simulator !== undefined;
  return (
    <>
      <RuleProposal
        {...proposal}
        kind={target.kind}
        onTest={testable ? () => setTesting(true) : undefined}
      />
      {testing && testable ? (
        <SimulationDialog
          document={document}
          simulator={simulator}
          proposal={{
            document: proposal.rule.document,
            decisionId: target.nodeId,
            examples,
          }}
          onClose={() => setTesting(false)}
        />
      ) : null}
    </>
  );
}
