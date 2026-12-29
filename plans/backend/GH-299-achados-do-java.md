# GH-299: achados do Java que o Sonar passou a mostrar

Issue: [#299](https://github.com/mateusmacedo/process-platform/issues/299). Relatório: [GH-299-relatorio-de-decisoes.md](./GH-299-relatorio-de-decisoes.md).

## O problema

A #297 passou a entregar ao Sonar as classes Java de `packages/`. Com os tipos resolvidos, a primeira análise da `main` (execução 52555915510) mostrou 34 achados que já existiam no código, e o quality gate reprovou por confiabilidade (nota C).

## O que muda

| Regra                                            | Quantos | Correção                                                                       |
| ------------------------------------------------ | ------- | ------------------------------------------------------------------------------ |
| `javabugs:S2259` (possível ponteiro nulo)        | 6       | Cada caso tratado onde o valor nasce, com erro claro no lugar do ponteiro nulo |
| `java:S6878` (record pattern)                    | 13      | O `instanceof` e o `case` passam a abrir o record                              |
| `java:S6244` (builder aninhado)                  | 7       | A forma com função do SDK da AWS                                               |
| `java:S6539` (classe com dependências demais)    | 2       | `RunCompiler` e `RunParts` divididas por assunto                               |
| `java:S1905`, `S3824`, `S5411`, `S5785`, `S1128` | 6       | Conversão, `putIfAbsent`, `boolean`, `assertEquals` e import                   |

## Observabilidade

Nenhum recurso novo. O recibo sem imagem e a etapa fora do desenho passam a falhar com uma mensagem que diz qual é o problema, no mesmo ponto em que hoje sairia um `NullPointerException`, e o log de erro que já existe a mostra.

## Prova

1. Os testes dos módulos afetados passam, inclusive o de repetição do histórico do Temporal, no CI.
2. O relatório do analisador, gerado na máquina para a branch, não traz nenhuma das regras acima. O Sonar do PR só mostra as linhas alteradas, e por isso não basta.
3. A análise da `main` fica com o quality gate `OK` e sem achado aberto.

## Volta atrás

Reverter os commits do PR. Nenhum formato gravado muda.
