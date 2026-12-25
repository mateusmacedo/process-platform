package dev.processplatform.process.adapters.in.rest;

/** Os documentos do editor que os testes mandam e leem. */
public final class Documents {

  /** Início, uma etapa e o Fim: publica sem erro. */
  public static final String VALID = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":40,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"task-1","type":"task","position":{"x":0,"y":120},\
      "data":{"label":"Primeira etapa","description":"Descreva a atividade."}},\
      {"id":"end","type":"end","position":{"x":40,"y":280},\
      "data":{"label":"Fim","outcome":"completed"}}],"edges":[\
      {"id":"start-task-1","source":"start","target":"task-1",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"task-1-end","source":"task-1","target":"end",\
      "sourceHandle":"out","targetHandle":"in"}]}}""";

  /** A mesma, com a etapa renomeada: o resumo do grafo muda. */
  public static final String RENAMED = VALID.replace("Primeira etapa",
      "Triagem");

  /** Uma etapa solta, sem Início nem Fim: a publicação recusa. */
  public static final String INVALID = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"a","type":"task","position":{"x":0,"y":0},\
      "data":{"label":"a"}}],"edges":[]}}""";

  private Documents() {
  }

  /**
   * O documento válido com a loja, que é o processo, o fornecedor, que é a
   * empresa e o papel dados, e o pedido que sai de {@code sourceElement}.
   */
  public static String collaborating(String companyId, String roleId,
      String sourceElement) {
    return VALID.replace("\"lanes\":[],", """
        "lanes":[],"declarations":{"collaboration":{"id":"col",
         "participants":[
          {"id":"p-loja","name":"Loja","processRef":{"self":true}},
          {"id":"p-fornecedor","name":"Fornecedor",
           "partnerEntityRefs":["%s"],"partnerRoleRefs":["%s"]}],
         "messageFlows":[{"id":"mf-pedido","name":"Pedido",
          "sourceRef":{"participantRef":"p-loja","elementRef":"%s"},
          "targetRef":{"participantRef":"p-fornecedor"}}]}},
        """.formatted(companyId, roleId, sourceElement));
  }
}
