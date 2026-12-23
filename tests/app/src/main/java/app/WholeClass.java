package app;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class WholeClass {
    public void first() { Truth.tx("first"); second(); }
    public void second() { Truth.tx("second"); }
    void fromPackage() { third(); }
    public void third() { Truth.tx("third"); }
}
