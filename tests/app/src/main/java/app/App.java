package app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.retry.annotation.EnableRetry;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

@SpringBootApplication
@EnableAsync
@EnableCaching
@EnableRetry
@EnableMethodSecurity
public class App {
    public static void main(String[] args) throws Exception {
        var context = new SpringApplicationBuilder(App.class).web(WebApplicationType.NONE).logStartupInfo(false).run(args);
        Truth.caller = Thread.currentThread();
        Shop shop = context.getBean(Shop.class);
        shop.outside(); shop.notPublic(); shop.callsItself(); shop.outer(); shop.order(); shop.callsHidden(); shop.sealed();
        shop.loops(); shop.throughProxy(); shop.callsCustom(); shop.branches(shop); shop.checks(); shop.pauses();
        context.getBean(ByHand.class).run();
        WholeClass whole = context.getBean(WholeClass.class);
        whole.first(); whole.fromPackage();

        Others others = context.getBean(Others.class);
        others.asyncOutside(); others.callsAsync();
        others.cachedOutside(1); others.cachedOutside(1); others.callsCached();
        for (Runnable one : new Runnable[] {others::retriedOutside, others::callsRetried, others::secretOutside, others::callsSecret}) {
            try { one.run(); } catch (RuntimeException expected) { }
        }
        Thread.sleep(500);
        for (String name : new String[] {"cachedOutside", "cachedItself"}) Truth.works.put(name, Truth.runs.get(name) == 1);
        for (String name : new String[] {"retriedOutside", "retriedItself"}) Truth.works.put(name, Truth.runs.get(name) == 2);
        for (String name : new String[] {"secretOutside", "secretItself"}) Truth.works.put(name, !Truth.runs.containsKey(name));
        Truth.works.forEach((name, works) -> System.out.println("TRUTH " + name + " " + (works ? "works" : "silent")));
        SpringApplication.exit(context);
    }
}
