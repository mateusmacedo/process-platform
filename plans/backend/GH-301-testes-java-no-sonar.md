# GH-301: tipos das classes principais na análise dos testes Java

Issue: [#301](https://github.com/mateusmacedo/process-platform/issues/301). Relatório: [GH-301-relatorio-de-decisoes.md](./GH-301-relatorio-de-decisoes.md).

## O problema

A análise da `main` avisa de tipos não resolvidos. São as classes principais vistas pelos testes: o `sonar.java.test.libraries` leva só as bibliotecas externas, e o plugin oficial do Sonar para Gradle põe também o `sonar.java.binaries` (`SonarTask.resolveSonarJavaTestLibraries`). Sem os tipos, várias regras não funcionam no código de teste.

## O que muda

1. O `ci.yml` e o `tools/sonar/analyze-branch.sh` passam as classes principais nas bibliotecas dos testes.
2. Os achados que aparecem são corrigidos no mesmo PR. Medição de 29/12/2026, no commit `228431350`, com o projeto Java inteiro: 283 achados em 140 arquivos de teste.

| Regra        | Quantos | Correção                                                                               |
| ------------ | ------- | -------------------------------------------------------------------------------------- |
| `java:S5778` | 241     | O `assertThrows` fica só com a chamada que deve falhar; o que a prepara sai para antes |
| `java:S2699` | 16      | O teste passa a verificar o efeito que o nome dele promete, ou que nada é lançado      |
| `java:S1612` | 8       | Referência de método no lugar do lambda                                                |
| `java:S5785` | 8       | `assertSame` ou `assertEquals`, que mostram os dois valores na falha                   |
| `java:S3415` | 4       | O valor esperado ganha nome de constante; a ordem dos argumentos já estava certa       |
| `java:S1130` | 3       | Exceção declarada que nunca é lançada                                                  |
| `java:S6204` | 2       | `Stream.toList()`                                                                      |
| `java:S9357` | 1       | Lambda no lugar da classe anônima                                                      |

## Observabilidade

Nenhum recurso novo: a mudança é na esteira e nos testes. O log da análise deixa de avisar de tipos não resolvidos.

## Prova

1. Os testes Java passam no CI, sem teste a menos.
2. A mesma medição, repetida na branch, não traz nenhuma das regras acima. O Sonar do PR só mostra as linhas alteradas, e por isso não basta.
3. A análise da `main` fica com o quality gate `OK`, sem achado aberto e sem o aviso de tipos.

## Volta atrás

Reverter os commits do PR. O código de produção não muda.
