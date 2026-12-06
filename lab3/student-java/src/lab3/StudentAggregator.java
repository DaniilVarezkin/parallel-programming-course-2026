package lab3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Your stage 2 solution. Run: ./run.sh --impl lab3.StudentAggregator --rate 100
 */
public class StudentAggregator implements Aggregator {
    private final Kit kit;
    private ExecutorService pool;
    private long marginMs = 0;

    public StudentAggregator(Kit kit) {
        this.kit = kit;
        pool = Executors.newFixedThreadPool(kit.intOption("pool", 64));
        marginMs = kit.intOption("margin", 0);
    }

    @Override
    public CompletableFuture<Answer> search(Search s) {
        Map<PriceKey, CompletableFuture<PriceResult>> fetchedPrices = new HashMap<>();


        for (Search.Route route : s.routes()) {
            for (Flight flight : route.flights()) {
                fetchedPrices.computeIfAbsent(flight.priceKey(), key -> fetchPrice(s, key));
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

                        if(noSeats) {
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

    private CompletableFuture<PriceResult> fetchPrice(Search s, PriceKey key) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                PriceResult result =  kit.client().get(key, s.id(), s.remaining().minusMillis(marginMs));
                if(!result.ok()
                        && result.kind() == PriceResult.Kind.ERR
                        && s.remaining().minusMillis(marginMs).toMillis() >= 0L
                ) {
                    result =  kit.client().get(key, s.id(), s.remaining().minusMillis(marginMs));
                }
                return result;
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return PriceResult.TIMEOUT;
            }
        }, pool);
    }

    @Override
    public void close() throws Exception {
        pool.close();
    }
}
