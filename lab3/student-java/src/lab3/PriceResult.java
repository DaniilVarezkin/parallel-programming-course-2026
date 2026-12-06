package lab3;

/**
 * Airline answer.
 * <ul>
 *   <li>{@code OK}: текущие цены на рейсы авиакомпании по сегменту, где еще есть места.
 *       Рейс этого сегмента, отсутствующий в списке, не имеет мест.</li>
 *   <li>{@code ERR}: временная ошибка, запрос можно повторить.</li>
 *   <li>{@code LIMIT}: Авиакомпания уже достигла своего лимита необработанных запросов; этот был отклонён.</li>
 *   <li>{@code TIMEOUT}: только из {@link AirlineClient#get}:нет ответа в течение установленного времени, запрос был отменен.</li>
 * </ul>
 */
public final class PriceResult {
    public enum Kind { OK, ERR, LIMIT, TIMEOUT }

    public static final PriceResult ERR = new PriceResult(Kind.ERR, new int[0], new int[0]);
    public static final PriceResult LIMIT = new PriceResult(Kind.LIMIT, new int[0], new int[0]);
    public static final PriceResult TIMEOUT = new PriceResult(Kind.TIMEOUT, new int[0], new int[0]);

    private final Kind kind;
    private final int[] flightIds, prices;

    PriceResult(Kind kind, int[] flightIds, int[] prices) {
        this.kind = kind;
        this.flightIds = flightIds;
        this.prices = prices;
    }

    public Kind kind() { return kind; }
    public boolean ok() { return kind == Kind.OK; }
    public int size() { return flightIds.length; }
    public int flightId(int i) { return flightIds[i]; }
    public int price(int i) { return prices[i]; }

    /** @return текущая цена билета, или -1, если её нет в ответе (нет мест). Имеет смысл только для OK. */
    public int priceOf(int flightId) {
        for (int i = 0; i < flightIds.length; i++) if (flightIds[i] == flightId) return prices[i];
        return -1;
    }

    @Override public String toString() { return kind == Kind.OK ? "OK(" + flightIds.length + " flights)" : kind.name(); }
}
