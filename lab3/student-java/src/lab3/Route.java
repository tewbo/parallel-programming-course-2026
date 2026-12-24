package lab3;

public record Route(int price, int duration, int first, int second, int third) implements Comparable<Route> {
    public static final int NONE = -1;

    @Override
    public int compareTo(Route other) {
        return -other.compareTo(price, duration, first, second, third);
    }

    public int compareTo(int otherPrice, int otherDuration, int otherFirst, int otherSecond, int otherThird) {
        int byPrice = Integer.compare(price, otherPrice);
        if (byPrice != 0) return byPrice;
        int byDuration = Integer.compare(duration, otherDuration);
        if (byDuration != 0) return byDuration;
        int byFirst = Integer.compare(first, otherFirst);
        if (byFirst != 0) return byFirst;
        int bySecond = Integer.compare(second, otherSecond);
        if (bySecond != 0) return bySecond;
        return Integer.compare(third, otherThird);
    }

    public String format() {
        StringBuilder flights = new StringBuilder().append(first);
        if (second != NONE) flights.append('-').append(second);
        if (third != NONE) flights.append('-').append(third);
        return price + " " + duration + " " + flights;
    }
}
