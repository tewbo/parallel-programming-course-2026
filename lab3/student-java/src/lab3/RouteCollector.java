package lab3;

import java.util.Arrays;
import java.util.List;

public final class RouteCollector {
    public static final int TOP_SIZE = 10;

    private final Route[] top = new Route[TOP_SIZE];
    private int size;
    private long count;

    public long count() {
        return count;
    }

    public List<Route> top() {
        return List.of(Arrays.copyOf(top, size));
    }

    public void countRoutes(long routes) {
        count += routes;
    }

    public boolean mayAccept(int price) {
        return size < TOP_SIZE || price <= top[size - 1].price();
    }

    public void offer(int price, int duration, int first, int second, int third) {
        if (size == TOP_SIZE && top[size - 1].compareTo(price, duration, first, second, third) <= 0) return;
        insert(new Route(price, duration, first, second, third));
    }

    public void merge(RouteCollector other) {
        count += other.count;
        for (int i = 0; i < other.size; i++) {
            if (mayAccept(other.top[i].price())) insert(other.top[i]);
        }
    }

    private void insert(Route route) {
        if (size == TOP_SIZE && route.compareTo(top[size - 1]) >= 0) return;
        int pos = size < TOP_SIZE ? size++ : size - 1;
        while (pos > 0 && route.compareTo(top[pos - 1]) < 0) {
            top[pos] = top[pos - 1];
            pos--;
        }
        top[pos] = route;
    }
}
