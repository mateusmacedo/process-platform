package dev.processplatform.run.worker.adapters.in.engine;

/**
 * NOTE: determinístico e sem atividade: a resposta depende só da entrada, e o
 * replay do histórico repete o mesmo resultado.
 */
public class EchoVerification implements VerificationWorkflow {

  static final String SIGNATURE = "run-worker";

  @Override
  public String verify(String token) {
    return SIGNATURE + ":" + token;
  }
}
