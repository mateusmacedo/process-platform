package dev.processplatform.process.graph.domain.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O trabalho de um passo da execução, como o {@code engine-flow.ts} do
 * painel: as fichas, as que ainda estão a caminho de uma etapa, os dados, as
 * saídas percorridas e os efeitos do passo.
 *
 * <p>
 * NOTE: é mutável, mas vive só dentro de um passo e nunca sai dele: quem
 * chama recebe o {@link RunState} novo, e o estado recebido não muda.
 */
final class RunFlow {

  private final RunLevel plan;
  private final ExpressionEngine expressions;
  private final List<RunToken> tokens;
  private final Set<String> takenExits;
  private final Map<String, RunStepData> data;
  private final Map<String, Integer> passes;
  private final Map<String, RunCollection> collections;
  private final List<RunKeyValue> keys;
  private final List<RunEffect> effects = new ArrayList<>();
  private final Deque<Pending> pending = new ArrayDeque<>();
  private final List<RunSubscription> subscribed;
  private final List<RunMessageWait> awaited;
  private final RunClocks clocks;
  private final RunStepClocks stepClocks;
  private int nextToken;
  private RunStep.Outcome outcome = RunStep.Outcome.DEAD_END;
  private RunState.Milestone milestone;

  private RunFlow(RunLevel plan, RunState state,
      ExpressionEngine expressions) {
    this.plan = plan;
    this.expressions = expressions;
    this.tokens = new ArrayList<>(state.tokens());
    this.takenExits = new LinkedHashSet<>(state.takenExits());
    this.data = new LinkedHashMap<>(state.data());
    this.passes = new LinkedHashMap<>(state.passes());
    this.collections = new LinkedHashMap<>(state.collections());
    this.keys = new ArrayList<>(state.keys());
    this.nextToken = state.nextToken();
    this.milestone = state.milestone();
    this.subscribed = subscriptions();
    this.awaited = messageWaits();
    this.clocks = RunClocks.of(state);
    this.stepClocks = RunStepClocks.of(state);
  }

  /** O que está a caminho, na ordem em que o passo o faz. */
  private sealed interface Pending {
  }

  private record Arrival(RunPlace place) implements Pending {
  }

  private record Delivery(RunSignal signal) implements Pending {
  }

  static RunFlow open(RunLevel plan, RunState state,
      ExpressionEngine expressions) {
    return new RunFlow(plan, state, expressions);
  }

  RunLevel plan() {
    return plan;
  }

  ExpressionEngine expressions() {
    return expressions;
  }

  List<RunToken> tokens() {
    return List.copyOf(tokens);
  }

  Map<String, RunStepData> data() {
    return data;
  }

  List<RunEffect> effects() {
    return List.copyOf(effects);
  }

  void addEffect(RunEffect effect) {
    effects.add(effect);
  }

  /** Guarda o que a etapa produziu, no lugar do que ela tinha deixado. */
  void keep(String ref, RunStepData stepData) {
    data.put(ref, stepData);
  }

  /**
   * Apaga o que uma passagem anterior deixou dentro do subprocesso: os
   * dados, as passagens contadas nos Laços, os itens dos "para cada" e as
   * chaves de correlação da execução filha simulada ali.
   */
  void forgetWithin(String scope) {
    data.keySet().removeIf(ref -> RunRefs.isWithin(ref, scope));
    passes.keySet().removeIf(ref -> RunRefs.isWithin(ref, scope));
    collections.keySet().removeIf(ref -> RunRefs.isWithin(ref, scope));
    keys.removeIf(value -> value.owner().within(scope));
  }

  List<RunKeyValue> keys() {
    return List.copyOf(keys);
  }

  /** Os relógios das bordas neste passo. */
  RunClocks clocks() {
    return clocks;
  }

  /** Os relógios das etapas que esperam um tempo neste passo. */
  RunStepClocks stepClocks() {
    return stepClocks;
  }

  /** Guarda o valor da chave, no lugar do que o mesmo dono tinha dela. */
  void keepKey(RunKeyValue value) {
    keys.removeIf(kept -> kept.isOf(value.owner(), value.key()));
    keys.add(value);
  }

  /**
   * INVARIANT: a ordem é a do endereço, sempre a mesma para o mesmo estado,
   * porque os efeitos que saem dela entram no histórico do workflow.
   */
  Map<String, RunCollection> collections() {
    return new TreeMap<>(collections);
  }

  RunCollection collection(String forEachRef) {
    return collections.get(forEachRef);
  }

  void keepCollection(String forEachRef, RunCollection collection) {
    collections.put(forEachRef, collection);
  }

  void dropCollection(String forEachRef) {
    collections.remove(forEachRef);
    clocks.endCollections(forEachRef::equals);
  }

  /** Descarta as coleções de dentro do escopo; sem escopo, todas. */
  void dropCollectionsWithin(String scope) {
    Predicate<String> dropped = ref -> scope == null
        || RunRefs.isWithin(ref, scope);
    collections.keySet().removeIf(dropped);
    clocks.endCollections(dropped);
  }

  /** As passagens já contadas no Laço desde que o contador zerou. */
  int passes(String loopRef) {
    return passes.getOrDefault(loopRef, 0);
  }

  void countPasses(String loopRef, int counted) {
    passes.put(loopRef, counted);
  }

  void resetPasses(String loopRef) {
    passes.remove(loopRef);
  }

  /** Volta a zero o que conta voltas dentro do ciclo da etapa. */
  void resetInnerPasses(RunPlace place) {
    for (String inner : place.step().innerLoops()) {
      resetPasses(RunRefs.of(place.scope(), inner));
    }
  }

  void removeTokens(Predicate<RunToken> gone) {
    tokens.removeIf(gone);
  }

  void arrive(RunPlace place) {
    pending.addLast(new Arrival(place));
  }

  /** O sinal chega às capturas depois do que já está a caminho. */
  void deliverLater(RunSignal signal) {
    pending.addLast(new Delivery(signal));
  }

  /** Os sinais que as fichas escutam neste ponto do passo. */
  List<RunSubscription> subscriptions() {
    return RunSubscriptions.of(plan, tokens, collections);
  }

  private List<RunMessageWait> messageWaits() {
    return RunMessageWaits.of(plan, tokens, collections, keys);
  }

  boolean holds(RunToken token) {
    return tokens.stream().anyMatch(held -> held.id().equals(token.id()));
  }

  /**
   * Interrompe a etapa: saem a ficha dela e tudo o que está dentro, com as
   * chegadas pendentes e os itens do "para cada".
   */
  void interrupt(String ref) {
    removeTokens(token -> token.ref().equals(ref)
        || RunRefs.isWithin(token.ref(), ref));
    RunRepetitions.endWithin(this, ref, RepetitionEnding.INTERRUPTED);
    dropCollection(ref);
    dropArrivalsWithin(ref);
    dropCollectionsWithin(ref);
  }

  /**
   * Avança o primeiro item a caminho; a entrega de um sinal é feita aqui.
   *
   * @return a etapa a que uma ficha chegou, ou {@code null} quando o item era
   *         um sinal ou não há mais nada a caminho
   */
  RunPlace nextArrival() {
    Pending next = pending.pollFirst();
    if (next instanceof Arrival(RunPlace place)) {
      return place;
    }
    if (next instanceof Delivery(RunSignal signal)) {
      RunSignalEvents.deliver(this, signal, tokens());
    }
    return null;
  }

  boolean hasPending() {
    return !pending.isEmpty();
  }

  /** Descarta as chegadas pendentes de dentro do escopo; sem escopo, todas. */
  void dropArrivalsWithin(String scope) {
    pending.removeIf(item -> isArrival(item, scope));
  }

  /** O desfecho da execução que um erro sem captura encerrou. */
  void finishWith(RunStep.Outcome ending) {
    outcome = ending;
  }

  /** Marca o marco da etapa como o último alcançado. */
  void reachMilestone(RunPlace place) {
    String name = place.step().milestone();
    if (name == null) {
      return;
    }
    addEffect(new RunEffect.MilestoneReached(place.ref(), place.step().name(),
        name));
    int count = milestone == null ? 1 : milestone.count() + 1;
    milestone = new RunState.Milestone(name, count);
  }

  /** Para uma ficha nova na etapa, com um id que ainda não existiu. */
  RunToken rest(RunPlace place, RunToken.State state) {
    RunToken token = new RunToken("token-" + nextToken, place.ref(), state);
    nextToken++;
    tokens.add(token);
    return token;
  }

  /** Para a ficha numa etapa que pede ação e abre a tarefa ou a espera. */
  RunToken open(RunPlace place) {
    RunToken token = rest(place, RunToken.State.PENDING);
    announceOpening(place, token);
    return token;
  }

  /**
   * Reabre a ficha numa etapa de espera com o id que a execução anterior
   * usava, para a tarefa manter a mesma ativação; não gera id novo.
   */
  RunToken reopen(RunPlace place, String tokenId) {
    RunToken token = new RunToken(tokenId, place.ref(),
        RunToken.State.PENDING);
    tokens.add(token);
    announceOpening(place, token);
    return token;
  }

  private void announceOpening(RunPlace place, RunToken token) {
    RunStep.Waiting waiting = stepClocks.arm(this, place, token);
    addEffect(new RunEffect.StepOpened(place.ref(), token.id(),
        place.step().kind(), place.step().name(), waiting));
  }

  /**
   * Encerra na hora o que está em curso dentro do escopo: as fichas, as
   * chegadas pendentes e os itens dos "para cada"; sem escopo, tudo. A ficha do
   * próprio subprocesso fica, para ele se fechar e o nível de fora seguir.
   */
  void terminate(String scope) {
    removeTokens(token -> scope == null
        || RunRefs.isWithin(token.ref(), scope));
    dropArrivalsWithin(scope);
    RunRepetitions.endWithin(this, scope, RepetitionEnding.PATH_ENDED);
    dropCollectionsWithin(scope);
  }

  /** Quantas chegadas de dentro do escopo ainda estão a caminho. */
  int arrivalsWithin(String scope) {
    return (int) pending.stream().filter(item -> isArrival(item, scope))
        .count();
  }

  private static boolean isArrival(Pending item, String scope) {
    return item instanceof Arrival(RunPlace place)
        && (scope == null || RunRefs.isWithin(place.ref(), scope));
  }

  /** Encerra um caminho; na raiz, o desfecho vale para a execução. */
  void endPath(RunPlace place, RunStep.Outcome ending) {
    addEffect(new RunEffect.PathEnded(place.ref(), place.step().name(),
        ending));
    if (place.scope() == null) {
      outcome = ending;
    }
  }

  /**
   * Leva uma ficha da etapa pelo caminho: marca a saída como percorrida e
   * põe a ficha a caminho do destino. Sem caminho, ou sem destino no nível,
   * o caminho termina ali, sem continuação.
   */
  void depart(RunPlace place, RunStep.Way way) {
    if (way == null) {
      endPath(place, RunStep.Outcome.DEAD_END);
      return;
    }
    takenExits.add(RunRefs.exitKey(place.ref(), way.id()));
    RunPlace target = place.target(way);
    if (target == null) {
      endPath(place, RunStep.Outcome.DEAD_END);
      return;
    }
    arrive(target);
  }

  /**
   * O estado depois do passo; sem fichas, a execução termina. As chaves de
   * correlação que vêm dos dados do processo são recalculadas antes de se dizer
   * o que cada espera exige. Os relógios das bordas armam aqui, com o que o
   * passo deixou nos dados.
   */
  RunState close() {
    RunContextKeys.refresh(this);
    announceSubscriptions();
    announceMessageWaits();
    if (!tokens.isEmpty()) {
      return new RunState(RunState.Status.RUNNING, tokens, nextToken,
          List.copyOf(takenExits), data, null, milestone, passes,
          collections, keys,
          clocks.settle(this, RunListening.of(plan, tokens, collections)),
          stepClocks.remaining(tokens));
    }
    addEffect(new RunEffect.ProcessFinished(outcome));
    return new RunState(RunState.Status.COMPLETED, List.of(), nextToken,
        List.copyOf(takenExits), data, outcome, milestone, passes,
        collections, keys);
  }

  /** Os efeitos das inscrições que o passo fechou e abriu. */
  private void announceSubscriptions() {
    List<RunSubscription> current = subscriptions();
    for (RunSubscription before : subscribed) {
      if (!current.contains(before)) {
        addEffect(new RunEffect.SubscriptionClosed(before.step(),
            before.token(), before.signal()));
      }
    }
    for (RunSubscription after : current) {
      if (!subscribed.contains(after)) {
        addEffect(new RunEffect.SubscriptionOpened(after.step(),
            after.token(), after.signal()));
      }
    }
  }

  /**
   * Os efeitos das esperas de mensagem que o passo fechou e abriu. A chave que
   * mudou de valor não fecha nem abre a espera.
   */
  private void announceMessageWaits() {
    List<RunMessageWait> current = messageWaits();
    List<RunMessageWait> opened = new ArrayList<>();
    for (RunMessageWait before : awaited) {
      if (current.stream().noneMatch(before::isSameWaitAs)) {
        addEffect(new RunEffect.MessageWaitClosed(before.step(),
            before.token(), before.exception(), before.message()));
      }
    }
    for (RunMessageWait after : current) {
      if (awaited.stream().noneMatch(after::isSameWaitAs)) {
        addEffect(new RunEffect.MessageWaitOpened(after.step(), after.token(),
            after.exception(), after.message()));
        opened.add(after);
      }
    }
    opened.addAll(RunCorrelations.withLostKeys(awaited, current));
    RunCorrelations.announceOpened(this, opened);
  }
}
