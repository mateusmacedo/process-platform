# Agentes operadores, parte 8 (#293): fornecedores reais pela lib de inferência e modo supervisionado

Issue: [#293](https://github.com/mateusmacedo/process-platform/issues/293) | Mãe: [#285](https://github.com/mateusmacedo/process-platform/issues/285) | Pontos: 8 | Prioridade: P2 | Depende de: parte 7 e #277 | Libera: parte 9 | Plano geral: [GH-285-agentes-operadores.md](../GH-285-agentes-operadores.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- **Definição do mantenedor**: a abstração é nossa, por porta e adaptadores, um adaptador por fornecedor, e fica em cima do LangChain4j. Nada próprio faz o papel da biblioteca. A porta e os adaptadores ficam numa lib só, em `packages/`, usada por este recurso e pela operação assistida.
- **De onde vêm os adaptadores**: a #277 escreve o adaptador da OpenAI e o da Anthropic na lib. Esta parte os usa e não escreve adaptador novo.
- **LangChain4j**: o BOM do Quarkus 3.40.1.2 (`quarkus-langchain4j-bom`) traz `quarkus-langchain4j` 1.13.4 e `langchain4j` 1.19.3, com os módulos da OpenAI e da Anthropic. Nenhum é dependência do repositório hoje.
- **Modelos candidatos** (US$ por milhão de tokens, entrada e saída): `claude-opus-5-6` 4 e 20; `claude-sonnet-5-6` 2 e 10; `gpt-6.3-astra` 8 e 40; `gpt-6.2-sol` 2 e 10. Nenhum está escolhido.
- **Retenção**: a OpenAI guarda registros de monitoramento por até 30 dias e não treina com dados da API. O `claude-opus-5-6` exige retenção de 30 dias. A regra de treino da Anthropic não foi apurada.
- **Segredo**: a leitura de um segredo tem exemplo em `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/SecretsManagerConnectionSecrets.java`.

## Passos

- [ ] 8.1 Receber do mantenedor as chaves, o teto de gasto e a amostra revisada. Pronto quando os segredos existem e os dois números estão no relatório.
- [ ] 8.2 Ligar ao executor os adaptadores da OpenAI e da Anthropic da lib de inferência, pelo fornecedor do cadastro do agente. Pronto quando o serviço compila, inclusive no build nativo, e não tem adaptador próprio de fornecedor.
- [ ] 8.3 O que a triagem pedir a mais de um fornecedor (recusa, resposta cortada ou saída fora do esquema) é mudado na lib, para os dois recursos. Pronto quando a suíte de contrato da lib passa nos três adaptadores.
- [ ] 8.4 Casos da avaliação e o roteiro: negação, finalidade ambígua, frase contraditória, instrução embutida e dado ausente, contra a amostra revisada. Pronto quando o relatório traz acerto, custo e tempo por fornecedor e modelo.
- [ ] 8.5 Levar a avaliação ao mantenedor, que escolhe os modelos. Pronto quando a escolha está no relatório.
- [ ] 8.6 Modo supervisionado: a contribuição do agente espera a revisão, e a pessoa revisa, assume e decide. Pronto quando concluir pelo agente é recusado nesse modo e a tela de revisão tem teste.
- [ ] 8.7 Custo e limites por espaço, e a devolução da tarefa quando o fornecedor cai ou a cota acaba. Pronto quando cada limite tem teste.
- [ ] 8.8 Observabilidade: versão do modelo, tokens, custo e duração por concessão, erros por fornecedor e o trace da chamada. Pronto quando cada sinal tem teste.
- [ ] 8.9 Guia: o que cada fornecedor retém, e o que muda no guia de fornecedor novo da lib. Pronto quando as checagens de texto passam.
- [ ] 8.10 Checagens locais, PR em rascunho, esteira verde e merge. Pronto quando a #293 fecha com a prova de cada critério.

## Riscos e o que conferir

- **Mudança na lib atinge os dois recursos**: o que esta parte mudar nos adaptadores passa pelos testes da operação assistida também.
- **O que a biblioteca não cobrir**: configurar, subir a versão ou levar ao mantenedor. Nenhum adaptador contorna o LangChain4j falando direto com o fornecedor.
- **Citação literal não prova a interpretação**: frase negativa ou contraditória pode ter citação certa e finalidade errada. É a amostra revisada que mede isso.
- **Gasto**: cada rodada tem o custo registrado, e o teto não é ultrapassado sem novo aval.
