package app;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.retry.annotation.Retryable;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

@Service
class Others {
    @Async public void asyncOutside() { Truth.async("asyncOutside"); }
    public void callsAsync() { asyncItself(); }
    @Async public void asyncItself() { Truth.async("asyncItself"); }

    @Cacheable("a") public String cachedOutside(int i) { return "" + Truth.run("cachedOutside"); }
    public void callsCached() { cachedItself(1); cachedItself(1); }
    @Cacheable("b") public String cachedItself(int i) { return "" + Truth.run("cachedItself"); }

    @Retryable public void retriedOutside() { if (Truth.run("retriedOutside") == 1) throw new IllegalStateException("once"); }
    public void callsRetried() { retriedItself(); }
    @Retryable public void retriedItself() { if (Truth.run("retriedItself") == 1) throw new IllegalStateException("once"); }

    @PreAuthorize("denyAll()") public void secretOutside() { Truth.run("secretOutside"); }
    public void callsSecret() { secretItself(); }
    @PreAuthorize("denyAll()") public void secretItself() { Truth.run("secretItself"); }
}
