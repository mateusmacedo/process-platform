# ADR 0022: Mutiny no núcleo dos serviços Java

- **Status**: Aceito
- **Data**: 2026-11-29

## Contexto

O núcleo de um serviço Java é um projeto Gradle à parte (`<serviço>-core`), sem Quarkus no classpath, para o compilador barrar qualquer dependência do domínio no runtime ([ADR 0008](./0008-adapters-de-runtime.md)). Até então, o único núcleo Java era o do serviço de exemplo do template (removido depois), síncrono e sem I/O, e a instrução do projeto dizia que `Uni` e `Multi` ficavam só na aplicação Quarkus.

O serviço `access` ([ADR 0021](./0021-identidade-com-cognito-e-servico-access.md)), hoje o único serviço Java, é o primeiro com portas que fazem I/O: ler e gravar pessoas no DynamoDB. As portas precisam de um tipo assíncrono. A primeira versão usou `CompletionStage`, do JDK, para manter o núcleo sem biblioteca nenhuma. Na prática, isso obrigava a aplicação a converter para `Uni` em cada fronteira e tirava do núcleo os operadores de composição, de falha e de retentativa que a programação reativa pede.

O Mutiny (`io.smallrye.reactive:mutiny`) é uma biblioteca independente: não traz o Quarkus, o CDI nem o Vert.x.

## Decisão

1. **O tipo reativo dos serviços Java é o Mutiny, também no núcleo.** Porta e caso de uso que fazem I/O devolvem `Uni`, e `Multi` quando há fluxo de itens.
2. **O reativo entra onde faz sentido, e não por regra.** Ele vale onde há I/O, espera ou composição assíncrona. Cálculo, validação, value object e regra sem I/O continuam síncronos, para o código não ficar complexo sem ganho.
3. **O núcleo depende só da biblioteca do Mutiny**, na versão do BOM do Quarkus. O Quarkus continua fora do classpath do `<serviço>-core`.
4. **`CompletionStage` e `CompletableFuture` não são o tipo assíncrono do serviço.** Quando uma biblioteca só devolve `CompletionStage` (o cliente assíncrono do SDK da AWS), o adaptador converte na hora com `Uni.createFrom().completionStage(...)`.

Alternativa que ficou de fora: portas com `CompletionStage` e conversão na aplicação. Mantinha o núcleo sem dependência, mas era um contorno: sem operadores, com conversão em toda fronteira e com dois estilos assíncronos no mesmo serviço.

## Consequências

- **Ganhos**: um estilo assíncrono só, do recurso HTTP ao adaptador; o núcleo compõe com os operadores do Mutiny; o teste do núcleo continua sem subir o Quarkus.
- **Custos e riscos**: o núcleo passa a ter uma dependência de biblioteca, e trocar de biblioteca reativa mexe nas portas. Reativo usado onde não há I/O deixa o código mais difícil de ler; por isso ele não é obrigatório. O risco de vazar o runtime para o domínio continua barrado pelo classpath.
- **Gatilho de revisão**: um serviço Java que precise rodar fora do Quarkus com outra biblioteca reativa.
