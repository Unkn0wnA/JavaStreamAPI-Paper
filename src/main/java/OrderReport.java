import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.summingLong;

/** Run from the repository root with java src/main/java/OrderReport.java */
public class OrderReport {
    // tag::model[]
    enum Status { PAID, OPEN, CANCELLED }

    record Line(String category, int quantity, long unitCents) {
        long cents() {
            return quantity * unitCents;
        }
    }

    record Order(int id, Status status, List<Line> lines) {
        Order {
            lines = List.copyOf(lines);
        }

        boolean paid() {
            return status == Status.PAID;
        }
    }
    // end::model[]

    static List<Order> sample() {
        Line book = new Line("Paper", 1, 350);
        Line mouse = new Line("Tech", 1, 2500);
        Line keyboard = new Line("Tech", 1, 4500);
        Line pen = new Line("Pens", 1, 200);
        Line twoBooks = new Line("Paper", 2, 350);
        return List.of(
            new Order(101, Status.PAID, List.of(twoBooks, pen)),
            new Order(102, Status.OPEN, List.of(keyboard)),
            new Order(107, Status.PAID, List.of(mouse, book)),
            new Order(104, Status.CANCELLED, List.of(new Line("Tech", 2, 2500))),
            new Order(105, Status.PAID, List.of(keyboard)),
            new Order(106, Status.PAID, List.of(new Line("Pens", 5, 200), twoBooks)),
            new Order(103, Status.PAID, List.of(mouse, book)),
            new Order(108, Status.OPEN, List.of(book))
        );
    }

    // tag::loop[]
    static long loopTotal(List<Order> orders) {
        long total = 0;
        for (Order order : orders) {
            if (!order.paid()) continue;
            for (Line line : order.lines()) {
                total += line.cents();
            }
        }
        return total;
    }
    // end::loop[]

    // tag::ids[]
    static List<Integer> paidIds(List<Order> orders) {
        return orders.stream()
            .filter(Order::paid)
            .map(Order::id)
            .toList();
    }
    // end::ids[]

    // tag::stream[]
    static Stream<Line> paidLines(Stream<Order> orders) {
        return orders.filter(Order::paid)
            .flatMap(order -> order.lines().stream());
    }

    static long streamTotal(List<Order> orders) {
        return paidLines(orders.stream())
            .mapToLong(Line::cents)
            .sum();
    }
    // end::stream[]

    // tag::group[]
    static Map<String, Long> byCategory(List<Order> orders) {
        return paidLines(orders.stream())
            .collect(groupingBy(
                Line::category,
                TreeMap::new,
                summingLong(Line::cents)
            ));
    }
    // end::group[]

    // tag::rank[]
    record Amount(int id, long cents) {}

    static Amount amount(Order order) {
        long value = order.lines().stream()
            .mapToLong(Line::cents).sum();
        return new Amount(order.id(), value);
    }

    static final Comparator<Amount> BY_VALUE =
        Comparator.comparingLong(Amount::cents).reversed();

    static final Comparator<Amount> RANK =
        BY_VALUE.thenComparingInt(Amount::id);

    static List<Integer> topTwo(List<Order> orders,
                                Comparator<Amount> rule) {
        return orders.stream()
            .filter(Order::paid)
            .map(OrderReport::amount)
            .sorted(rule)
            .limit(2)
            .map(Amount::id)
            .toList();
    }
    // end::rank[]

    // tag::search[]
    static Optional<Integer> firstAtLeast(List<Order> orders,
                                          long threshold) {
        return orders.stream()
            .filter(Order::paid)
            .map(OrderReport::amount)
            .filter(a -> a.cents() >= threshold)
            .map(Amount::id)
            .findFirst();
    }
    // end::search[]

    // tag::parallel[]
    static long parallelTotal(List<Order> orders) {
        return paidLines(orders.parallelStream())
            .mapToLong(Line::cents)
            .reduce(0L, Long::sum);
    }
    // end::parallel[]

    static void check(String label, Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }

    // Each recursive call fixes one more index. Swapping back restores the input.
    static void permute(List<Order> data, int index, int[] counts) {
        if (index == data.size()) {
            List<Integer> loose = topTwo(data, BY_VALUE);
            if (loose.equals(List.of(105, 103))) counts[0]++;
            else if (loose.equals(List.of(105, 107))) counts[1]++;
            else throw new AssertionError("Unexpected pair " + loose);
            check("tie-break", List.of(105, 103), topTwo(data, RANK));
            counts[2]++;
            return;
        }
        // tag::swaps[]
        for (int i = index; i < data.size(); i++) {
            Collections.swap(data, index, i);
            permute(data, index + 1, counts);
            Collections.swap(data, index, i);
        }
        // end::swaps[]
    }

    static void tests(List<Order> data) {
        check("paid IDs", List.of(101, 107, 105, 106, 103), paidIds(data));
        check("loop", 12800L, loopTotal(data));
        check("stream", 12800L, streamTotal(data));
        check("parallel", 12800L, parallelTotal(data));
        check("categories", Map.of("Paper", 2100L, "Pens", 1200L, "Tech", 9500L),
            byCategory(data));
        check("lines", 9L, paidLines(data.stream()).count());
        check("items", 15, paidLines(data.stream()).mapToInt(Line::quantity).sum());
        check("loose", List.of(105, 107), topTwo(data, BY_VALUE));
        check("strict", List.of(105, 103), topTwo(data, RANK));
        // tag::tests[]
        check("empty", 0L, streamTotal(List.of()));
        check("no match", Optional.empty(), firstAtLeast(data, 4501));
        check("boundary", Optional.of(107), firstAtLeast(data, 2850));
        check("first", Optional.of(105), firstAtLeast(data, 3000));
        // end::tests[]
        List<Order> unpaid = data.stream().filter(o -> !o.paid()).toList();
        check("no paid orders", 0L, streamTotal(unpaid));
        check("no groups", Map.of(), byCategory(unpaid));
        check("no ranking", List.of(), topTwo(unpaid, RANK));
        check("one order", List.of(101), topTwo(List.of(data.getFirst()), RANK));
        check("wrong identity", 16L, LongStream.of(7, 8).reduce(1L, Long::sum));
        // tag::message[]
        String message = firstAtLeast(data, 4501)
            .map(id -> "Order " + id)
            .orElse("No qualifying order");
        // end::message[]
        check("fallback", "No qualifying order", message);
        // tag::exercise[]
        long result = data.stream().filter(Order::paid)
            .map(OrderReport::amount)
            .filter(a -> a.cents() >= 1000)
            .mapToLong(Amount::cents).sum();
        // end::exercise[]
        check("exercise", 11900L, result);
    }

    public static void main(String[] args) {
        List<Order> data = sample();
        tests(data);
        System.out.println("Paid IDs: " + paidIds(data));
        System.out.println("Paid cents: " + streamTotal(data));
        System.out.println("By category: " + byCategory(data));
        System.out.println("Top two: " + topTwo(data, RANK));
        System.out.println("First >= 3000: " + firstAtLeast(data, 3000).orElseThrow());
        int[] counts = new int[3];
        permute(new ArrayList<>(data), 0, counts);
        check("103 second", 20160, counts[0]);
        check("107 second", 20160, counts[1]);
        check("all permutations", 40320, counts[2]);
        System.out.println("Value only: 103 second = " + counts[0]
            + ", 107 second = " + counts[1]);
        System.out.println("With tie-break: 103 second = " + counts[2]);
        System.out.println("All checks passed.");
    }
}
