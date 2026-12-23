package silentspring;

import java.util.List;
import java.util.Set;

/** The annotations that only work through a proxy, and the switch that turns each of them on. */
enum Kind {
    TRANSACTIONAL("runs without its transaction",
            Set.of("org/springframework/transaction/annotation/Transactional", "jakarta/transaction/Transactional", "javax/transaction/Transactional"),
            // Spring Boot turns transactions on by itself
            List.of(), Set.of("org/springframework/transaction/annotation/EnableTransactionManagement")),
    ASYNC("runs in the same thread, and the caller waits for it",
            Set.of("org/springframework/scheduling/annotation/Async"),
            List.of("@EnableAsync"), Set.of("org/springframework/scheduling/annotation/EnableAsync")),
    CACHE("is not cached",
            Set.of("org/springframework/cache/annotation/Cacheable", "org/springframework/cache/annotation/CachePut",
                    "org/springframework/cache/annotation/CacheEvict", "org/springframework/cache/annotation/Caching"),
            List.of("@EnableCaching"), Set.of("org/springframework/cache/annotation/EnableCaching")),
    RETRY("is not tried again",
            Set.of("org/springframework/retry/annotation/Retryable"),
            List.of("@EnableRetry"), Set.of("org/springframework/retry/annotation/EnableRetry")),
    RESILIENT("is not tried again",
            Set.of("org/springframework/resilience/annotation/Retryable", "org/springframework/resilience/annotation/ConcurrencyLimit"),
            List.of("@EnableResilientMethods"), Set.of("org/springframework/resilience/annotation/EnableResilientMethods")),
    SECURITY("is not checked: everybody may call it",
            Set.of("org/springframework/security/access/prepost/PreAuthorize", "org/springframework/security/access/prepost/PostAuthorize",
                    "org/springframework/security/access/annotation/Secured"),
            List.of("@EnableMethodSecurity"), Set.of("org/springframework/security/config/annotation/method/configuration/EnableMethodSecurity",
                    "org/springframework/security/config/annotation/method/configuration/EnableGlobalMethodSecurity",
                    "org/springframework/security/config/annotation/method/configuration/EnableReactiveMethodSecurity"));

    final String effect;
    final Set<String> annotations;
    final List<String> switchName;
    final Set<String> switches;

    Kind(String effect, Set<String> annotations, List<String> switchName, Set<String> switches) {
        this.effect = effect;
        this.annotations = annotations;
        this.switchName = switchName;
        this.switches = switches;
    }

    static Kind of(String annotation) {
        for (Kind kind : values()) if (kind.annotations.contains(annotation)) return kind;
        return null;
    }
}
