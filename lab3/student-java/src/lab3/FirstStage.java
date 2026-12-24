package lab3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class FirstStage {
    public static void main(String[] args) throws IOException, InterruptedException {
        Path data = Path.of(option(args, "--data", "../data"));
        String mode = option(args, "--mode", "sequential");
        int threads = Integer.parseInt(option(args, "--threads", "" + Runtime.getRuntime().availableProcessors()));
        int threshold = Integer.parseInt(option(args, "--threshold", "1"));
        int repeat = Integer.parseInt(option(args, "--repeat", "1"));
        boolean showWork = Boolean.parseBoolean(option(args, "--work", "false"));

        Schedule schedule = Schedule.open(data.resolve("schedule.bin"));
        FlightIndex index = FlightIndex.build(schedule);
        List<Query> queries = readQueries(data.resolve("queries.txt"), schedule);

        for (int round = 0; round < repeat; round++) {
            for (Query query : queries) {
                long started = System.nanoTime();
                RouteSearch search = new RouteSearch(index, query);
                RouteCollector result = switch (mode) {
                    case "sequential" -> search.exploreAll();
                    case "threads" -> search.exploreAllThreads(threads);
                    case "fork-join" -> search.exploreAllForkJoin(threads, threshold);
                    default -> throw new IllegalArgumentException("unknown mode: " + mode);
                };
                long ms = (System.nanoTime() - started) / 1_000_000;
                print(query, result, ms);
                if (showWork) System.out.println("  work " + search.workByThread());
            }
        }
    }

    private static List<Query> readQueries(Path file, Schedule schedule) throws IOException {
        List<Query> queries = new ArrayList<>();
        for (String line : Files.readAllLines(file)) {
            if (!line.isBlank()) queries.add(Query.parse("Q" + (queries.size() + 1), line, schedule));
        }
        return queries;
    }

    private static void print(Query query, RouteCollector result, long ms) {
        StringBuilder out = new StringBuilder()
                .append(query.label()).append(' ').append(query.text())
                .append(" count=").append(result.count())
                .append(" ms=").append(ms).append('\n');
        for (Route route : result.top()) out.append("  ").append(route.format()).append('\n');
        System.out.print(out);
        System.out.flush();
    }

    private static String option(String[] args, String name, String fallback) {
        for (int i = 0; i + 1 < args.length; i++) {
            if (args[i].equals(name)) return args[i + 1];
        }
        return fallback;
    }
}
