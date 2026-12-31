# Agentes operadores, parte 2 (#287): política de agente na etapa

Issue: [#287](https://github.com/mateusmacedo/process-platform/issues/287) | Mãe: [#285](https://github.com/mateusmacedo/process-platform/issues/285) | Pontos: 13 | Prioridade: P1 | Depende de: parte 1 | Libera: parte 4 | Plano geral: [GH-285-agentes-operadores.md](../GH-285-agentes-operadores.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- Os candidatos da tarefa humana estão no desenho (`StepCandidates`, `StepCandidate` e `Candidate`, em `packages/process-graph`) e viram pessoa, papel, grupo, cargo ou unidade na abertura (`TaskCandidate`, no `run`).
- O `Participant` do `packages/process-graph` é o participante da colaboração do BPMN (o Pool), e não o candidato da tarefa. A política de agente não muda o sentido dele.
- A semântica de execução é gravada na versão publicada, e a atual é a sexta (`Semantics.CURRENT`). Comportamento novo vale só para versões publicadas com a semântica nova.
- O despacho da tarefa (`task.dispatched.v1`) leva os candidatos com tipos fechados, sem campo livre no item. Um campo opcional novo no corpo é compatível (ADR 0031).
- O `process` já consulta o `access` (`AccessClient`, em `adapters/out/rest`).
- O pedido de compra de referência está em `apps/frontend/backoffice-e2e/src/support/process-service/samples/purchase-process.json`: a etapa `request` tem o campo `reason` (Justificativa, texto longo, opcional), e a `approve` é uma aprovação da Diretoria.
- O editor dos candidatos está em `apps/frontend/backoffice/src/app/(painel)/processos/properties/` (`assignee-field.tsx` e `candidate-rule-fields.tsx`).

## Passos

- [ ] 2.1 Levantar como o desenho guarda os candidatos e os campos da tarefa humana, e o que a publicação e a comparação de revisões leem. Pronto quando o levantamento está em `GH-285-levantamento/` e o formato da política está fechado.
- [ ] 2.2 `process-graph` e `process-document`: a política de executor na tarefa humana, com leitura e gravação do documento. Pronto quando o documento antigo é lido sem mudança, com teste.
- [ ] 2.3 `process`: regras da validação e da publicação (agente do espaço e ativo, só tarefa humana sem escolha de saída, campos que existem e equipe de retorno elegível) e a semântica nova. Pronto quando cada recusa tem teste e a versão publicada antes segue igual.
- [ ] 2.4 `run`: levar a política da versão no despacho, em campo opcional, com o esquema e os exemplos em `packages/contracts`. Pronto quando o `validate` do `contracts` e os testes do `run-worker` passam.
- [ ] 2.5 `task`: guardar a política com a tarefa na abertura. Pronto quando a tarefa de versão sem política nasce sem agente, inclusive a aberta a qualquer membro, com teste.
- [ ] 2.6 Painel: a seção "Agente" nas propriedades da etapa, com os estados. Pronto quando os testes de unidade e o e2e passam.
- [ ] 2.7 A cópia do pedido de compra com a etapa "Triar finalidade", como massa própria dos testes. Pronto quando ela publica e simula.
- [ ] 2.8 Observabilidade, documentação, PR em rascunho, esteira verde e merge. Pronto quando a #287 fecha com a prova de cada critério.

## Riscos e o que conferir

- **Consulta na publicação**: a publicação passa a depender do `access` para conferir o agente. A falha dele precisa de erro controlado, sem publicar.
- **Versões antigas**: a política só vale da semântica nova em diante. A migração de execução para uma versão com política é assunto da parte 7.
- **Campo livre no despacho**: o item de candidato é fechado, mas o corpo não. O campo novo fica no corpo.
