# ADR 0025: Serverless como guardrail e exceções por ganho demonstrado

- **Status**: Aceito
- **Data**: 2026-12-01

## Contexto

O backend é serverless por preferência ([ADR 0004](./0004-serverless-e-terraform.md)) e pode rodar também em container, com o mesmo código, pelos entrypoints por runtime do [ADR 0008](./0008-adapters-de-runtime.md). Os ADRs dizem **como** conviver com os dois modos, mas nenhum diz **por que** o serverless é o padrão nem **quando** é aceitável sair dele.

Sem isso escrito, a premissa era lida de duas formas erradas: como regra rígida, que descartava de saída qualquer componente com servidor sempre ligado ou banco relacional, mesmo quando ele entregaria pronto algo caro de construir; ou como preferência sem peso, que deixaria entrar infraestrutura fixa sem ninguém medir o custo.

A dúvida ficou concreta ao avaliar projetos open source para o backend de quadros e processos: os motores de processo que trazem prontas a migração de execuções entre versões e as intervenções exigem servidor sempre ligado e banco relacional. Faltava o critério para decidir.

## Decisão

**Serverless é o padrão e o guardrail da plataforma, e não uma regra rígida.**

- **O que o guardrail protege**: crescer sem infraestrutura fixa. O custo acompanha o uso, a plataforma ociosa custa perto de zero e a operação continua competitiva para o empreendimento, sem equipe dedicada a manter servidores.
- **Padrão**: todo componente novo nasce serverless (função, fila, tabela sob demanda, serviço gerenciado que escala a zero). Quem propõe o padrão não precisa justificá-lo.
- **Exceção**: um componente que saia do padrão (servidor sempre ligado, banco relacional provisionado, cluster, processo de longa duração) pode ser proposto quando o **ganho for demonstrado**. A proposta traz, no mínimo:
  1. o que deixa de ser construído e mantido, ou a capacidade que só assim existe;
  2. o custo com a plataforma ociosa: o que fica ligado sem uso e quanto disso escala a zero;
  3. o esforço de operação que entra: atualização, backup, monitoração e quem responde por incidente;
  4. como o componente cresce com o volume e o que precisa de redimensionamento manual;
  5. a alternativa mais próxima do padrão que foi considerada (serviço gerenciado, variante que pausa ou escala a zero) e por que não serve;
  6. como voltar atrás.
- **Quem decide**: o mantenedor, caso a caso. Nenhuma exceção entra sem essa decisão, e a de um componente não vale para o seguinte.
- **Registro**: cada exceção aceita vira um ADR próprio, que cita este e traz os seis itens.
- **O que não muda**: o Floci continua o único ambiente AWS local ([ADR 0002](./0002-floci-ambiente-aws-local.md)), a regra de dono único entre Terraform e Serverless ([ADR 0004](./0004-serverless-e-terraform.md)) e os entrypoints por runtime ([ADR 0008](./0008-adapters-de-runtime.md)), que são o que permite a um serviço sair da Lambda sem mudar o núcleo.

Alternativas que ficaram de fora:

- Tratar o serverless como regra absoluta: descartaria componentes maduros que entregam capacidade cara de construir, e o produto passaria a reimplementar o que já existe.
- Deixar a escolha livre a cada componente: o custo fixo cresceria sem medida, e a vantagem de operação se perderia aos poucos.

## Consequências

- **Ganhos**: a premissa passa a ter motivo e critério escritos; uma proposta de exceção é comparada com o que o guardrail protege, e não rejeitada ou aceita por hábito; componentes prontos e reconhecidos podem entrar quando compensam.
- **Custos e riscos**: cada exceção aceita traz custo fixo e trabalho de operação que não existiam, e várias exceções somadas podem desfazer a vantagem que o padrão dava. A avaliação depende de estimativas de custo e de volume, que precisam de medição quando houver uso real.
- **Gatilho de revisão**: o custo fixo somado das exceções passar a pesar no orçamento de operação, ou um componente serverless se mostrar mais caro ou mais difícil de operar do que a alternativa com servidor.
