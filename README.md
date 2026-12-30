# Java Stream API — A Starter’s Guide to Order Analysis

A school shop awards vouchers to its two largest paid orders. Two orders tie for second place. Should the winner change when the shop imports the same orders in a different sequence?

This Java 21 example uses eight orders to explore that question. It calculates revenue, groups sales by category and tests two ranking rules across all **40,320 possible input sequences**. The repository also contains the AsciiDoc sources for the accompanying technical paper by Adrian Waltner, 5EHIF, 2026/27.

## Run the example

Install **JDK 21** and open a terminal in the repository root. The program uses only the Java standard library. The sample data and tests are included in [OrderReport.java](src/main/java/OrderReport.java).

```sh
java --version
java src/main/java/OrderReport.java
```

Java compiles and runs the source file directly. A successful run prints the following output.

```text
Paid IDs: [101, 107, 105, 106, 103]
Paid cents: 12800
By category: {Paper=2100, Pens=1200, Tech=9500}
Top two: [105, 103]
First >= 3000: 105
Value only: 103 second = 20160, 107 second = 20160
With tie-break: 103 second = 40320
All checks passed.
```

## How the report works

Each order has an ID, a payment status and a list of items. Each line stores a category, a quantity and a unit price in cents. Five of the eight orders are paid. Together they contain 15 items across nine lines and account for **€128.00** in revenue.

The revenue calculation starts with two small methods.

```java
static Stream<Line> paidLines(Stream<Order> orders) {
    return orders.filter(Order::paid)
        .flatMap(order -> order.lines().stream());
}

static long streamTotal(List<Order> orders) {
    return paidLines(orders.stream())
        .mapToLong(Line::cents)
        .sum();
}
```

1. `filter` keeps paid orders and skips open or cancelled ones.
2. `flatMap` combines the separate lists of order lines into one stream.
3. `mapToLong` calculates each line’s value by multiplying quantity by unit price.
4. `sum` adds those values to produce the total in cents.

The other methods answer different questions about the same data.

| Method | Question | Stream operations |
| --- | --- | --- |
| `paidIds` | Which orders were paid, in input order? | `filter`, `map`, `toList` |
| `byCategory` | How much did each product category earn? | `collect`, `groupingBy`, `summingLong` |
| `topTwo` | Which two orders win vouchers? | `sorted`, `limit` |
| `firstAtLeast` | Which paid order first reaches a given amount? | `filter`, `findFirst` |
| `parallelTotal` | Can partial sums produce the same total? | `parallelStream`, `reduce` |

## Why the tie-breaker matters

Order 105 leads at €45.00. Orders 103 and 107 are both worth €28.50. When the program sorts by value alone, Java’s stable sort preserves the input order of tied entries. Whichever of the two appears first wins the second voucher.

The `RANK` comparator adds a second rule. When amounts match, the smaller order ID wins.

```java
static final Comparator<Amount> RANK =
    BY_VALUE.thenComparingInt(Amount::id);
```

The `permute` method tries every arrangement of the eight orders and records which ID finishes second.

| Ranking rule | Order 103 finishes second | Order 107 finishes second |
| --- | ---: | ---: |
| Highest value first | 20,160 | 20,160 |
| Highest value first, then lowest ID | 40,320 | 0 |

With the second rule, orders **105 and 103** win every time.

## Run and explore the tests

The checks run automatically with the example. They compare the loop, sequential stream and parallel stream totals. They also cover empty input, unpaid orders, missing search results, exact thresholds and ties. A failed check throws an `AssertionError` with the expected and actual values.

**Try a boundary test.** In `firstAtLeast`, temporarily change `>=` to `>` and run the program again. The `boundary` check fails because order 107 is worth exactly 2,850 cents. The stricter comparison skips it and returns order 105. Restore `>=` to make the check pass again.

## Build the technical paper

The [main AsciiDoc document](src/main/asciidoc/SY2627.5EHIF.Waltner.JavaStreamAPI.adoc) includes the [chapters](src/main/asciidoc/chapters/) and pulls Java listings directly from tagged sections of the source file. Keep the `tag::` and `end::` comments when editing the code.

The [Maven configuration](pom.xml) uses AsciidoctorJ and Asciidoctor PDF with the Spengergasse theme. The first build needs an internet connection to download Maven and its dependencies. Run the wrapper from the repository root.

| Platform | Command |
| --- | --- |
| macOS or Linux | `./mvnw` |
| Windows PowerShell | `.\mvnw.cmd` |

The build cleans the previous `target/` directory and writes the PDF to `target/asciidoc/pdf/SY2627.5EHIF.Waltner.JavaStreamAPI.pdf`.
