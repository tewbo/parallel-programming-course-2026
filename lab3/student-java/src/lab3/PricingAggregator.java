package lab3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class PricingAggregator implements Aggregator {
    private final AirlineClient client;
    private final ExecutorService workers;
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private final Map<String, Semaphore> limits = new HashMap<>();
    private final long marginNanos;

    public PricingAggregator(Kit kit, ExecutorService workers) {
        this.client = kit.client();
        this.workers = workers;
        this.marginNanos = TimeUnit.MILLISECONDS.toNanos(kit.intOption("marginMs", 20));
        for (String airline : kit.limits().keySet()) limits.put(airline, new Semaphore(kit.limit(airline)));
    }

    @Override
    public CompletableFuture<Answer> search(Search s) {
        return new SearchRun(s).start();
    }

    @Override
    public void close() {
        timer.shutdownNow();
        workers.shutdownNow();
    }

    private final class SearchRun {
        private final Search search;
        private final CompletableFuture<Answer> answer = new CompletableFuture<>();
        private final Map<PriceKey, PriceResult> prices = new ConcurrentHashMap<>();
        private final Map<PriceKey, PriceCall> callsInFlight = new ConcurrentHashMap<>();
        private final AtomicBoolean finished = new AtomicBoolean();
        private final Queue<Future<?>> tasks = new ConcurrentLinkedQueue<>();

        SearchRun(Search search) {
            this.search = search;
        }

        CompletableFuture<Answer> start() {
            Set<PriceKey> keys = new HashSet<>();
            for (Search.Route route : search.routes()) {
                for (Flight flight : route.flights()) keys.add(flight.priceKey());
            }

            AtomicInteger keysLeft = new AtomicInteger(keys.size());
            for (PriceKey key : keys) {
                tasks.add(workers.submit(() -> {
                    PriceResult result = fetch(key);
                    if (result.ok()) prices.put(key, result);
                    if (keysLeft.decrementAndGet() == 0) finish();
                    return null;
                }));
            }

            timer.schedule(this::finish, search.remainingNanos() - marginNanos / 2, TimeUnit.NANOSECONDS);
            return answer;
        }

        private void finish() {
            if (!finished.compareAndSet(false, true)) return;
            for (Map.Entry<PriceKey, PriceCall> entry : callsInFlight.entrySet()) {
                PriceCall call = entry.getValue();
                if (call.cancel()) continue;
                PriceResult result = call.future().exceptionally(e -> PriceResult.TIMEOUT).join();
                if (result.ok()) prices.putIfAbsent(entry.getKey(), result);
            }
            for (Future<?> task : tasks) task.cancel(true);
            answer.complete(buildAnswer(search, prices));
        }

        private PriceResult fetch(PriceKey key) throws InterruptedException {
            Semaphore limit = limits.get(key.airline());
            while (timeLeft() > 0 && !finished.get()) {
                if (!limit.tryAcquire(timeLeft(), TimeUnit.NANOSECONDS)) break;
                PriceResult result = ask(key, limit);
                if (result.kind() != PriceResult.Kind.ERR) return result;
            }
            return PriceResult.TIMEOUT;
        }

        private PriceResult ask(PriceKey key, Semaphore limit) throws InterruptedException {
            PriceCall call = client.getAsync(key, search.id());
            call.future().whenComplete((result, error) -> limit.release());
            callsInFlight.put(key, call);
            if (finished.get()) {
                call.cancel();
                return PriceResult.TIMEOUT;
            }
            return await(call);
        }

        private PriceResult await(PriceCall call) throws InterruptedException {
            try {
                return call.future().get(Math.max(0, timeLeft()), TimeUnit.NANOSECONDS);
            } catch (TimeoutException e) {
                call.cancel();
                return resultOf(call);
            } catch (CancellationException | ExecutionException e) {
                return PriceResult.TIMEOUT;
            } catch (InterruptedException e) {
                call.cancel();
                throw e;
            }
        }

        private static PriceResult resultOf(PriceCall call) {
            return call.future().exceptionally(e -> PriceResult.TIMEOUT).getNow(PriceResult.TIMEOUT);
        }

        private long timeLeft() {
            return search.remainingNanos() - marginNanos;
        }
    }

    private static Answer buildAnswer(Search s, Map<PriceKey, PriceResult> prices) {
        List<Answer.RouteResult> results = new ArrayList<>();
        for (Search.Route route : s.routes()) results.add(priceRoute(route, prices));
        return Answer.of(s, results);
    }

    private static Answer.RouteResult priceRoute(Search.Route route, Map<PriceKey, PriceResult> prices) {
        int total = 0;
        boolean unpriced = false;
        for (Flight flight : route.flights()) {
            PriceResult result = prices.get(flight.priceKey());
            if (result == null) {
                unpriced = true;
                continue;
            }
            int price = result.priceOf(flight.id());
            if (price < 0) return Answer.RouteResult.NO_SEATS;
            total += price;
        }
        return unpriced ? Answer.RouteResult.UNPRICED : Answer.RouteResult.priced(total);
    }
}
