package lab3;

import java.util.concurrent.Executors;

public class BlockingAggregator extends PricingAggregator {
    public BlockingAggregator(Kit kit) {
        super(kit, Executors.newFixedThreadPool(kit.intOption("pool", 200)));
    }
}
