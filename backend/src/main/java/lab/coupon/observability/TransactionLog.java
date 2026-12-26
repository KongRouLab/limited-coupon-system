package lab.coupon.observability;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

public final class TransactionLog {
    private static final Logger log = LoggerFactory.getLogger(TransactionLog.class);

    private TransactionLog() {}

    public static void track(String action, String field, Object id, Level committed) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                String outcome = switch (status) {
                    case STATUS_COMMITTED -> "committed";
                    case STATUS_ROLLED_BACK -> "rolled_back";
                    default -> "unknown";
                };
                Level level = status == STATUS_COMMITTED ? committed
                        : status == STATUS_ROLLED_BACK ? Level.DEBUG : Level.ERROR;
                log.atLevel(level).addKeyValue("event.action", action).addKeyValue(field, id)
                        .addKeyValue("transaction.result", outcome).log("Transaction completed");
            }
        });
    }
}
