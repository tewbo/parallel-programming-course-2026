import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class StudentWorker {
    private static final int READ_LIMIT = 64;

    static int partition(String category, int partitions) {
        return (category.hashCode() % partitions + partitions) % partitions;
    }

    static void map(Broker.Chunk chunk, int partitions, int level, Broker broker) throws Exception {
        if (level == 1) {
            for (var rawRow : chunk.rows()) {
                var row = parseRow(rawRow);
                if (row == null) {
                    broker.dlq(rawRow);
                    continue;
                }
                if (row.status() == Status.PAID) {
                    var part = partition(row.category, partitions);
                    broker.append(part, row.orderId, row.category, row.amount);
                }
            }
        } else {
            HashMap<String, Long> sums = new HashMap<>();
            for (var rawRow : chunk.rows()) {
                var row = parseRow(rawRow);
                if (row == null) {
                    broker.dlq(rawRow);
                    continue;
                }
                if (row.status() == Status.PAID) {
                    sums.compute(row.category(),
                            (k, v) -> (v == null) ? row.amount() : v + row.amount());
                }
            }
            for (var entry : sums.entrySet()) {
                var part = partition(entry.getKey(), partitions);
                var key = chunk.id() + ":" + entry.getKey();
                broker.append(part, key, entry.getKey(), entry.getValue());
            }
        }
        broker.ack(chunk.tag());
    }

    static void reduce(int partition, int level, Broker broker) throws Exception {
        Map<String, Long> sums = new HashMap<>();
        Set<String> keys = new HashSet<>();
        int nextOffset;
        while (true) {
            nextOffset = broker.offset(partition);
            var batch = broker.read(partition, nextOffset, READ_LIMIT);
            switch (batch.state()) {
                case EOF -> {
                    for (var entry : sums.entrySet()) {
                        broker.result(partition, entry.getKey(), entry.getValue());
                    }
                    return;
                }
                case WAIT -> {
                    Thread.sleep(5);
                }
                case RECORDS -> {
                    for (var record : batch.records()) {
                        nextOffset = record.offset() + 1;
                        if (!keys.add(record.key())) {
                            continue;
                        }
                        sums.compute(record.category(),
                                (k, v) -> (v == null) ? record.value() : v + record.value());
                    }
                    broker.commit(partition, nextOffset);
                }
            }
        }
    }

    private static Row parseRow(String raw) {
        var parts = raw.split(",");
        if (parts.length != 4) {
            return null;
        }
        if (parts[0].isBlank() || parts[1].isBlank()) {
            return null;
        }
        int amount;
        try {
            amount = Integer.parseInt(parts[2]);
        } catch (NumberFormatException e) {
            return null;
        }
        if (amount < 0) {
            return null;
        }
        var status = switch (parts[3]) {
            case "PAID" -> Status.PAID;
            case "PENDING" -> Status.PENDING;
            case "CANCELLED" -> Status.CANCELED;
            default -> null;
        };
        if (status == null) {
            return null;
        }
        return new Row(parts[0], parts[1], amount, status);
    }

    private record Row(String orderId, String category, int amount, Status status) {
    }

    private enum Status {
        PAID, PENDING, CANCELED
    }
}
