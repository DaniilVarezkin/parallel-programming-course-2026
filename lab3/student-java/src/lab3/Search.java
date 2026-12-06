package lab3;

import java.time.Duration;
import java.util.List;

/**
 * Один поиск: оцените стоимость кандидатов маршрутов и дайте ответ до {@code deadlineNanos} (масштаб System.nanoTime()).
 * Крайний срок — 300 мс после запланированного начала поиска.
 *
 * @param id идентификатор поиска, отправляйте его с каждым запросом авиакомпании для этого поиска
 * @param routes кандидаты маршрутов; ответ относится к ним по индексу в этом списке
 */
public record Search(long id, String from, String to, int day, List<Route> routes, long deadlineNanos) {

    /** A candidate route: 1–3 flights. */
    public record Route(List<Flight> flights) {
        public int durationMinutes() { return flights.get(flights.size() - 1).arr() - flights.get(0).dep(); }
    }

    public long remainingNanos() { return deadlineNanos - System.nanoTime(); }

    /** Time left until the deadline, never negative. */
    public Duration remaining() { return Duration.ofNanos(Math.max(0, remainingNanos())); }
}
