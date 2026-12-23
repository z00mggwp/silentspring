package app;

import java.util.Map;
import java.util.TreeMap;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** What really happened, measured inside the methods. */
final class Truth {
    static final Map<String, Boolean> works = new TreeMap<>();
    static final Map<String, Integer> runs = new TreeMap<>();
    static Thread caller;

    static void tx(String name) {
        works.put(name, TransactionSynchronizationManager.isActualTransactionActive());
    }

    static void noTx(String name) {
        works.put(name, !TransactionSynchronizationManager.isActualTransactionActive());
    }

    static void ownTx(String name) {
        String now = TransactionSynchronizationManager.getCurrentTransactionName();
        works.put(name, now != null && now.endsWith("." + name));
    }

    static synchronized void async(String name) {
        works.put(name, Thread.currentThread() != caller);
    }

    static int run(String name) {
        return runs.merge(name, 1, Integer::sum);
    }
}
