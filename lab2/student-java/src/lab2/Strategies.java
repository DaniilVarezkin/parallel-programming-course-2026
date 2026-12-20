package lab2;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/* Стратегии выбора следующего потока.
 * FirstAlive — этап 1, Replay — этап 2, RandomPick — этап 3, Dfs — этап 4 (ограничение bound — этап 5).
 * enabled — номера потоков, которые могут сделать шаг, по возрастанию; last — прошлый выбранный (-1 в начале). */
public final class Strategies {
    private Strategies() { }

    /** Всегда первый поток из enabled. */
    public static final class FirstAlive implements Strategy {
        public int pick(List<Integer> enabled, int last) {
            return enabled.getFirst();
        }
    }

    /** Проигрывает трассу: на i-м решении выбирает поток trace[i] ('A' -> 0, 'B' -> 1). */
    public static final class Replay implements Strategy {
        private int i = 0;

        private final String trace;
        public Replay(String trace) {
            this.trace = trace;
        }

        /** Сбросить позицию в трассе перед прогоном. */
        public void beginRun() {
            i = 0;
        }

        public int pick(List<Integer> enabled, int last) {
            if (i >= trace.length())
                throw new IllegalStateException("trace too short at step " + i);
            int id = trace.charAt(i++) - 'A';
            if (!enabled.contains(id))
                throw new IllegalStateException(
                        "trace step " + (i - 1) + ": thread " + (char)('A'+id) + " not enabled " + enabled);
            return id;
        }
    }

    /** Случайный поток: enabled.get(rnd.nextInt(enabled.size())), rnd = new java.util.Random(seed). */
    public static final class RandomPick implements Strategy {
        private Random rnd;
        public RandomPick(long seed) {
            rnd = new Random(seed);
        }

        public int pick(List<Integer> enabled, int last) {
            return enabled.get(rnd.nextInt(enabled.size()));
        }
    }

    /** Stateless DFS по дереву выборов: каждый прогон идёт с нуля и повторяет префикс прошлого,
     *  на последней ещё не пройденной развилке берёт следующий вариант.
     *  bound — максимум вытеснений: на развилке отбрасываются варианты, которые увели бы счётчик больше bound. */
    public static final class Dfs implements Strategy {
        private final int bound;

        /** План следующего прогона: на каждом решении — ПОЗИЦИЯ в списке РАЗРЕШЁННЫХ вариантов. Живёт между прогонами. */
        private List<Integer> plan = new ArrayList<>();

        // Состояние текущего прогона:
        private int i;                            // номер текущего решения
        private int preemptions;                  // сколько вытеснений уже случилось
        private List<Integer> selected;           // какие позиции в allowed выбирали
        private List<Integer> counts;             // сколько было РАЗРЕШЁННЫХ вариантов на каждом шаге

        public Dfs(int bound) {
            this.bound = bound;
        }

        /** Подготовиться к новому прогону (обнулить факты прогона; plan НЕ трогаем). */
        public void beginRun() {
            i = 0;
            preemptions = 0;
            selected = new ArrayList<>();
            counts = new ArrayList<>();
        }

        public int pick(List<Integer> enabled, int last) {
            // вытеснение = переключаемся на другой поток, хотя прошлый (last) ещё может бежать
            boolean lastRunnable = enabled.contains(last);
            List<Integer> allowed = new ArrayList<>();       // позиции в enabled, допустимые по bound
            for (int p = 0; p < enabled.size(); p++) {
                boolean preempt = lastRunnable && enabled.get(p) != last;
                if (!preempt || preemptions < bound) {
                    allowed.add(p);
                }
            }

            int alt = (i < plan.size()) ? plan.get(i) : 0;    // индекс в allowed, иначе первый вариант
            int pos = allowed.get(alt);
            int chosen = enabled.get(pos);

            if (lastRunnable && chosen != last) {
                preemptions++;                                // случилось вытеснение
            }
            selected.add(alt);
            counts.add(allowed.size());
            i++;
            return chosen;
        }

        /** Выбрать следующий путь; false — дерево обойдено. */
        public boolean endRun() {
            for (int k = selected.size() - 1; k >= 0; k--) {
                if (selected.get(k) + 1 < counts.get(k)) {    // на этом шаге есть ещё разрешённый вариант
                    List<Integer> next = new ArrayList<>(selected.subList(0, k));
                    next.add(selected.get(k) + 1);             // берём следующий, хвост отрезаем
                    plan = next;
                    return true;
                }
            }
            return false;
        }
    }
}
