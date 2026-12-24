package lab3;

import java.util.Arrays;

public final class FlightIndex {
    private static final int ID_BITS = 24;
    private static final int DEP_BITS = 16;
    private static final long ID_MASK = (1L << ID_BITS) - 1;

    public final int airportCount;

    public final int[] outStart;
    public final int[] outDep;
    public final int[] outArr;
    public final int[] outTo;
    public final int[] outPrice;
    public final int[] outId;

    public final int[] inStart;
    public final int[] inFrom;
    public final int[] inDep;
    public final int[] inArr;
    public final int[] inPrice;
    public final int[] inId;

    private FlightIndex(int airportCount, int flightCount) {
        this.airportCount = airportCount;
        outStart = new int[airportCount + 1];
        outDep = new int[flightCount];
        outArr = new int[flightCount];
        outTo = new int[flightCount];
        outPrice = new int[flightCount];
        outId = new int[flightCount];
        inStart = new int[airportCount + 1];
        inFrom = new int[flightCount];
        inDep = new int[flightCount];
        inArr = new int[flightCount];
        inPrice = new int[flightCount];
        inId = new int[flightCount];
    }

    public static FlightIndex build(Schedule schedule) {
        int flightCount = schedule.nFlights;
        if (flightCount > ID_MASK) throw new IllegalArgumentException("too many flights: " + flightCount);
        FlightIndex index = new FlightIndex(schedule.nAirports, flightCount);
        index.fillOutgoing(schedule, sortedByOriginAndDeparture(schedule));
        index.fillIncoming();
        return index;
    }

    private static long[] sortedByOriginAndDeparture(Schedule schedule) {
        long[] keys = new long[schedule.nFlights];
        for (int id = 0; id < keys.length; id++) {
            int dep = schedule.dep(id);
            if (dep < 0 || dep >= 1 << DEP_BITS) throw new IllegalArgumentException("departure out of range: " + dep);
            keys[id] = (long) schedule.from(id) << (DEP_BITS + ID_BITS) | (long) dep << ID_BITS | id;
        }
        Arrays.parallelSort(keys);
        return keys;
    }

    private void fillOutgoing(Schedule schedule, long[] sortedKeys) {
        for (int pos = 0; pos < sortedKeys.length; pos++) {
            int id = (int) (sortedKeys[pos] & ID_MASK);
            outStart[schedule.from(id) + 1]++;
            outDep[pos] = schedule.dep(id);
            outArr[pos] = schedule.arr(id);
            outTo[pos] = schedule.to(id);
            outPrice[pos] = schedule.price(id);
            outId[pos] = id;
        }
        prefixSums(outStart);
    }

    private void fillIncoming() {
        for (int to : outTo) inStart[to + 1]++;
        prefixSums(inStart);
        int[] next = Arrays.copyOf(inStart, airportCount);
        for (int from = 0; from < airportCount; from++) {
            for (int src = outStart[from]; src < outStart[from + 1]; src++) {
                int dst = next[outTo[src]]++;
                inFrom[dst] = from;
                inDep[dst] = outDep[src];
                inArr[dst] = outArr[src];
                inPrice[dst] = outPrice[src];
                inId[dst] = outId[src];
            }
        }
    }

    private static void prefixSums(int[] counts) {
        for (int i = 1; i < counts.length; i++) counts[i] += counts[i - 1];
    }

    public static int lowerBound(int[] sorted, int lo, int hi, int value) {
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (sorted[mid] < value) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }
}
