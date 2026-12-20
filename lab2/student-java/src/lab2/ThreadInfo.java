package lab2;

import java.util.concurrent.Semaphore;
import java.util.function.BooleanSupplier;

public final class ThreadInfo extends Thread {
    public enum State {START, PAUSE, WORK, WAIT_LOCK, WAIT_COND, FINISHED}

    final int id;
    State state;
    Semaphore threadSemaphore;
    boolean needPause = false;
    final Scheduler scheduler;
    BooleanSupplier cond = null;
    SchedLock waitingFor = null;   // какой лок ждёт поток (null — не ждёт)

    public ThreadInfo(int id, Semaphore threadSemaphore, Scheduler scheduler, Runnable task) {
        super(task);
        this.id = id;
        this.state = State.START;
        this.threadSemaphore = threadSemaphore;
        this.scheduler = scheduler;
    }

    public void run() {
        Scheduler.setCurrent(scheduler);
        try {
            super.run();
        } catch (Scheduler.AbortRunException e) {
            // прогон прервали из-за deadlock — тихо выходим
        } finally {
            state = ThreadInfo.State.FINISHED;
            Scheduler.release();
        }
    }

    public char letter() {
        return (char) ('A' + id);
    }

    public void release() {
        threadSemaphore.release();
    }

    public void acquire() throws InterruptedException {
        threadSemaphore.acquire();
    }

    public boolean isEnabled() {
        return state != ThreadInfo.State.FINISHED
                && state != ThreadInfo.State.WAIT_LOCK
                && state != ThreadInfo.State.WAIT_COND;
    }

    public boolean isFinished() {
        return state == State.FINISHED;
    }
}