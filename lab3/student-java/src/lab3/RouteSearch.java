package lab3;

import static lab3.FlightIndex.lowerBound;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveTask;

public final class RouteSearch {
    private static final int MINUTES_PER_DAY = 1440;
    private static final int MIN_TRANSFER = 60;
    private static final int MAX_TRANSFER = 360;

    private final FlightIndex index;
    private final int origin;
    private final int destination;
    private final int firstFlightsFrom;
    private final int firstFlightsTo;
    private final int[] lastLegStart;
    private final Map<String, Long> workByThread = new ConcurrentHashMap<>();

    public RouteSearch(FlightIndex index, Query query) {
        this.index = index;
        origin = query.origin();
        destination = query.destination();
        int originFrom = index.outStart[origin];
        int originTo = index.outStart[origin + 1];
        firstFlightsFrom = lowerBound(index.outDep, originFrom, originTo, query.day() * MINUTES_PER_DAY);
        firstFlightsTo = lowerBound(index.outDep, firstFlightsFrom, originTo, (query.day() + 1) * MINUTES_PER_DAY);
        lastLegStart = new int[index.airportCount + 1];
        buildLastLegs();
    }

    private void buildLastLegs() {
        int from = index.inStart[destination];
        int to = index.inStart[destination + 1];
        for (int pos = from; pos < to; pos++) {
            int transfer = index.inFrom[pos];
            lastLegStart[transfer + 1]++;
        }
        lastLegStart[0] = from;
        for (int i = 1; i < lastLegStart.length; i++) lastLegStart[i] += lastLegStart[i - 1];
    }

    public int firstFlightsFrom() {
        return firstFlightsFrom;
    }

    public int firstFlightsTo() {
        return firstFlightsTo;
    }

    public Map<String, Long> workByThread() {
        return new TreeMap<>(workByThread);
    }

    public RouteCollector exploreAll() {
        RouteCollector collector = new RouteCollector();
        explore(firstFlightsFrom, firstFlightsTo, collector);
        return collector;
    }

    public void explore(int from, int to, RouteCollector collector) {
        for (int first = from; first < to; first++) exploreFirstFlight(first, collector);
    }

    private void exploreFirstFlight(int first, RouteCollector collector) {
        int stop = index.outTo[first];
        if (stop == origin) return;
        int price = index.outPrice[first];
        int dep = index.outDep[first];
        int arr = index.outArr[first];
        int id = index.outId[first];
        if (stop == destination) {
            collector.countRoutes(1);
            collector.offer(price, arr - dep, id, Route.NONE, Route.NONE);
            return;
        }
        int stopEnd = index.outStart[stop + 1];
        int secondFrom = lowerBound(index.outDep, index.outStart[stop], stopEnd, arr + MIN_TRANSFER);
        int secondTo = lowerBound(index.outDep, secondFrom, stopEnd, arr + MAX_TRANSFER + 1);
        for (int second = secondFrom; second < secondTo; second++) {
            exploreSecondFlight(stop, dep, price, id, second, collector);
        }
    }

    private void exploreSecondFlight(int firstStop, int dep, int firstPrice, int firstId, int second,
            RouteCollector collector) {
        int stop = index.outTo[second];
        if (stop == origin || stop == firstStop) return;
        int price = firstPrice + index.outPrice[second];
        int arr = index.outArr[second];
        int id = index.outId[second];
        if (stop == destination) {
            collector.countRoutes(1);
            collector.offer(price, arr - dep, firstId, id, Route.NONE);
            return;
        }
        int legsEnd = lastLegStart[stop + 1];
        if (lastLegStart[stop] == legsEnd) return;
        int thirdFrom = lowerBound(index.inDep, lastLegStart[stop], legsEnd, arr + MIN_TRANSFER);
        int thirdTo = lowerBound(index.inDep, thirdFrom, legsEnd, arr + MAX_TRANSFER + 1);
        collector.countRoutes(thirdTo - thirdFrom);
        for (int third = thirdFrom; third < thirdTo; third++) {
            collector.offer(price + index.inPrice[third], index.inArr[third] - dep, firstId, id, index.inId[third]);
        }
    }

    public RouteCollector exploreAllThreads(int threads) throws InterruptedException {
        int total = firstFlightsTo - firstFlightsFrom;
        RouteCollector[] collectors = new RouteCollector[threads];
        Thread[] workers = new Thread[threads];
        for (int i = 0; i < threads; i++) {
            int from = firstFlightsFrom + total * i / threads;
            int to = firstFlightsFrom + total * (i + 1) / threads;
            RouteCollector collector = new RouteCollector();
            collectors[i] = collector;
            workers[i] = new Thread(() -> explore(from, to, collector));
            workers[i].start();
        }
        RouteCollector result = new RouteCollector();
        for (int i = 0; i < threads; i++) {
            workers[i].join();
            workByThread.put("thread-" + i, collectors[i].count());
            result.merge(collectors[i]);
        }
        return result;
    }

    public RouteCollector exploreAllForkJoin(int threads, int threshold) {
        try (ForkJoinPool pool = new ForkJoinPool(threads)) {
            return pool.invoke(new ExploreTask(firstFlightsFrom, firstFlightsTo, threshold));
        }
    }

    private final class ExploreTask extends RecursiveTask<RouteCollector> {
        private final int from;
        private final int to;
        private final int threshold;

        ExploreTask(int from, int to, int threshold) {
            this.from = from;
            this.to = to;
            this.threshold = threshold;
        }

        @Override
        protected RouteCollector compute() {
            if (to - from <= threshold) {
                RouteCollector collector = new RouteCollector();
                explore(from, to, collector);
                workByThread.merge(Thread.currentThread().getName(), collector.count(), Long::sum);
                return collector;
            }
            int middle = (from + to) / 2;
            ExploreTask left = new ExploreTask(from, middle, threshold);
            ExploreTask right = new ExploreTask(middle, to, threshold);
            left.fork();
            RouteCollector result = right.compute();
            result.merge(left.join());
            return result;
        }
    }
}
