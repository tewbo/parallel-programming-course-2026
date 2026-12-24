package lab3;

import java.util.concurrent.Executors;

public class VirtualAggregator extends PricingAggregator {
    public VirtualAggregator(Kit kit) {
        super(kit, Executors.newVirtualThreadPerTaskExecutor());
    }
}
