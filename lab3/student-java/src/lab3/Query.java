package lab3;

public record Query(String label, String text, int origin, int destination, int day) {
    public static Query parse(String label, String line, Schedule schedule) {
        String[] parts = line.strip().split("\\s+");
        if (parts.length != 3) throw new IllegalArgumentException("bad query: " + line);
        return new Query(label, String.join(" ", parts), airport(parts[0], schedule), airport(parts[1], schedule),
                Integer.parseInt(parts[2]));
    }

    private static int airport(String code, Schedule schedule) {
        int id = schedule.airportId(code);
        if (id < 0) throw new IllegalArgumentException("unknown airport: " + code);
        return id;
    }
}
