package lab3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ответ на поиск: один результат на каждый кандидата маршрут (в том же порядке, что и {@link Search#routes()}) и верхний.
 *
 * <ul>
 *   <li>PRICED(цена): каждый рейс маршрута имеет актуальную цену; цена = их сумма.</li>
 *   <li>NO_SEATS: Авиакомпания ответила «ОК», и один из рейсов маршрута не указан в её ответе.</li>
 *   <li>UNPRICED: нет ответа ОК до крайнего срока хотя бы для одного рейса маршрута.</li>
 * </ul>
 *Постройте это с помощью {@link #of}, который также вычисляет верх.
 */
public record Answer(List<RouteResult> routes, List<Integer> top) {
    public enum Status { PRICED, NO_SEATS, UNPRICED }

    public record RouteResult(Status status, int price) {
        public static RouteResult priced(int price) { return new RouteResult(Status.PRICED, price); }
        public static final RouteResult NO_SEATS = new RouteResult(Status.NO_SEATS, 0);
        public static final RouteResult UNPRICED = new RouteResult(Status.UNPRICED, 0);
    }

    public static final int TOP = 10;

    /** Верх: индексы МАРКИРОВАННЫХ ценой маршрутов по цене, затем по продолжительности, затем по индексу; максимум {@link #TOP}.*/
    public static Answer of(Search s, List<RouteResult> results) {
        if (results.size() != s.routes().size()) throw new IllegalArgumentException("one result per route expected");
        List<Integer> priced = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) if (results.get(i).status() == Status.PRICED) priced.add(i);
        priced.sort(Comparator.<Integer>comparingInt(i -> results.get(i).price())
                .thenComparingInt(i -> s.routes().get(i).durationMinutes())
                .thenComparingInt(i -> i));
        return new Answer(List.copyOf(results), List.copyOf(priced.subList(0, Math.min(TOP, priced.size()))));
    }

    public boolean partial() {
        for (RouteResult r : routes) if (r.status() == Status.UNPRICED) return true;
        return false;
    }
}
