package app;

import jakarta.annotation.PostConstruct;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class Shop {
    private final ObjectProvider<Shop> self;

    Shop(ObjectProvider<Shop> self) {
        this.self = self;
    }

    @Transactional public void outside() { Truth.tx("outside"); }
    @Transactional void notPublic() { Truth.tx("notPublic"); }

    public void callsItself() { itself(); }
    @Transactional public void itself() { Truth.tx("itself"); }

    @Transactional public void outer() { Truth.tx("outer"); joined(); step(); }
    @Transactional public void joined() { Truth.tx("joined"); }
    private void step() { deeper(); }
    @Transactional public void deeper() { Truth.tx("deeper"); }

    @Transactional public void order() { Truth.tx("order"); ownLog(); }
    @Transactional(propagation = Propagation.REQUIRES_NEW) public void ownLog() { Truth.ownTx("ownLog"); }

    @Transactional(propagation = Propagation.NEVER) public void checks() { withoutOne(); needsOne(); }
    @Transactional(propagation = Propagation.NEVER) public void withoutOne() { Truth.noTx("withoutOne"); }
    @Transactional(readOnly = true) public void needsOne() { Truth.tx("needsOne"); }
    @Transactional public void pauses() { paused(); }
    @Transactional(propagation = Propagation.NOT_SUPPORTED) public void paused() { Truth.noTx("paused"); }

    public void callsHidden() { hidden(); }
    @Transactional private void hidden() { Truth.tx("hidden"); }
    @Transactional public final void sealed() { Truth.tx("sealed"); }

    public void loops() { List.of(1).forEach(i -> inLambda()); List.of(1).forEach(this::byReference); }
    @Transactional public void inLambda() { Truth.tx("inLambda"); }
    @Transactional public void byReference(int i) { Truth.tx("byReference"); }

    public void throughProxy() { self.getObject().proxied(); }
    @Transactional public void proxied() { Truth.tx("proxied"); }

    public void callsCustom() { custom(); }
    @Saves public void custom() { Truth.tx("custom"); }

    @PostConstruct @Transactional public void warmUp() { Truth.tx("warmUp"); }

    private void unused() { neverThisWay(); }
    public void branches(Shop other) { (other == null ? this : other).neverThisWay(); }
    @Transactional public void neverThisWay() { Truth.tx("neverThisWay"); }
}
