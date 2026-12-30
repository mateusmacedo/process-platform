package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.model.CandidateLookup;
import dev.processplatform.process.graph.domain.model.CandidateLookups;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.domain.model.CandidateGap;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CandidateGapView;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryReferences.Reference;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions.Resolution;
import io.temporal.workflow.Workflow;

/**
 * Quem recebe a tarefa cujo candidato sai de uma expressão ou é recortado pela
 * unidade de uma pessoa: calcula as expressões na abertura da etapa e procura
 * o resultado no diretório do workspace, por atividade. O candidato com o id
 * no desenho e sem recorte segue como está, e a etapa só com esses não
 * consulta nada.
 *
 * <p>
 * NOTE: o candidato que não dá em ninguém não para a tarefa: ele não
 * acrescenta ninguém, e o motivo vai para o log e para a linha do tempo. A
 * linha do log não leva o valor da expressão, que pode ser um e-mail.
 *
 * <p>
 * INVARIANT: roda na thread do workflow, com uma chamada de atividade por
 * etapa aberta.
 */
final class CandidateDirectory {

  private static final ExpressionEngine EXPRESSIONS = new CelExpressionEngine();

  private final Logger log = Workflow.getLogger(CandidateDirectory.class);
  private final Map<String, List<CandidateGapView>> gaps = new HashMap<>();
  private final RunInput input;
  private final RunActivityCalls calls;

  CandidateDirectory(RunInput input, RunActivityCalls calls) {
    this.input = input;
    this.calls = calls;
  }

  /** A tarefa que abre para quem o desenho e o diretório dizem. */
  EffectView.StepOpened open(RunLevel plan, RunState state, RunOpenStep step,
      Instant dueAt) {
    if (step.candidates() == null || !step.candidates().needDirectory()) {
      return EffectViews.opened(step, input.cardAssignee(), dueAt);
    }
    List<CandidateLookup> lookups = CandidateLookups.of(plan, state,
        step, input.startedBy(), EXPRESSIONS);
    Offer offer = new Offer();
    Iterator<Resolution> answers = answersTo(lookups);
    for (CandidateLookup lookup : lookups) {
      offer.next(lookup, asks(lookup) ? answers : null);
    }
    if (!offer.missing.isEmpty()) {
      gaps.put(step.token(), offer.missing);
      report(step, offer.missing);
    }
    return CandidateViews.offeredTo(EffectViews.reopened(step, null, dueAt),
        List.copyOf(offer.found));
  }

  /**
   * O que faltou aos candidatos da etapa que acabou de abrir; vazio quando
   * todos foram achados.
   */
  Optional<EffectView> takeUnresolved(RunOpenStep step) {
    return Optional.ofNullable(gaps.remove(step.token()))
        .map(missing -> new EffectView.CandidatesUnresolved(step.token(),
            step.step(), EffectViews.nameOr(step.name(), step.step()),
            missing));
  }

  /**
   * As respostas do diretório, na ordem dos candidatos que perguntam; sem
   * nenhuma quando as tentativas de uma recusa se esgotaram.
   */
  private Iterator<Resolution> answersTo(List<CandidateLookup> lookups) {
    List<Reference> references = lookups.stream()
        .filter(CandidateDirectory::asks)
        .map(lookup -> new Reference(lookup.candidate().kind().value(),
            lookup.values(), lookup.sameUnitAs()))
        .toList();
    return references.isEmpty()
        ? List.<Resolution>of().iterator()
        : calls.resolveCandidates(references).iterator();
  }

  private static boolean asks(CandidateLookup lookup) {
    return !lookup.candidate().hasFixedId() && !lookup.values().isEmpty();
  }

  private void report(RunOpenStep step, List<CandidateGapView> missing) {
    for (CandidateGapView gap : missing) {
      log.warn("Candidato incompleto run={} ativação={} etapa={} candidato={}"
          + " tipo={} motivo={} operação={}", input.runId(), step.token(),
          step.step(), gap.position(), gap.kind(), gap.reason(),
          input.correlationId());
    }
  }

  /** A união dos candidatos, na ordem do desenho, até o teto da tarefa. */
  private final class Offer {

    private final Set<AssigneeView> found = new LinkedHashSet<>();
    private final List<CandidateGapView> missing = new ArrayList<>();
    private int position;

    /** {@code answers} falta no candidato que não pergunta nada. */
    void next(CandidateLookup lookup, Iterator<Resolution> answers) {
      position++;
      StepCandidate candidate = lookup.candidate();
      Set<String> reasons = new LinkedHashSet<>();
      if (lookup.problem() != null) {
        reasons.add(lookup.problem().value());
      }
      if (candidate.kind() == StepCandidate.Kind.CARD_ASSIGNEE) {
        addCardAssignee(reasons);
      } else if (candidate.hasFixedId()) {
        add(candidate.kind().value(), lookup.values(), reasons);
      } else if (answers != null) {
        addAnswer(answers, reasons);
      }
      for (String reason : reasons) {
        missing.add(new CandidateGapView(position, candidate.kind().value(),
            reason));
      }
    }

    private void addCardAssignee(Set<String> reasons) {
      if (input.cardAssignee() != null) {
        add(StepCandidate.Kind.PERSON.value(), List.of(input.cardAssignee()),
            reasons);
      }
    }

    private void addAnswer(Iterator<Resolution> answers,
        Set<String> reasons) {
      if (!answers.hasNext()) {
        reasons.add(CandidateGap.Reason.QUERY_FAILED.value());
        return;
      }
      Resolution answer = answers.next();
      if (answer.gap() != null) {
        reasons.add(answer.gap());
      }
      add(answer.kind(), answer.ids(), reasons);
    }

    private void add(String kind, List<String> ids, Set<String> reasons) {
      for (String id : ids) {
        AssigneeView view = new AssigneeView(kind, id);
        if (found.size() < CandidateLookup.MAX_VALUES) {
          found.add(view);
        } else if (!found.contains(view)) {
          reasons.add(CandidateGap.Reason.OVER_LIMIT.value());
        }
      }
    }
  }
}
