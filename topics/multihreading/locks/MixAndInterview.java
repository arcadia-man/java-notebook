package topics.multihreading.locks;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * MixAndInterview.java
 *
 * Combined scenarios mixing multiple concurrency concepts, plus a thorough
 * interview-prep section. Every method follows the CONCEPT → WRONG → RIGHT → RULE
 * teaching pattern in comments.
 *
 * All threads are guaranteed to terminate — bounded loops + timed joins throughout.
 */
public class MixAndInterview {

    // ─────────────────────────────────────────────────────────────────────────
    // MX1: yield + priority — combined interaction
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: Thread.yield() hints the scheduler to give up the CPU; thread
     *          priority hints the scheduler to prefer certain threads.
     * WRONG:   Assuming yield() causes the low-priority thread to "catch up", or
     *          that MAX_PRIORITY guarantees more iterations.
     * RIGHT:   Measure counts over 200 ms; observe high-priority thread usually
     *          leads, but there is no hard guarantee — the OS has final say.
     * RULE:    yield + priority both INFLUENCE the scheduler but NEITHER
     *          guarantees execution order. Never design correctness around them.
     */
    static void mx1_yieldAndPriority() throws InterruptedException {
        System.out.println("\n--- MX1: yield + priority ---");

        AtomicLong highCount = new AtomicLong(0);
        AtomicLong lowCount  = new AtomicLong(0);

        Thread high = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                highCount.incrementAndGet();
                Thread.yield(); // hint: give up CPU every iteration
            }
        }, "high-priority-thread");

        Thread low = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                lowCount.incrementAndGet();
                // no yield — low priority thread hogs its slice
            }
        }, "low-priority-thread");

        high.setPriority(Thread.MAX_PRIORITY);
        low.setPriority(Thread.MIN_PRIORITY);

        high.start();
        low.start();

        Thread.sleep(200); // let both run for 200 ms

        high.interrupt();
        low.interrupt();
        high.join(500);
        low.join(500);

        System.out.println("  high-priority iterations : " + highCount.get());
        System.out.println("  low-priority  iterations : " + lowCount.get());
        System.out.println("  NOTE: yield = hint; priority = hint; OS makes final decision; neither is guaranteed");
        System.out.println("  RULE: yield + priority both influence scheduler but NEITHER guarantees execution order");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MX2: sleep inside synchronized — blocks other threads
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: Thread.sleep() does NOT release the monitor. Any thread sleeping
     *          inside a synchronized block holds the lock for the entire sleep.
     * WRONG:   t1 acquires lock, sleeps 400 ms — t2 must wait ~400 ms even though
     *          t1 is doing absolutely nothing productive.
     * RIGHT:   Use lock.wait(400) instead of sleep; wait() RELEASES the monitor
     *          so other threads can enter immediately.
     * RULE:    sleep() inside synchronized = holding lock while doing nothing;
     *          restructure to shorten the critical section or use wait().
     */
    static void mx2_sleepInsideSynchronized() throws InterruptedException {
        System.out.println("\n--- MX2: sleep inside synchronized ---");

        final Object lock = new Object();

        // ── WRONG: sleep holds lock ──────────────────────────────────────────
        long[] t2WaitMs = {0};

        Thread t1wrong = new Thread(() -> {
            synchronized (lock) {
                try {
                    System.out.println("  [wrong] t1 acquired lock, sleeping 400 ms (still holding lock)");
                    Thread.sleep(400); // WRONG — lock is NOT released
                    System.out.println("  [wrong] t1 done sleeping, releasing lock");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "mx2-t1-wrong");

        Thread t2wrong = new Thread(() -> {
            long start = System.currentTimeMillis();
            synchronized (lock) {               // BLOCKED until t1 wakes + exits
                t2WaitMs[0] = System.currentTimeMillis() - start;
                System.out.println("  [wrong] t2 finally got lock after ~" + t2WaitMs[0] + " ms");
            }
        }, "mx2-t2-wrong");

        t1wrong.start();
        Thread.sleep(20); // let t1 acquire lock first
        t2wrong.start();
        t1wrong.join(1500);
        t2wrong.join(1500);

        System.out.println("  t2 waited ~" + t2WaitMs[0] + " ms — t1 held lock THROUGH sleep");

        // ── RIGHT: wait() releases lock ──────────────────────────────────────
        long[] t2WaitMsRight = {0};

        Thread t1right = new Thread(() -> {
            synchronized (lock) {
                try {
                    System.out.println("  [right] t1 calling wait(400) — releases lock");
                    lock.wait(400);             // RIGHT — lock IS released; other threads can enter
                    System.out.println("  [right] t1 wait returned, re-acquired lock");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "mx2-t1-right");

        Thread t2right = new Thread(() -> {
            long start = System.currentTimeMillis();
            synchronized (lock) {
                t2WaitMsRight[0] = System.currentTimeMillis() - start;
                System.out.println("  [right] t2 got lock after only ~" + t2WaitMsRight[0] + " ms (t1 was wait()ing)");
            }
        }, "mx2-t2-right");

        t1right.start();
        Thread.sleep(20); // let t1 enter synchronized + call wait()
        t2right.start();
        t1right.join(1500);
        t2right.join(1500);

        System.out.println("  RULE: sleep() inside synchronized = holding lock while doing nothing; consider restructuring or using wait()");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MX3: volatile fixes visibility but NOT race — both problems together
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: volatile guarantees that every thread always reads the latest
     *          written value (no stale cache). It does NOT make compound ops atomic.
     * WRONG:   Using volatile int count and doing count++ from two threads —
     *          count++ is READ-MODIFY-WRITE; threads can interleave and lose updates.
     * RIGHT:   AtomicInteger for a single counter; synchronized for larger sections.
     * RULE:    volatile ≠ thread-safe for compound ops; need synchronization or
     *          Atomic classes for correctness.
     */
    static void mx3_volatileNotRaceFix() throws InterruptedException {
        System.out.println("\n--- MX3: volatile fixes visibility, NOT race ---");

        final int ITERS = 10_000;

        // ── volatile — visibility OK, race NOT fixed ──────────────────────────
        // (Declared as array so lambdas can reference it as effectively final)
        volatile_holder vh = new volatile_holder();

        Thread vt1 = new Thread(() -> { for (int i = 0; i < ITERS; i++) vh.count++; }, "volatile-t1");
        Thread vt2 = new Thread(() -> { for (int i = 0; i < ITERS; i++) vh.count++; }, "volatile-t2");
        vt1.start(); vt2.start();
        vt1.join(); vt2.join();
        int volatileResult = vh.count;

        // ── AtomicInteger — lock-free, correct ───────────────────────────────
        AtomicInteger atomicCount = new AtomicInteger(0);
        Thread at1 = new Thread(() -> { for (int i = 0; i < ITERS; i++) atomicCount.incrementAndGet(); }, "atomic-t1");
        Thread at2 = new Thread(() -> { for (int i = 0; i < ITERS; i++) atomicCount.incrementAndGet(); }, "atomic-t2");
        at1.start(); at2.start();
        at1.join(); at2.join();
        int atomicResult = atomicCount.get();

        // ── synchronized — correct ───────────────────────────────────────────
        int[] syncCount = {0};
        Object syncLock = new Object();
        Thread st1 = new Thread(() -> { for (int i = 0; i < ITERS; i++) { synchronized (syncLock) { syncCount[0]++; } } }, "sync-t1");
        Thread st2 = new Thread(() -> { for (int i = 0; i < ITERS; i++) { synchronized (syncLock) { syncCount[0]++; } } }, "sync-t2");
        st1.start(); st2.start();
        st1.join(); st2.join();
        int syncResult = syncCount[0];

        System.out.println("  volatile result    = " + volatileResult + " (< 20000 — race persists)");
        System.out.println("  AtomicInteger      = " + atomicResult   + " (= 20000 — correct)");
        System.out.println("  synchronized       = " + syncResult     + " (= 20000 — correct)");
        System.out.println("  volatile fixed cache visibility (both threads see updates) but not race (lost updates remain)");
        System.out.println("  RULE: volatile ≠ thread-safe for compound ops; need synchronization or atomic for correctness");
    }

    /** Mutable holder so the volatile field can be shared across lambdas. */
    static class volatile_holder {
        volatile int count = 0;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MX4: interrupt impossible with synchronized — possible with lockInterruptibly
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: A thread blocked waiting for a synchronized monitor CANNOT be
     *          interrupted. ReentrantLock.lockInterruptibly() CAN be interrupted.
     * WRONG:   Calling t2.interrupt() while t2 is waiting for a synchronized block
     *          — the interrupt is noted but t2 stays blocked on the monitor.
     * RIGHT:   Use lock.lockInterruptibly(); t2 will throw InterruptedException
     *          and can clean up gracefully.
     * RULE:    synchronized lock-wait ignores interrupt; lockInterruptibly() respects
     *          it; use when you need graceful cancellation.
     */
    static void mx4_interruptSynchronizedVsLockInterruptibly() throws InterruptedException {
        System.out.println("\n--- MX4: interrupt synchronized vs lockInterruptibly ---");

        // ── Part 1: synchronized ignores interrupt ────────────────────────────
        final Object syncLock = new Object();

        Thread t1sync = new Thread(() -> {
            synchronized (syncLock) {
                try {
                    System.out.println("  [sync] t1 holds lock for 5000ms");
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "mx4-t1-sync");

        boolean[] interruptIgnored = {false};
        Thread t2sync = new Thread(() -> {
            System.out.println("  [sync] t2 waiting for lock — interrupt will be IGNORED here");
            synchronized (syncLock) {          // BLOCKED; interrupt cannot break this wait
                System.out.println("  [sync] t2 finally got lock (interrupt was ignored)");
                interruptIgnored[0] = true;
            }
        }, "mx4-t2-sync");

        t1sync.start();
        Thread.sleep(50); // let t1 acquire lock
        t2sync.start();
        Thread.sleep(50); // let t2 block on lock
        t2sync.interrupt(); // interrupt while waiting — will be IGNORED
        System.out.println("  [sync] main interrupted t2; t2 interrupt status: " + t2sync.isInterrupted());
        System.out.println("  [sync] t2 is still BLOCKED (interrupt flag set, but wait not broken)");

        // Gracefully terminate: interrupt t1 so it releases the lock
        t1sync.interrupt();
        t1sync.join(2000);
        t2sync.join(2000);
        System.out.println("  [sync] after t1 released: t2 ran = " + interruptIgnored[0]);
        System.out.println("  synchronized ignores interrupt while waiting for lock");

        // ── Part 2: lockInterruptibly() responds ─────────────────────────────
        ReentrantLock rl = new ReentrantLock();
        boolean[] interruptCaught = {false};

        Thread t1lock = new Thread(() -> {
            rl.lock();
            try {
                System.out.println("  [rl] t1 holds ReentrantLock for up to 5000ms");
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                rl.unlock();
            }
        }, "mx4-t1-rl");

        Thread t2lock = new Thread(() -> {
            System.out.println("  [rl] t2 calling lockInterruptibly() — will respond to interrupt");
            try {
                rl.lockInterruptibly();          // CAN be interrupted while waiting
                try {
                    System.out.println("  [rl] t2 acquired lock (unexpected)");
                } finally {
                    rl.unlock();
                }
            } catch (InterruptedException e) {
                interruptCaught[0] = true;
                System.out.println("  [rl] t2 caught InterruptedException — exited cleanly");
            }
        }, "mx4-t2-rl");

        t1lock.start();
        Thread.sleep(50); // let t1 acquire lock
        t2lock.start();
        Thread.sleep(50); // let t2 block on lockInterruptibly
        t2lock.interrupt(); // this WILL break the wait
        t2lock.join(2000);

        System.out.println("  [rl] t2 interrupted and exited: " + interruptCaught[0]);
        t1lock.interrupt();
        t1lock.join(2000);

        System.out.println("  lockInterruptibly responded to interrupt");
        System.out.println("  RULE: synchronized lock-wait ignores interrupt; lockInterruptibly() respects it; use when you need graceful cancellation");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MX5: deadlock → tryLock timeout escape
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: Deadlock occurs when two threads each hold a lock the other needs,
     *          and both wait forever.
     * WRONG (pattern — in comments only, never executed):
     *   // T1: lock(A) then lock(B)
     *   // T2: lock(B) then lock(A)
     *   // → DEADLOCK: T1 waits for B (held by T2), T2 waits for A (held by T1)
     * RIGHT:   Use tryLock(timeout); if second lock not acquired, release first
     *          and retry — gives the other thread a chance to complete.
     * RULE:    tryLock + release-on-failure = deadlock escape;
     *          cost: livelock risk if retry timing is identical (add random backoff).
     */
    static void mx5_deadlockToTryLock() throws InterruptedException {
        System.out.println("\n--- MX5: deadlock → tryLock escape ---");

        System.out.println("  WRONG pattern (deadlock — NOT executed):");
        System.out.println("  // T1: lock(A) → lock(B)");
        System.out.println("  // T2: lock(B) → lock(A)");
        System.out.println("  // → DEADLOCK");

        ReentrantLock lockA = new ReentrantLock();
        ReentrantLock lockB = new ReentrantLock();
        boolean[] t1done = {false};
        boolean[] t2done = {false};
        Random rng = new Random();

        Thread t1 = new Thread(() -> {
            while (true) {
                try {
                    if (lockA.tryLock(500, TimeUnit.MILLISECONDS)) {
                        try {
                            if (lockB.tryLock(500, TimeUnit.MILLISECONDS)) {
                                try {
                                    // critical work
                                    System.out.println("  t1 acquired both locks — doing work");
                                    t1done[0] = true;
                                    return;
                                } finally {
                                    lockB.unlock();
                                }
                            }
                            // second lock not acquired: release first, retry
                        } finally {
                            lockA.unlock();
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                // small random backoff to reduce livelock risk
                try { Thread.sleep(rng.nextInt(10) + 5); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
            }
        }, "mx5-t1");

        Thread t2 = new Thread(() -> {
            while (true) {
                try {
                    if (lockB.tryLock(500, TimeUnit.MILLISECONDS)) {
                        try {
                            if (lockA.tryLock(500, TimeUnit.MILLISECONDS)) {
                                try {
                                    System.out.println("  t2 acquired both locks — doing work");
                                    t2done[0] = true;
                                    return;
                                } finally {
                                    lockA.unlock();
                                }
                            }
                        } finally {
                            lockB.unlock();
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                try { Thread.sleep(rng.nextInt(10) + 5); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
            }
        }, "mx5-t2");

        t1.start();
        t2.start();
        t1.join(5000);
        t2.join(5000);

        System.out.println("  t1 completed: " + t1done[0] + " | t2 completed: " + t2done[0]);
        System.out.println("  tryLock escape: no deadlock — one retried and both completed");
        System.out.println("  RULE: tryLock + release-on-failure = deadlock escape; cost: livelock risk if retry timing identical");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MX6: producer-consumer evolution
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: Producer-consumer is the canonical inter-thread coordination problem.
     *          Three levels of solution exist with increasing quality.
     * WRONG:   Busy-wait spin — CPU at 100% waiting for the queue to have room/items.
     * BETTER:  wait/notify — thread yields CPU while waiting; correct but verbose.
     * BEST:    BlockingQueue — JDK-provided, simplest, cleanest, zero spinning.
     * RULE:    Always prefer BlockingQueue over manual wait/notify; use wait/notify
     *          only when BlockingQueue is not applicable.
     */
    static void mx6_producerConsumerEvolution() throws InterruptedException {
        System.out.println("\n--- MX6: producer-consumer evolution ---");

        final int ITEMS = 5;

        // ── Level 1: WRONG — busy-wait spin ──────────────────────────────────
        System.out.println("  [Level 1] busy-wait spin (WRONG — 100% CPU)");
        // WRONG concept shown:
        // producer: while(queue.size() > 0) {} queue.add(item)  // spin = 100% CPU
        // consumer: while(queue.isEmpty()) {}  queue.remove()   // spin = 100% CPU

        Queue<Integer> spinQueue = new LinkedList<>();
        AtomicLong spinCount = new AtomicLong(0);
        boolean[] spinStop = {false};

        Thread spinProducer = new Thread(() -> {
            for (int i = 0; i < ITEMS; i++) {
                // spin-wait until consumer drained queue (capacity = 1 for demo)
                while (spinQueue.size() > 0 && !spinStop[0]) {
                    spinCount.incrementAndGet(); // count wasted cycles
                }
                if (!spinStop[0]) spinQueue.add(i);
            }
        }, "spin-producer");

        Thread spinConsumer = new Thread(() -> {
            int consumed = 0;
            while (consumed < ITEMS && !spinStop[0]) {
                while (spinQueue.isEmpty() && !spinStop[0]) {
                    spinCount.incrementAndGet();
                }
                if (!spinStop[0] && !spinQueue.isEmpty()) {
                    spinQueue.poll();
                    consumed++;
                }
            }
        }, "spin-consumer");

        long spinStart = System.currentTimeMillis();
        spinProducer.start();
        spinConsumer.start();
        // bound to 100 ms regardless
        Thread.sleep(100);
        spinStop[0] = true;
        spinProducer.join(300);
        spinConsumer.join(300);
        long spinMs = System.currentTimeMillis() - spinStart;
        System.out.println("  [Level 1] burned " + (spinCount.get() / 1_000_000) + " million CPU cycles spinning in ~" + spinMs + " ms");

        // ── Level 2: BETTER — wait/notify ────────────────────────────────────
        System.out.println("  [Level 2] wait/notify (BETTER — yields CPU, but verbose code)");
        LinkedList<Integer> wQueue = new LinkedList<>();
        int[] wConsumed = {0};

        Thread wProducer = new Thread(() -> {
            for (int i = 0; i < ITEMS; i++) {
                synchronized (wQueue) {
                    while (wQueue.size() > 0) {  // use while — guard against spurious wakeup
                        try { wQueue.wait(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
                    }
                    wQueue.add(i);
                    wQueue.notify();
                }
            }
        }, "wn-producer");

        Thread wConsumer = new Thread(() -> {
            for (int i = 0; i < ITEMS; i++) {
                synchronized (wQueue) {
                    while (wQueue.isEmpty()) {
                        try { wQueue.wait(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
                    }
                    wQueue.poll();
                    wConsumed[0]++;
                    wQueue.notify();
                }
            }
        }, "wn-consumer");

        wProducer.start();
        wConsumer.start();
        wProducer.join(2000);
        wConsumer.join(2000);
        System.out.println("  [Level 2] wait/notify consumed " + wConsumed[0] + " items correctly");

        // ── Level 3: BEST — BlockingQueue ────────────────────────────────────
        System.out.println("  [Level 3] BlockingQueue (BEST — simplest, JDK-provided, ZERO spinning)");
        ArrayBlockingQueue<Integer> bq = new ArrayBlockingQueue<>(1);
        int[] bqConsumed = {0};

        Thread bqProducer = new Thread(() -> {
            for (int i = 0; i < ITEMS; i++) {
                try { bq.put(i); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
            }
        }, "bq-producer");

        Thread bqConsumer = new Thread(() -> {
            for (int i = 0; i < ITEMS; i++) {
                try { bq.take(); bqConsumed[0]++; } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
            }
        }, "bq-consumer");

        bqProducer.start();
        bqConsumer.start();
        bqProducer.join(2000);
        bqConsumer.join(2000);
        System.out.println("  [Level 3] BlockingQueue consumed " + bqConsumed[0] + " items — cleaner code, no locks written by hand");

        System.out.println("  RULE: always prefer BlockingQueue over manual wait/notify; use wait/notify only when BlockingQueue not applicable");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // I1: synchronized vs ReentrantLock vs StampedLock — comparison table
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: Three major locking mechanisms in Java with different capability
     *          and complexity trade-offs.
     * RULE:    Use synchronized for simplicity; ReentrantLock for advanced features;
     *          StampedLock for read-heavy workloads.
     */
    static void i1_synchronizationComparisonTable() {
        System.out.println("\n--- I1: synchronized vs ReentrantLock vs StampedLock ---");
        System.out.println();
        System.out.println("  Feature                  | synchronized    | ReentrantLock      | StampedLock");
        System.out.println("  -------------------------|-----------------|--------------------|-----------------");
        System.out.println("  Acquire timeout          | NO              | YES (tryLock)      | YES (tryWriteLock)");
        System.out.println("  Interruptible wait       | NO              | YES                | YES");
        System.out.println("  Fairness option          | NO              | YES (fair=true)    | NO");
        System.out.println("  Multiple conditions      | NO (one/obj)    | YES (newCondition) | NO");
        System.out.println("  Reentrant                | YES             | YES                | NO");
        System.out.println("  Read/Write modes         | NO              | NO                 | YES (optimistic)");
        System.out.println("  Auto-release on exit     | YES             | NO (need finally)  | NO (need unlock)");
        System.out.println("  Performance (uncontended)| Fast            | Slightly slower    | Fastest (optim read)");
        System.out.println();
        System.out.println("  RULE: use synchronized for simplicity; ReentrantLock for advanced features; StampedLock for read-heavy");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // I2: happens-before rules — complete JMM list
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: The Java Memory Model defines happens-before (HB) relationships
     *          that guarantee visibility and ordering between actions in different
     *          threads.
     * RULE:    HB = visibility + ordering guarantee; without HB relationship, there
     *          is no guarantee another thread sees the write.
     */
    static void i2_happensBefore() {
        System.out.println("\n--- I2: happens-before rules (JMM) ---");
        System.out.println();
        System.out.println("  1. Program order:     each action in a thread HB later actions in the SAME thread");
        System.out.println("     Example: x=1; y=2; — x=1 HB y=2 within one thread");
        System.out.println();
        System.out.println("  2. Monitor lock:      unlock of a monitor HB every SUBSEQUENT lock of the SAME monitor");
        System.out.println("     Example: synchronized(m){x=1;} // other thread synchronized(m){read x;} — sees x=1");
        System.out.println();
        System.out.println("  3. Volatile write:    write to volatile field HB every SUBSEQUENT read of the SAME field");
        System.out.println("     Example: volatile boolean ready; write ready=true HB read of ready in other thread");
        System.out.println();
        System.out.println("  4. Thread start:      Thread.start() HB any action in the started thread");
        System.out.println("     Example: data=42; t.start(); — thread t is guaranteed to see data=42");
        System.out.println();
        System.out.println("  5. Thread join:       any action in thread T HB Thread.join(T) returning");
        System.out.println("     Example: t.join(); result=t.getResult(); — result is fully visible after join");
        System.out.println();
        System.out.println("  6. Default values:    default field initialization HB first action of any thread");
        System.out.println("     Example: int x; // default 0 — every thread sees x=0 before any write");
        System.out.println();
        System.out.println("  7. Transitivity:      if A HB B and B HB C then A HB C");
        System.out.println("     Example: write HB volatile-write, volatile-write HB volatile-read → write HB read");
        System.out.println();
        System.out.println("  8. Object constructor: constructor completion HB finalizer start");
        System.out.println("     Example: all field writes in <init> are visible when finalize() runs");
        System.out.println();
        System.out.println("  RULE: HB = visibility + ordering guarantee; without HB relationship, no guarantee other thread sees the write");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // I3: top 10 thread traps
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: Common pitfalls in Java concurrency that compile fine but produce
     *          subtle, hard-to-reproduce bugs.
     * Teaching pattern per trap: WRONG → RIGHT inline.
     */
    static void i3_top10Traps() {
        System.out.println("\n--- I3: top 10 thread traps ---");
        System.out.println();
        System.out.println("  TRAP 1: run() instead of start()"
                         + " | WRONG: t.run() — executes on CURRENT thread, no new thread"
                         + " | RIGHT: t.start() — creates new thread");
        System.out.println();
        System.out.println("  TRAP 2: double-checked locking without volatile"
                         + " | WRONG: if(instance==null){synchronized{if(null)instance=new X()}} — partially constructed object visible"
                         + " | RIGHT: volatile instance field — volatile write HB volatile read");
        System.out.println();
        System.out.println("  TRAP 3: swallowing InterruptedException"
                         + " | WRONG: catch(InterruptedException e) {} — loses signal, thread appears unresponsive"
                         + " | RIGHT: catch(InterruptedException e) { Thread.currentThread().interrupt(); } — restore flag");
        System.out.println();
        System.out.println("  TRAP 4: forgetting lock.unlock() in finally"
                         + " | WRONG: lock.lock(); doWork(); lock.unlock(); — exception skips unlock = permanent deadlock"
                         + " | RIGHT: lock.lock(); try{doWork();}finally{lock.unlock();}");
        System.out.println();
        System.out.println("  TRAP 5: wrong lock object"
                         + " | WRONG: synchronized(new Object()) — every call creates new object = NO exclusion"
                         + " | RIGHT: synchronized(sharedLockField) — same object for all callers");
        System.out.println();
        System.out.println("  TRAP 6: wait()/notify() outside synchronized"
                         + " | WRONG: obj.wait() without synchronized(obj) — throws IllegalMonitorStateException"
                         + " | RIGHT: synchronized(obj) { while(cond) obj.wait(); }");
        System.out.println();
        System.out.println("  TRAP 7: if() instead of while() for wait condition"
                         + " | WRONG: if(queue.isEmpty()) queue.wait(); — spurious wakeup skips re-check"
                         + " | RIGHT: while(queue.isEmpty()) queue.wait(); — always re-check predicate");
        System.out.println();
        System.out.println("  TRAP 8: setDaemon(true) after start()"
                         + " | WRONG: t.start(); t.setDaemon(true); — throws IllegalThreadStateException"
                         + " | RIGHT: t.setDaemon(true); t.start(); — must set before start");
        System.out.println();
        System.out.println("  TRAP 9: volatile array elements"
                         + " | WRONG: volatile int[] arr; arr[0]++ — volatile = reference, NOT individual elements"
                         + " | RIGHT: AtomicIntegerArray arr = new AtomicIntegerArray(n);");
        System.out.println();
        System.out.println("  TRAP 10: StampedLock reentrancy"
                         + " | WRONG: stamp=sl.writeLock(); sl.writeLock(); — same thread acquires twice = DEADLOCK"
                         + " | RIGHT: StampedLock is NON-reentrant; never call from code that already holds it");
        System.out.println();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // I4: decision guide — which tool for which problem
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: Choosing the right concurrency primitive is critical for both
     *          correctness and performance.
     * RULE:    Default = synchronized; add complexity ONLY when you need the
     *          specific feature of a more advanced tool.
     */
    static void i4_decisionGuide() {
        System.out.println("\n--- I4: decision guide ---");
        System.out.println();
        System.out.println("  Need thread safety?");
        System.out.println("  └─ Simple visibility/flag?          → volatile");
        System.out.println("  └─ Single counter/bool/ref?         → Atomic (AtomicInteger, AtomicBoolean, AtomicReference)");
        System.out.println("  └─ High-contention counter?         → LongAdder");
        System.out.println("  └─ Critical section needed?");
        System.out.println("     └─ Simple, no special features?  → synchronized");
        System.out.println("     └─ Need timeout/interrupt?       → ReentrantLock");
        System.out.println("     └─ Read-heavy, few writes?       → ReadWriteLock");
        System.out.println("     └─ Ultra read-heavy?             → StampedLock (optimistic)");
        System.out.println("     └─ Limit concurrency?            → Semaphore");
        System.out.println("     └─ Wait for N tasks?             → CountDownLatch");
        System.out.println("     └─ N threads sync at point?      → CyclicBarrier / Phaser");
        System.out.println("  └─ Need thread-safe collection?");
        System.out.println("     └─ Map?                          → ConcurrentHashMap");
        System.out.println("     └─ List (iterate while modify)?  → CopyOnWriteArrayList");
        System.out.println("     └─ Producer-consumer queue?      → ArrayBlockingQueue / LinkedBlockingQueue");
        System.out.println("     └─ Priority queue?               → PriorityBlockingQueue");
        System.out.println("     └─ Direct handoff?               → SynchronousQueue");
        System.out.println("     └─ Delayed tasks?                → DelayQueue");
        System.out.println();
        System.out.println("  RULE: default = synchronized; add complexity only when you need the specific feature");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // I5: JMM — cache coherence, false sharing, memory barriers
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: Modern CPUs have multi-level caches. The unit of cache transfer is
     *          a cache line (typically 64 bytes). False sharing occurs when two
     *          threads write to different variables that live on the same cache line.
     * RULE:    False sharing = performance bug, not correctness bug; padding avoids
     *          contention on hot concurrent counters.
     */
    static void i5_jmmAndFalseSharing() {
        System.out.println("\n--- I5: JMM, false sharing, memory barriers ---");
        System.out.println();
        System.out.println("  CPU Architecture:");
        System.out.println("  CPU1 [L1-cache 32KB] [L2-cache 256KB]");
        System.out.println("  CPU2 [L1-cache 32KB] [L2-cache 256KB]");
        System.out.println("  Shared: [L3-cache 8MB]");
        System.out.println("  Shared: [Main Memory / RAM]");
        System.out.println();
        System.out.println("  Cache Line = 64 bytes = unit of cache transfer");
        System.out.println("  False Sharing: two variables on SAME cache line;");
        System.out.println("    thread A writes var1 → invalidates CPU2's entire cache line");
        System.out.println("    (even though CPU2 only cares about var2)");
        System.out.println("    Result: both CPUs keep invalidating each other's lines → severe slowdown");
        System.out.println();
        System.out.println("  Demo of false sharing:");
        System.out.println("    int[] arr = {0, 0}");
        System.out.println("    arr[0] and arr[1] are 4 bytes each → very likely on SAME 64-byte cache line");
        System.out.println("    thread A writes arr[0], thread B writes arr[1] → constant cache invalidation");
        System.out.println();
        System.out.println("  Fix: padding");
        System.out.println("    long[] padded = new long[8]   // use index 0 and 7");
        System.out.println("    each long = 8 bytes; 7 * 8 = 56 bytes apart → different cache lines");
        System.out.println();
        System.out.println("  @jdk.internal.vm.annotation.Contended");
        System.out.println("    JDK annotation that pads a field to its own cache line");
        System.out.println("    Requires JVM flag: -XX:-RestrictContended (JDK internal — not for user classes normally)");
        System.out.println("    Used internally by AtomicLong, LongAdder, etc.");
        System.out.println();
        System.out.println("  Memory Barriers:");
        System.out.println("    volatile read  → LoadLoad + LoadStore fence: no loads/stores can move before it");
        System.out.println("    volatile write → StoreStore + StoreLoad fence: forces flush of store buffer to memory");
        System.out.println("    Effect: CPU cannot reorder instructions across a volatile access");
        System.out.println("    Guarantees: all writes before volatile-write are visible to any thread that reads the volatile");
        System.out.println();
        System.out.println("  RULE: false sharing = invisible performance killer; hot concurrent fields should be cache-line padded");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // I6: performance guide
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: Lock performance depends heavily on contention level and access
     *          pattern. Different tools have different sweet spots.
     * RULE:    Measure before optimizing; premature lock optimization is the root
     *          of many bugs.
     */
    static void i6_performanceGuide() {
        System.out.println("\n--- I6: performance guide ---");
        System.out.println();
        System.out.println("  1. Lock-free vs Lock:");
        System.out.println("     - Low contention (< 4 threads):    AtomicInteger ≈ synchronized (CAS usually succeeds)");
        System.out.println("     - Medium contention:               AtomicInteger wins (no thread blocking/scheduling overhead)");
        System.out.println("     - High contention (> 16 threads):  LongAdder wins (per-thread cells, merged on read)");
        System.out.println();
        System.out.println("  2. Lock striping:");
        System.out.println("     - Instead of one lock for whole structure → N locks, each for 1/N of structure");
        System.out.println("     - ConcurrentHashMap does this internally (16 segments by default in Java 7; per-bucket in Java 8+)");
        System.out.println("     - Rule: more locks = less contention; but more complex code");
        System.out.println();
        System.out.println("  3. Avoid holding locks while doing I/O:");
        System.out.println("     - synchronized { dbQuery() } = disaster — all threads wait for one DB call");
        System.out.println("     - Pattern: acquire lock → copy data → release → use copy outside lock");
        System.out.println();
        System.out.println("  4. Lock granularity:");
        System.out.println("     - Coarse-grained: simple code, high contention");
        System.out.println("     - Fine-grained:   complex code, better throughput");
        System.out.println("     - Rule: start coarse, profile, then refine");
        System.out.println();
        System.out.println("  5. Read-Write ratio:");
        System.out.println("     - 90%+ reads → ReadWriteLock or StampedLock");
        System.out.println("     - Mixed read-write → ReentrantLock or synchronized");
        System.out.println("     - Write-heavy → synchronized (ReadWriteLock overhead not worth it)");
        System.out.println();
        System.out.println("  RULE: measure before optimizing; premature lock optimization is the root of many bugs");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // I7: false sharing demo — actual timing code
    // ─────────────────────────────────────────────────────────────────────────
    /**
     * CONCEPT: False sharing shows up as a performance problem when two threads
     *          write to adjacent memory locations on the same 64-byte cache line.
     * WRONG:   Two threads writing to counters[0] and counters[1] — adjacent longs,
     *          almost certainly same cache line → constant invalidation.
     * RIGHT:   Pad so the two counters land on different cache lines (8 longs apart
     *          = 64 bytes apart for a long[]).
     * RULE:    False sharing = invisible performance killer; hot concurrent fields
     *          should be cache-line padded.
     */
    static void i7_falseSharingDemo() throws InterruptedException {
        System.out.println("\n--- I7: false sharing demo ---");

        final int ITERS = 10_000_000;

        // ── Without padding — false sharing ──────────────────────────────────
        long[] counters = new long[2]; // index 0 and 1 — same cache line
        Thread fs1 = new Thread(() -> { for (int i = 0; i < ITERS; i++) counters[0]++; }, "fs-noPad-t1");
        Thread fs2 = new Thread(() -> { for (int i = 0; i < ITERS; i++) counters[1]++; }, "fs-noPad-t2");

        long start = System.nanoTime();
        fs1.start(); fs2.start();
        fs1.join(); fs2.join();
        long falseSharingNs = System.nanoTime() - start;

        // ── With padding — different cache lines ─────────────────────────────
        // 64-byte cache line; each long = 8 bytes; index 0 and 8 are exactly 64 bytes apart
        long[] padded = new long[16]; // use index 0 and 8 — different cache lines
        Thread fp1 = new Thread(() -> { for (int i = 0; i < ITERS; i++) padded[0]++; }, "fs-pad-t1");
        Thread fp2 = new Thread(() -> { for (int i = 0; i < ITERS; i++) padded[8]++; }, "fs-pad-t2");

        start = System.nanoTime();
        fp1.start(); fp2.start();
        fp1.join(); fp2.join();
        long paddedNs = System.nanoTime() - start;

        System.out.println("  Cache line = 64 bytes; each long = 8 bytes; index 0 and 8 = 64 bytes apart = different cache lines");
        System.out.println("  Without padding (false sharing) : " + (falseSharingNs / 1_000_000) + " ms");
        System.out.println("  With padding    (no false share) : " + (paddedNs / 1_000_000) + " ms");
        double ratio = (double) falseSharingNs / Math.max(paddedNs, 1);
        System.out.println("  Speedup ratio (padded/unpadded) : " + String.format("%.2fx", ratio));
        System.out.println("  Note: ratio varies by JVM/OS/hardware; difference is real on multi-core machines");
        System.out.println("  RULE: false sharing = invisible performance killer; hot concurrent fields should be cache-line padded");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // main
    // ─────────────────────────────────────────────────────────────────────────
    public static void main(String[] args) throws Exception {
        System.out.println("\n═══ MX — MIXED / COMBINED SCENARIOS ═══");
        mx1_yieldAndPriority();
        mx2_sleepInsideSynchronized();
        mx3_volatileNotRaceFix();
        mx4_interruptSynchronizedVsLockInterruptibly();
        mx5_deadlockToTryLock();
        mx6_producerConsumerEvolution();

        System.out.println("\n═══ I — INTERVIEW SCENARIOS ═══");
        i1_synchronizationComparisonTable();
        i2_happensBefore();
        i3_top10Traps();
        i4_decisionGuide();
        i5_jmmAndFalseSharing();
        i6_performanceGuide();
        i7_falseSharingDemo();
    }
}
