package dev.processplatform.run.persistence;

import java.util.ArrayList;
import java.util.List;

import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * As ações de uma gravação da execução, no tamanho que a transação aceita: a
 * transação com o item da execução, o recibo e o registro dos fatos e, quando
 * tudo passa do limite, as transações que saem {@code before} dela, com os
 * itens derivados que não couberam (os incidentes que fecham juntos no
 * encerramento e na migração).
 *
 * <p>
 * NOTE: {@code receipt} é a posição do recibo na transação da execução.
 *
 * <p>
 * WHY: os itens derivados são cópias inteiras, gravadas sem condição, e
 * gravá-los de novo dá no mesmo. Se a transação da execução é recusada depois
 * deles, quem grava lê a execução e tenta outra vez, e a nova tentativa os
 * regrava pelo estado que valer. O inverso deixaria no índice dos abertos o
 * incidente de uma execução encerrada, sem ninguém para corrigir.
 */
record FittedWrites(List<List<TransactWriteItem>> before,
    List<TransactWriteItem> run, int receipt) {

  /** O limite de ações de uma {@code TransactWriteItems}. */
  static final int MAX_ACTIONS = 100;

  FittedWrites {
    before = List.copyOf(before);
    run = List.copyOf(run);
  }

  /**
   * O corte das ações: {@code aggregate} começa pelo item da execução, que
   * nunca sai da transação dela, e {@code records}, pelo recibo. O que não
   * cabe nem sem os itens derivados segue inteiro, para o DynamoDB recusar.
   */
  static FittedWrites of(List<TransactWriteItem> aggregate,
      List<TransactWriteItem> records) {
    int excess = aggregate.size() + records.size() - MAX_ACTIONS;
    int derived = aggregate.size() - 1;
    int early = excess > 0 && excess <= derived ? excess : 0;
    List<TransactWriteItem> run = new ArrayList<>();
    run.add(aggregate.get(0));
    run.addAll(aggregate.subList(1 + early, aggregate.size()));
    int receipt = run.size();
    run.addAll(records);
    return new FittedWrites(inTransactions(aggregate.subList(1, 1 + early)),
        run, receipt);
  }

  private static List<List<TransactWriteItem>> inTransactions(
      List<TransactWriteItem> writes) {
    List<List<TransactWriteItem>> transactions = new ArrayList<>();
    for (int from = 0; from < writes.size(); from += MAX_ACTIONS) {
      int to = Math.min(from + MAX_ACTIONS, writes.size());
      transactions.add(List.copyOf(writes.subList(from, to)));
    }
    return transactions;
  }
}
