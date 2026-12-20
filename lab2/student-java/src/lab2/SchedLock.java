package lab2;

/* Этап 2: лок, о котором знает планировщик. Поток, ждущий занятый лок, не попадает в enabled;
 * обычный synchronized / ReentrantLock здесь нельзя — поток уснёт с ходом в руках и всё зависнет.
 * Лог: "lock <имя>", "unlock <имя>". Планировщик должен знать все локи, чтобы печатать held={a:A, b:B}. */
public final class SchedLock {
    final String name;
    ThreadInfo owner = null;

    /** Создаётся в setup() тестовой программы; зарегистрируйте лок в планировщике s. */
    public SchedLock(Scheduler s, String name) {
        this.name = name;
        s.getLocks().add(this);
    }

    /** Пауза; если лок занят, планировщик не пустит поток (см. waitingFor в computeEnabled). */
    public void lock() {
        ThreadInfo me = Scheduler.currentThread();
        me.waitingFor = this;          // «планировщик, я жду этот лок»
        Scheduler.acquireThread(me);   // пауза ПЕРЕД взятием
        owner = me;                     // сюда попадём, только когда лок свободен
        me.waitingFor = null;           // больше не жду
        Scheduler.log("lock %s".formatted(name));
    }

    /** Пауза; освободить лок. Ждущие станут доступны на следующем проходе планировщика. */
    public void unlock() {
        ThreadInfo me = Scheduler.currentThread();
        Scheduler.acquireThread(me);   // пауза перед unlock
        owner = null;
        Scheduler.log("unlock %s".formatted(name));
    }
}
