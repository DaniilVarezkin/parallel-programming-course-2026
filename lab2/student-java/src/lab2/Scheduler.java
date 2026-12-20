package lab2;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/* Этап 1: планировщик, который ведёт настоящие потоки строго по одному (передача хода через семафоры).
 * Этап 2: обнаружение deadlock в главном цикле и корректное завершение застрявших потоков.
 * Внутреннее устройство (свои классы, семафоры, вспомогательные методы для Shared и SchedLock) придумываете сами. */
public final class Scheduler {
    /**
     * Если true, каждая операция с общими данными добавляет строку в log. Выставляет runner.
     */
    boolean logging;
    /**
     * Лог прогона: строки "<поток>  <операция>", например "A  lock mu", "A  balance -> 100".
     */
    final List<String> log = new ArrayList<>();
    /**
     * null, если deadlock не было; иначе "held={a:A, b:B}" (этап 2).
     */
    String deadlock;

    private int last = -1;

    /** true после фиксации deadlock: застрявшие потоки разбуживаются и раскручиваются исключением. */
    volatile boolean aborted = false;

    /** Сигнал аварийного завершения прогона (deadlock): раскручивает стек застрявшего потока. */
    static final class AbortRunException extends RuntimeException { }

    private final Semaphore scheduleSemaphore = new Semaphore(0);

    private final StringBuilder traceSb = new StringBuilder();

    private static final ThreadLocal<Scheduler> _current = new ThreadLocal<>();

    final List<ThreadInfo> threads = new ArrayList<>();

    public static List<ThreadInfo> getThreads() {
        return current().threads;
    }

    private List<SchedLock> locks = new ArrayList<>();

    public List<SchedLock> getLocks() {
        return locks;
    }

    public static Scheduler current() {
        Scheduler s = _current.get();
        if (s == null) {
            throw new IllegalStateException("Вызов вне потока");
        }
        return s;
    }

    public static void setCurrent(Scheduler scheduler) {
        _current.remove();
        _current.set(scheduler);
    }

    public static void release() {
        current().scheduleSemaphore.release();
    }

    public static void acquire() throws InterruptedException {
        current().scheduleSemaphore.acquire();
    }

    public static void log(String s) {
        char threadLetter = currentThread().letter();
        current().log.add(threadLetter + "  " + s);
    }

    public Scheduler() {
        _current.set(this);
    }

    private int currentId = 0;

    private int getNextId() {
        return currentId++;
    }

    /**
     * Зарегистрировать поток. Потоки получают буквы A, B, C… в порядке вызова spawn.
     */
    public void spawn(Runnable body) {
        Semaphore threadSemaphore = new Semaphore(0);

        var info = new ThreadInfo(
                getNextId(),
                threadSemaphore,
                this,
                body);

        threads.add(info);
    }

    /**
     * Запустить потоки и вести их по одному: на каждой паузе спросить strategy.pick(enabled, last).
     */
    public void run(Strategy strategy) {
        // По очереди запускаем потоки до первой паузы
        for (var thread : threads) {
            thread.start();
            try {
                Scheduler.acquire();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        var enabled = computeEnabled();
        while (!enabled.isEmpty()) {
            var nextId = strategy.pick(enabled, last);
            last = nextId;

            try {
                var info = threads.get(nextId);
                info.state = ThreadInfo.State.WORK;
                releaseThread(info);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }

            enabled = computeEnabled();
        }

        detectDeadlock();
        if (deadlock != null) {
            aborted = true;
            for (var t : threads) {
                if (!t.isFinished()) {
                    t.release();     // разбудить застрявших
                }
            }
            for (var t : threads) {
                try {
                    t.join();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private void detectDeadlock() {
        var aliveThreads = threads
                .stream()
                .filter(t -> !t.isFinished())
                .toList();

        if (!aliveThreads.isEmpty()) {
            var s = locks
                    .stream()
                    .filter(l -> l.owner != null)
                    .map(l -> "%s:%s".formatted(l.name, l.owner.letter()))
                    .collect(Collectors.joining(", "));
            deadlock = "held={%s}".formatted(s);
        }
    }

    /**
     * Трасса прогона: буквы потоков, выбранных во всех решениях подряд, например "AAAABB".
     */
    public String traceString() {
        return traceSb.toString();
    }

    /**
     * window() из тестовых программ: пауза перед следующей операцией с общими данными обязательна.
     */
    public static void point() {
        currentThread().needPause = true;
        if (current().logging) {
            log("window");
        }
    }


    /** Ждать, пока cond не станет true. Поток отдаёт ход; если cond ложно, он не попадает
     *  в enabled, пока условие не выполнится. Когда true — лог "await done", и (как point())
     *  пауза перед следующей операцией обязательна. */
    public static void await(BooleanSupplier cond) {
        ThreadInfo me = currentThread();
        me.cond = cond;
        acquireThread(me);            // пауза + ожидание, пока планировщик не увидит cond == true
        me.cond = null;
        me.needPause = true;          // как point(): перед следующей операцией пауза обязательна
        if (current().logging) {
            log("await done");
        }
    }

    public static ThreadInfo currentThread() {
        if (Thread.currentThread() instanceof ThreadInfo threadInfo) {
            return threadInfo;
        }
        throw new IllegalStateException("Поток не является ThreadInfo");
    }


    /**
     * Отдаёт семафор планировщика, забирает семафор потока
     */
    public static void acquireThread(ThreadInfo info) {
        Scheduler sch = current();
        sch.scheduleSemaphore.release();
        try {
            info.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (sch.aborted) {
            throw new AbortRunException();
        }
        info.needPause = false;
    }

    /**
     * Отдаёт семафор потока, забирает семафор планировщика
     */
    public void releaseThread(ThreadInfo info) throws InterruptedException {
        traceSb.append(info.letter());
        info.release();
        acquire();
    }

    private List<Integer> computeEnabled() {
        return threads
                .stream()
                .filter(ThreadInfo::isEnabled)
                .filter(t -> t.waitingFor == null
                        || t.waitingFor.owner == null
                        || t.waitingFor.owner == t)
                .filter(t -> t.cond == null || t.cond.getAsBoolean())
                .map(t -> t.id)
                .toList();
    }
}
