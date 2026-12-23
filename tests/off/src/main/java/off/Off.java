package off;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.retry.annotation.Retryable;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** The annotations are right, but nobody turned them on. Only transactions work, Spring Boot does that. */
@SpringBootApplication
public class Off {
    static int runs;

    @Service
    static class Work {
        @Async public void async(Thread caller) { say("EnableAsync", Thread.currentThread() != caller); }
        @Cacheable("a") public int cached() { return ++runs; }
        @Retryable public void retried() { runs++; throw new IllegalStateException(); }
        @PreAuthorize("denyAll()") public void secret() { say("EnableMethodSecurity", false); }
        @Transactional public void saved() { say("EnableTransactionManagement", TransactionSynchronizationManager.isActualTransactionActive()); }
    }

    static void say(String name, boolean works) {
        System.out.println("TRUTH " + name + " " + (works ? "works" : "silent"));
    }

    public static void main(String[] args) {
        Work work = new SpringApplicationBuilder(Off.class).web(WebApplicationType.NONE).logStartupInfo(false).run(args).getBean(Work.class);
        work.async(Thread.currentThread());
        work.cached();
        say("EnableCaching", work.cached() == 1);
        runs = 0;
        try { work.retried(); } catch (RuntimeException expected) { }
        say("EnableRetry", runs > 1);
        work.secret();
        work.saved();
    }
}
