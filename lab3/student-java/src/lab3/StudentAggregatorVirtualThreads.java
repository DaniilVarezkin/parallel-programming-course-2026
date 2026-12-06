package lab3;

import java.util.*;
import java.util.concurrent.*;

/**
 * Your stage 2 solution. Run: ./run.sh --impl lab3.StudentAggregator --rate 100
 */
public class StudentAggregatorVirtualThreads implements Aggregator {
    private final Kit kit;
    private final ExecutorService pool;
    private long marginMs = 0;
    private final Map<String, Semaphore> semaphores = new ConcurrentHashMap<>();

    public StudentAggregatorVirtualThreads(Kit kit) {
        this.kit = kit;
        pool = Executors.newVirtualThreadPerTaskExecutor();
        marginMs = kit.intOption("margin", 20);
    }

    @Override
    public CompletableFuture<Answer> search(Search s) {
        Map<PriceKey, CompletableFuture<PriceResult>> fetchedPrices = new HashMap<>();


        for (Search.Route route : s.routes()) {
            for (Flight flight : route.flights()) {
                semaphores.computeIfAbsent(flight.airline(), airline -> new Semaphore(kit.limit(airline)));
                fetchedPrices.computeIfAbsent(flight.priceKey(),
                        key -> fetchPrice(s, key, semaphores.get(flight.airline()))
                );
            }
        }

        return CompletableFuture
                .allOf(fetchedPrices.values().toArray(new CompletableFuture[0]))
                .thenApply(ignored -> {
                    List<Answer.RouteResult> routeResults = new ArrayList<>();
                    for (Search.Route route : s.routes()) {
                        int priceSum = 0;
                        boolean noSeats = false;
                        boolean hasUnknown = false;
                        for (Flight flight : route.flights()) {
                            // К этому моменту мы уже дождались всех ответов, поэтому можно использовать resultNow()
                            PriceResult priceResult = fetchedPrices.get(flight.priceKey()).resultNow();
                            if (priceResult.ok()) {
                                int flightPrice = priceResult.priceOf(flight.id());
                                if (flightPrice != -1) {
                                    priceSum += flightPrice;
                                } else {
                                    noSeats = true;
                                }
                            } else {
                                hasUnknown = true;
                            }
                        }
                        Answer.Status status = Answer.Status.PRICED;

                        if (noSeats) {
                            status = Answer.Status.NO_SEATS;
                        } else if (hasUnknown) {
                            status = Answer.Status.UNPRICED;
                            priceSum = 0;
                        }

                        routeResults.add(new Answer.RouteResult(status, priceSum));

                    }
                    return Answer.of(s, routeResults);
                });
    }

    private CompletableFuture<PriceResult> fetchPrice(Search s, PriceKey key, Semaphore semaphore) {


        return CompletableFuture.supplyAsync(() -> {
            boolean acquired = false;
            try {
                if(s.remaining().minusMillis(marginMs).toMillis() >= 0L) {
                    semaphore.acquire();
                    acquired = true;
                    PriceResult result = kit.client().get(key, s.id(), s.remaining().minusMillis(marginMs));
                    if (!result.ok()
                            && result.kind() == PriceResult.Kind.ERR
                            && s.remaining().minusMillis(marginMs).toMillis() >= 0L
                    ) {
                        result = kit.client().get(key, s.id(), s.remaining().minusMillis(marginMs));
                    }
                    return result;
                } else {
                    return PriceResult.TIMEOUT;
                }

            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return PriceResult.TIMEOUT;
            }
            finally {
                if(acquired)
                    semaphore.release();
            }
        }, pool);
    }

    @Override
    public void close() throws Exception {
        pool.close();
    }
}
