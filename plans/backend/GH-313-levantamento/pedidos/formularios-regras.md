# Regras do pacote dos formulários (#352)

- Pasta de trabalho: `<worktrees>/GH-352`, branch `feat/GH-352-form-groups`. Todo comando do Bash começa com `cd` absoluto para ela. Valem as `regras-comuns.md`, com esta pasta no lugar da `GH-322`, inclusive "Sem perguntas na tela".
- O desenho é o `../desenho-pacote-3.md`, com as escolhas da entrada 38 do relatório `GH-313-relatorio-de-decisoes.md`: lote com até 50 valores distintos; raiz `linha.<campo>`; grupo até 100 KiB; exceção só no incidente; `executions:override-check` só no papel de administração do espaço. As linhas citadas no desenho são de antes: confira cada uma.
- Critério: entre duas opções, vence a mais robusta, segura e completa. Prazo e simplicidade não justificam a mais fraca.
- Reuse antes de escrever: o motor de expressão, as regras e os componentes do topo já existem e são os mesmos dentro do grupo.
- Teste Java só pelo Gradle, por quem orquestra. Ninguém roda Gradle, `nx`, `tsc`, `javac` nem JUnit por fora, por nenhum caminho.
- O retorno vai para `retornos/formularios-<papel>-<passo>.md`: arquivos alterados, o teste de cada comportamento com a sabotagem de uma linha que o derruba (arquivo, trecho antes, trecho depois), cada decisão com as opções, o que não foi testado e o que depende de outro papel.

## Assinatura combinada do passo 3.1

Em `ExpressionEngine.Checked` (`packages/process-graph`), a lista nova `comparisons`, de:

```java
record Comparison(String path, Operator operator, List<String> literals) {
}

enum Operator {
  EQUALS, NOT_EQUALS, IN, STARTS_WITH, ENDS_WITH, CONTAINS, MATCHES
}
```

`Comparison` e `Operator` ficam dentro de `ExpressionEngine`. `path` tem a mesma forma dos caminhos de `references`; dentro de `all`, `exists`, `filter` e `map` sobre um grupo, a variável local vira o caminho do grupo seguido do subcampo. Só entram literais de texto; comparação entre dois caminhos ou com valor calculado não entra. O problema na validação é `choice-option`, no nó e no item (`ValidationIssue.ofNodeItem`), com a mensagem `a condição cita a opção "X", que o campo "Y" não tem`.
