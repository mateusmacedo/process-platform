'use client';

import { FileStep } from './file-step';
import { OperationsStep } from './operations-step';
import { PreviewStep } from './preview-step';
import { ReadingStatus } from './reading-status';
import { RefreshStep } from './refresh-step';
import type { ImportSteps } from './use-import-steps';

interface StepProps {
  readonly steps: ImportSteps;
}

/** O conteúdo do passo aberto. */
export function ImportBody({ steps }: Readonly<StepProps>) {
  const { flow, step, listed, comparisonView } = steps;
  if (step === 'preview') {
    return (
      <PreviewStep
        flow={flow}
        messageName={steps.messageName}
        onMessageName={steps.setMessageName}
        takenNames={steps.messageNames}
      />
    );
  }
  if (step === 'operations' && listed) {
    return (
      <OperationsStep
        reading={listed}
        selected={steps.selected}
        onSelect={steps.setSelected}
        connectionId={steps.connectionId}
        onConnection={steps.setConnectionId}
        repeatedTitle={steps.repeatedTitle}
      />
    );
  }
  if (step === 'refresh') {
    return (
      <>
        <ReadingStatus
          state={flow.comparison.state}
          progress="Comparando com o processo…"
          onRetry={flow.retryComparison}
        />
        {comparisonView ? (
          <RefreshStep
            comparison={comparisonView}
            choices={steps.choices}
            onChoose={steps.setChoices}
          />
        ) : null}
      </>
    );
  }
  return (
    <>
      <FileStep
        kind={flow.kind}
        fixedKind={steps.refreshing}
        onKind={flow.setKind}
        onFile={(chosen) => void flow.chooseFile(chosen)}
      />
      <ReadingStatus
        state={flow.listing.state}
        progress="Lendo o arquivo…"
        onRetry={flow.retryListing}
      />
    </>
  );
}
