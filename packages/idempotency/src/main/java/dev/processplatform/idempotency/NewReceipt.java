package dev.processplatform.idempotency;

/** O recibo a gravar, na mesma gravação da mudança. */
public record NewReceipt(ReceiptScope scope, String requestHash,
    Object result) {
}
