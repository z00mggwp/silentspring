package app;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class ByHand {
    private final TransactionTemplate template;

    ByHand(TransactionTemplate template) {
        this.template = template;
    }

    public void run() { template.executeWithoutResult(status -> templated()); }
    @Transactional public void templated() { Truth.tx("templated"); }
}
