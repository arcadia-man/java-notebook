package topics.multihreading.locks;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * IntrinsicLocks.java
 * Complete walkthrough of Java's built-in (intrinsic) monitor locks.
 * Each scenario is self-contained and designed to compile and run cleanly.
 */
public class IntrinsicLocks {

    public static void main(String[] args) throws Exception {
        System.out.println("\n═══ S — SYNCHRONIZED / INTRINSIC LOCKS ═══");
        s1_synchronizedInstanceMethod();
        s2_synchronizedBlock();
        s3_staticSynchronized();
        s4_customLockObject();
        s5_waitNotifyProducerConsumer();
        s6_notifyAllVsNotify();
        s7_lockingOnDifferentObjects();
        s8_deadlockAndFix();
        s9_livelock();
        s10_starvation();
        s11_reentrancy();
        s12_synchronizedNull();
        s13_guardedSuspension();
        s14_monitorPattern();
        s15_waitWithoutSynchronized();
        s16_lostNotification();
        s17_stringLiteralLockTrap();
        s18_waitTimeout();
        s19_twoInstances();
        s20_instancePlusStaticLocks();
        s21_syncPlusNonSync();
        s22_twoSyncMethodsSameInstance();
        s23_subclassOverrideSync();
        s24_syncBlockVsMethod();
        s25_separateLockObjects();
    }

    // ─────────────────────────────────────────────────────────────
    // S1: synchronized instance method — lock on `this`
    // ─────────────────────────────────────────────────────────────
    static void s1_synchronizedInstanceMethod() throws Exception {
        System.out.println("\n── S1: synchronized instance method (lock on this) ──");
        // CONCEPT: `synchronized` on an instance method acquires the intrinsic
        //          lock of `this` before entering, releases on exit.

        class Counter {
            int count = 0;
            // RIGHT: synchronized method; only one thread at a time per instance
            synchronized void increment() {
                count++;
            }
        }

        Counter c = new Counter();
        Runnable task = () -> {
            for (int i = 0; i < 10_000; i++) c.increment();
        };
        Thread t1 = new Thread(task);
        Thread t2 = new Thread(task);
        t1.start(); t2.start();
        t1.join();  t2.join();

        System.out.println("S1 final count = " + c.count + "  (expected 20000)");
        // RULE: synchronized instance method = intrinsic lock on `this`;
        //       one thread at a time PER INSTANCE
    }

    // ─────────────────────────────────────────────────────────────
    // S2: synchronized block vs whole method
    // ─────────────────────────────────────────────────────────────
    static void s2_synchronizedBlock() throws Exception {
        System.out.println("\n── S2: synchronized block vs whole-method ──");
        // CONCEPT: Lock only the critical section, not the entire method body.

        class Counter {
            int count = 0;
            // RIGHT: only count++ is inside the block; the rest is unlocked work
            void increment() {
                // non-critical: could do setup work here (runs concurrently)
                synchronized (this) {
                    count++;   // critical section — guarded
                }
                // non-critical: could print, clean up, etc. (runs concurrently)
            }
        }

        Counter c = new Counter();
        Runnable task = () -> {
            for (int i = 0; i < 10_000; i++) c.increment();
        };
        Thread t1 = new Thread(task);
        Thread t2 = new Thread(task);
        t1.start(); t2.start();
        t1.join();  t2.join();

        System.out.println("S2 count with synchronized block = " + c.count + "  (expected 20000)");
        System.out.println("S2 non-critical code OUTSIDE block ran concurrently — throughput higher");
        // RULE: synchronized block = finer granularity; only lock critical section;
        //       unlock sooner = better throughput
    }

    // ─────────────────────────────────────────────────────────────
    // S3: static synchronized — lock on Class object
    // ─────────────────────────────────────────────────────────────
    static void s3_staticSynchronized() throws Exception {
        System.out.println("\n── S3: static synchronized (lock on Class object) ──");
        // CONCEPT: static synchronized acquires the lock on ClassName.class,
        //          which is shared across ALL instances.

        class StaticCounter {
            static int count = 0;
            // RIGHT: static synchronized → lock on StaticCounter.class
            static synchronized void increment() {
                count++;
            }
        }

        StaticCounter.count = 0; // reset for test
        // Two DIFFERENT instances, but they share the class-level lock
        Runnable task = () -> {
            for (int i = 0; i < 5_000; i++) StaticCounter.increment();
        };
        Thread t1 = new Thread(task, "T1-instance1");
        Thread t2 = new Thread(task, "T2-instance2");
        t1.start(); t2.start();
        t1.join();  t2.join();

        System.out.println("S3 static count = " + StaticCounter.count + "  (expected 10000)");
        // RULE: static synchronized = lock on `ClassName.class`;
        //       all instances share ONE lock
    }

    // ─────────────────────────────────────────────────────────────
    // S4: custom lock object — two independent counters
    // ─────────────────────────────────────────────────────────────
    static void s4_customLockObject() throws Exception {
        System.out.println("\n── S4: custom lock objects — independent critical sections ──");
        // CONCEPT: Different lock objects protect different state independently.
        //          Threads touching only counterA never contend with threads
        //          touching only counterB.

        class TwoCounters {
            int counterA = 0;
            int counterB = 0;
            final Object lockA = new Object();
            final Object lockB = new Object();

            void incrementA() {
                synchronized (lockA) { counterA++; }
            }
            void incrementB() {
                synchronized (lockB) { counterB++; }
            }
        }

        TwoCounters tc = new TwoCounters();

        Thread tA1 = new Thread(() -> { for (int i=0;i<5_000;i++) tc.incrementA(); }, "A1");
        Thread tA2 = new Thread(() -> { for (int i=0;i<5_000;i++) tc.incrementA(); }, "A2");
        Thread tB1 = new Thread(() -> { for (int i=0;i<5_000;i++) tc.incrementB(); }, "B1");
        Thread tB2 = new Thread(() -> { for (int i=0;i<5_000;i++) tc.incrementB(); }, "B2");

        tA1.start(); tA2.start(); tB1.start(); tB2.start();
        tA1.join();  tA2.join();  tB1.join();  tB2.join();

        System.out.println("S4 counterA = " + tc.counterA + "  (expected 10000)");
        System.out.println("S4 counterB = " + tc.counterB + "  (expected 10000)");
        System.out.println("S4 A threads and B threads ran concurrently — different locks, no contention");
        // RULE: separate lock objects → independent critical sections → no false contention
    }

    // ─────────────────────────────────────────────────────────────
    // S5: wait / notify — producer-consumer
    // ─────────────────────────────────────────────────────────────
    static void s5_waitNotifyProducerConsumer() throws Exception {
        System.out.println("\n── S5: wait/notify producer-consumer ──");
        // CONCEPT: wait() atomically releases the lock and suspends the thread.
        //          notify() wakes one waiting thread (which must re-acquire lock).

        final Queue<Integer> queue = new LinkedList<>();
        final int CAPACITY = 1;
        final int ITEMS = 5;

        Thread producer = new Thread(() -> {
            for (int i = 1; i <= ITEMS; i++) {
                synchronized (queue) {
                    try {
                        // while(condition) — guards against spurious wakeups
                        while (queue.size() == CAPACITY) queue.wait();
                        queue.add(i);
                        System.out.println("  S5 produced: " + i);
                        queue.notify();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        }, "Producer");

        Thread consumer = new Thread(() -> {
            for (int i = 0; i < ITEMS; i++) {
                synchronized (queue) {
                    try {
                        while (queue.isEmpty()) queue.wait();
                        int item = queue.poll();
                        System.out.println("  S5 consumed: " + item);
                        queue.notify();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        }, "Consumer");

        producer.start();
        consumer.start();
        producer.join();
        consumer.join();
        // RULE: wait() releases lock + suspends; notify() wakes one waiter;
        //       ALWAYS use while not if (spurious wakeups)
    }

    // ─────────────────────────────────────────────────────────────
    // S6: notifyAll vs notify — starvation risk
    // ─────────────────────────────────────────────────────────────
    static void s6_notifyAllVsNotify() throws Exception {
        System.out.println("\n── S6: notifyAll vs notify — starvation risk ──");
        // CONCEPT: notify() wakes exactly ONE (arbitrary) waiting thread.
        //          notifyAll() wakes ALL — each re-checks its condition.

        final Object lock = new Object();
        final boolean[] itemReady = {false};
        final AtomicInteger consumed = new AtomicInteger(0);

        // WRONG pattern illustration: notify() with 3 consumers competing
        System.out.println("  S6 WRONG: producer calls notify() — only one consumer wakes");
        System.out.println("         other consumers may starve if they were all waiting");

        // RIGHT: notifyAll() — all consumers wake, each re-checks condition
        Runnable consumer = () -> {
            String name = Thread.currentThread().getName();
            synchronized (lock) {
                try {
                    while (!itemReady[0]) lock.wait();
                    // only one will actually "get" the item, others loop back
                    if (itemReady[0]) {
                        consumed.incrementAndGet();
                        itemReady[0] = false;
                        System.out.println("  S6 " + name + " got notified and consumed item");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        };

        Thread c1 = new Thread(consumer, "Consumer-1");
        Thread c2 = new Thread(consumer, "Consumer-2");
        Thread c3 = new Thread(consumer, "Consumer-3");
        c1.start(); c2.start(); c3.start();

        Thread.sleep(50); // let all consumers reach wait()

        Thread producer = new Thread(() -> {
            synchronized (lock) {
                itemReady[0] = true;
                System.out.println("  S6 Producer calling notifyAll() — all 3 consumers wake and re-check");
                lock.notifyAll(); // RIGHT: all consumers wake up
            }
        }, "Producer");
        producer.start();
        producer.join();
        c1.join(500); c2.join(500); c3.join(500);

        System.out.println("  S6 consumed count = " + consumed.get() + "  (1 item produced)");
        // RULE: notify() wakes one random thread; notifyAll() wakes all;
        //       prefer notifyAll() unless ALL waiters are equivalent
    }

    // ─────────────────────────────────────────────────────────────
    // S7: locking on different objects — broken sync
    // ─────────────────────────────────────────────────────────────
    static void s7_lockingOnDifferentObjects() throws Exception {
        System.out.println("\n── S7: locking on different objects — broken sync ──");
        // CONCEPT: mutual exclusion only works when threads lock the SAME monitor.

        // WRONG: each thread creates its own new Object() → no mutual exclusion
        final int[] wrongCount = {0};
        Runnable wrongTask = () -> {
            for (int i = 0; i < 10_000; i++) {
                synchronized (new Object()) {  // WRONG: each call creates a NEW object
                    wrongCount[0]++;
                }
            }
        };
        Thread wt1 = new Thread(wrongTask);
        Thread wt2 = new Thread(wrongTask);
        wt1.start(); wt2.start();
        wt1.join(); wt2.join();
        System.out.println("  S7 WRONG count (new Object() each time) = " + wrongCount[0]
                + "  (likely < 20000 due to race)");

        // RIGHT: shared lock object
        final Object sharedLock = new Object();
        final int[] rightCount = {0};
        Runnable rightTask = () -> {
            for (int i = 0; i < 10_000; i++) {
                synchronized (sharedLock) {  // RIGHT: same object every time
                    rightCount[0]++;
                }
            }
        };
        Thread rt1 = new Thread(rightTask);
        Thread rt2 = new Thread(rightTask);
        rt1.start(); rt2.start();
        rt1.join(); rt2.join();
        System.out.println("  S7 RIGHT count (shared lock) = " + rightCount[0] + "  (expected 20000)");
        // RULE: must sync on SAME object; each `new Object()` is a different monitor
    }

    // ─────────────────────────────────────────────────────────────
    // S8: deadlock demo (pattern only) + ordered fix
    // ─────────────────────────────────────────────────────────────
    static void s8_deadlockAndFix() throws Exception {
        System.out.println("\n── S8: deadlock pattern + ordered-lock fix ──");
        // CONCEPT: Deadlock requires circular wait between threads.
        //          Four conditions: mutual exclusion, hold-and-wait,
        //          no preemption, circular wait.

        // WRONG (pattern — NOT executed to avoid hanging):
        System.out.println("  S8 WRONG pattern (not run — would deadlock):");
        System.out.println("         T1: acquires lockA → tries lockB");
        System.out.println("         T2: acquires lockB → tries lockA");
        System.out.println("         → circular wait → DEADLOCK");

        // RIGHT: both threads acquire locks in SAME order (A then B)
        final Object lockA = new Object();
        final Object lockB = new Object();
        final AtomicInteger work = new AtomicInteger(0);

        Thread t1 = new Thread(() -> {
            synchronized (lockA) {           // acquire A first
                synchronized (lockB) {       // then B
                    work.incrementAndGet();
                    System.out.println("  S8 T1: acquired A→B, work=" + work.get());
                }
            }
        }, "T1");

        Thread t2 = new Thread(() -> {
            synchronized (lockA) {           // acquire A first (same order as T1)
                synchronized (lockB) {       // then B
                    work.incrementAndGet();
                    System.out.println("  S8 T2: acquired A→B, work=" + work.get());
                }
            }
        }, "T2");

        t1.start(); t2.start();
        t1.join(); t2.join();
        System.out.println("  S8 RIGHT: consistent A→B ordering; no circular wait; both completed");
        // RULE: deadlock requires: mutual exclusion + hold-and-wait + no preemption
        //       + circular wait; fix: consistent lock ordering
    }

    // ─────────────────────────────────────────────────────────────
    // S9: livelock
    // ─────────────────────────────────────────────────────────────
    static void s9_livelock() throws Exception {
        System.out.println("\n── S9: livelock ──");
        // CONCEPT: Both threads are active but keep yielding to each other —
        //          no progress made. Like two people stepping the same direction
        //          in a corridor.

        AtomicBoolean aliceTrying = new AtomicBoolean(false);
        AtomicBoolean bobTrying   = new AtomicBoolean(false);
        AtomicBoolean aliceDone   = new AtomicBoolean(false);
        AtomicBoolean bobDone     = new AtomicBoolean(false);

        Thread alice = new Thread(() -> {
            aliceTrying.set(true);
            for (int i = 0; i < 20; i++) {
                if (bobTrying.get()) {
                    // "be polite" — yield, wait for Bob
                    System.out.println("  S9 Alice: Bob is trying, I'll yield (iter " + i + ")");
                    Thread.yield();
                    try { Thread.sleep(10); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                } else {
                    System.out.println("  S9 Alice: proceeding!");
                    aliceDone.set(true);
                    aliceTrying.set(false);
                    return;
                }
            }
            System.out.println("  S9 Alice: gave up after 20 iterations (livelock victim)");
            aliceTrying.set(false);
        }, "Alice");

        Thread bob = new Thread(() -> {
            bobTrying.set(true);
            for (int i = 0; i < 20; i++) {
                if (aliceTrying.get()) {
                    // "be polite" — yield, wait for Alice
                    System.out.println("  S9   Bob: Alice is trying, I'll yield (iter " + i + ")");
                    Thread.yield();
                    try { Thread.sleep(10); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                } else {
                    System.out.println("  S9   Bob: proceeding!");
                    bobDone.set(true);
                    bobTrying.set(false);
                    return;
                }
            }
            System.out.println("  S9   Bob: gave up after 20 iterations (livelock victim)");
            bobTrying.set(false);
        }, "Bob");

        alice.start(); bob.start();
        alice.join(); bob.join();

        if (!aliceDone.get() && !bobDone.get()) {
            System.out.println("  S9 LIVELOCK: both were busy, neither made progress");
        }
        // RULE: livelock = threads active but make no progress
        //       (like two people stepping same direction in corridor)
    }

    // ─────────────────────────────────────────────────────────────
    // S10: starvation
    // ─────────────────────────────────────────────────────────────
    static void s10_starvation() throws Exception {
        System.out.println("\n── S10: starvation — intrinsic locks are unfair ──");
        // CONCEPT: A "hungry" thread that acquires/releases rapidly can starve
        //          other threads because intrinsic locks have no FIFO guarantee.

        final Object lock = new Object();
        AtomicInteger highCount = new AtomicInteger(0);
        AtomicInteger lowCount  = new AtomicInteger(0);
        AtomicBoolean running   = new AtomicBoolean(true);

        // High-priority thread: acquires lock rapidly in a tight loop
        Thread highPri = new Thread(() -> {
            while (running.get()) {
                synchronized (lock) {
                    highCount.incrementAndGet();
                }
                // no sleep — spins immediately back
            }
        }, "HighPri");

        // Low-priority thread: also tries to acquire the same lock
        Thread lowPri = new Thread(() -> {
            while (running.get()) {
                synchronized (lock) {
                    lowCount.incrementAndGet();
                }
            }
        }, "LowPri");

        highPri.start();
        lowPri.start();

        Thread.sleep(500); // let them race for 500ms
        running.set(false);

        highPri.join(1000);
        lowPri.join(1000);

        System.out.println("  S10 HighPri acquisitions: " + highCount.get());
        System.out.println("  S10 LowPri  acquisitions: " + lowCount.get());
        System.out.println("  S10 Ratio high/low = " + (highCount.get() / Math.max(1, lowCount.get()))
                + "x  — shows imbalance (starvation)");
        // RULE: starvation = thread ready but never scheduled;
        //       intrinsic locks are unfair (no FIFO)
    }

    // ─────────────────────────────────────────────────────────────
    // S11: reentrancy of synchronized
    // ─────────────────────────────────────────────────────────────
    static void s11_reentrancy() throws Exception {
        System.out.println("\n── S11: reentrancy of synchronized ──");
        // CONCEPT: The same thread can re-enter its own intrinsic lock.
        //          The JVM tracks a hold count; the lock is released only
        //          when hold count reaches zero.

        class ReentrantExample {
            synchronized void outer() {
                System.out.println("  S11 outer(): hold count 1 — calling inner()");
                inner(); // same thread, same lock — re-entry is allowed
                System.out.println("  S11 outer(): returned from inner(), hold count back to 1");
            }
            synchronized void inner() {
                System.out.println("  S11 inner(): hold count 2 — reentrant lock acquired");
            }
        }

        new ReentrantExample().outer();
        System.out.println("  S11 outer → inner (reentrant, hold count goes 1→2→back) — no deadlock");
        // RULE: intrinsic locks are reentrant; synchronized method can call
        //       another synchronized method on same `this`
    }

    // ─────────────────────────────────────────────────────────────
    // S12: synchronized(null) trap
    // ─────────────────────────────────────────────────────────────
    static void s12_synchronizedNull() throws Exception {
        System.out.println("\n── S12: synchronized(null) → NullPointerException ──");
        // CONCEPT: The JVM must dereference the lock reference at runtime.
        //          null has no object header / monitor → NPE.

        @SuppressWarnings("all") // intentional: demonstrating NPE from null monitor
        Object ref = null;
        try {
            synchronized (ref) {   // WRONG: ref is null
                System.out.println("  This line will never print");
            }
        } catch (NullPointerException e) {
            System.out.println("  S12 synchronized(null) → NullPointerException (caught)");
        }
        // RULE: locking on null throws NPE at runtime — no compiler warning
    }

    // ─────────────────────────────────────────────────────────────
    // S13: guarded suspension — while not if
    // ─────────────────────────────────────────────────────────────
    static void s13_guardedSuspension() throws Exception {
        System.out.println("\n── S13: guarded suspension — while vs if around wait() ──");
        // CONCEPT: After wait() returns, the condition may still be false
        //          (spurious wakeup or another thread consumed the resource).
        //          Always re-check with while, never if.

        final Object lock = new Object();
        final boolean[] ready = {false};

        // WRONG pattern illustration: if(!ready) wait()
        System.out.println("  S13 WRONG: if(!ready) wait() — spurious wakeup bypasses re-check");
        System.out.println("             WRONG output: consumer proceeds even though ready=false");

        // RIGHT: consumer using while loop
        Thread rightConsumer = new Thread(() -> {
            synchronized (lock) {
                try {
                    while (!ready[0]) {   // RIGHT: re-checks after every wakeup
                        lock.wait();
                    }
                    System.out.println("  S13 RIGHT consumer: ready=" + ready[0] + ", proceeding safely");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "RightConsumer");

        Thread producer = new Thread(() -> {
            try { Thread.sleep(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            synchronized (lock) {
                ready[0] = true;
                System.out.println("  S13 Producer: set ready=true, calling notifyAll()");
                lock.notifyAll();
            }
        }, "Producer");

        rightConsumer.start();
        producer.start();
        rightConsumer.join();
        producer.join();
        // RULE: ALWAYS use while loop around wait();
        //       spurious wakeups are real (OS-level)
    }

    // ─────────────────────────────────────────────────────────────
    // S14: monitor pattern — BoundedBuffer
    // ─────────────────────────────────────────────────────────────
    static void s14_monitorPattern() throws Exception {
        System.out.println("\n── S14: monitor pattern — BoundedBuffer ──");
        // CONCEPT: Encapsulate shared state, lock, and wait/notify in one class.
        //          Callers get a clean, thread-safe API with no visible locking.

        class BoundedBuffer<T> {
            private final List<T> buffer = new ArrayList<>();
            private final int capacity;

            BoundedBuffer(int capacity) { this.capacity = capacity; }

            synchronized void put(T item) throws InterruptedException {
                while (buffer.size() == capacity) wait();  // full — wait for space
                buffer.add(item);
                System.out.println("  S14 put: " + item + " (size=" + buffer.size() + ")");
                notifyAll();
            }

            synchronized T take() throws InterruptedException {
                while (buffer.isEmpty()) wait();           // empty — wait for item
                T item = buffer.remove(0);
                System.out.println("  S14 take: " + item + " (size=" + buffer.size() + ")");
                notifyAll();
                return item;
            }
        }

        BoundedBuffer<Integer> bb = new BoundedBuffer<>(3);
        int TOTAL = 10;

        Thread p1 = new Thread(() -> {
            for (int i = 1; i <= 5; i++) {
                try { bb.put(i); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
        }, "Producer-1");

        Thread p2 = new Thread(() -> {
            for (int i = 6; i <= TOTAL; i++) {
                try { bb.put(i); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
        }, "Producer-2");

        Thread c1 = new Thread(() -> {
            for (int i = 0; i < 5; i++) {
                try { bb.take(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
        }, "Consumer-1");

        Thread c2 = new Thread(() -> {
            for (int i = 0; i < 5; i++) {
                try { bb.take(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
        }, "Consumer-2");

        p1.start(); p2.start(); c1.start(); c2.start();
        p1.join(); p2.join(); c1.join(); c2.join();
        System.out.println("  S14 BoundedBuffer: all 10 puts/takes completed");
        // RULE: monitor pattern = encapsulate state + lock + wait/notify in one class;
        //       clean API hides threading
    }

    // ─────────────────────────────────────────────────────────────
    // S15: wait() without synchronized → IllegalMonitorStateException
    // ─────────────────────────────────────────────────────────────
    static void s15_waitWithoutSynchronized() throws Exception {
        System.out.println("\n── S15: wait/notify outside synchronized → IllegalMonitorStateException ──");
        // CONCEPT: wait/notify are operations on a monitor. You must OWN the
        //          monitor (hold the lock) before invoking them.

        Object sharedObj = new Object();

        // WRONG: wait() without holding the monitor
        try {
            sharedObj.wait(1); // WRONG — not inside synchronized(sharedObj)
        } catch (IllegalMonitorStateException e) {
            System.out.println("  S15 wait()  outside sync → IllegalMonitorStateException: "
                    + e.getClass().getSimpleName());
        }

        // WRONG: notify() without holding the monitor
        try {
            sharedObj.notify(); // WRONG — not inside synchronized(sharedObj)
        } catch (IllegalMonitorStateException e) {
            System.out.println("  S15 notify() outside sync → IllegalMonitorStateException: "
                    + e.getClass().getSimpleName());
        }

        System.out.println("  S15 must hold monitor to call wait/notify");
        // RULE: wait(), notify(), notifyAll() require caller to hold the object's monitor
    }

    // ─────────────────────────────────────────────────────────────
    // S16: lost notification — notify before wait
    // ─────────────────────────────────────────────────────────────
    static void s16_lostNotification() throws Exception {
        System.out.println("\n── S16: lost notification — notify fires before wait ──");
        // CONCEPT: notify() has no memory. If fired before the consumer calls
        //          wait(), the notification is silently dropped.

        final Object lock = new Object();
        final boolean[] flag = {false};

        // WRONG: producer notifies before consumer starts waiting
        Thread wrongProducer = new Thread(() -> {
            synchronized (lock) {
                flag[0] = true;
                System.out.println("  S16 WRONG producer: flag=true, calling notify() (consumer not yet waiting)");
                lock.notify();  // WRONG: fires into the void
            }
        }, "WrongProducer");

        wrongProducer.start();
        wrongProducer.join(); // producer finishes first

        // consumer arrives AFTER notify was fired → waits forever (we use join timeout)
        Thread wrongConsumer = new Thread(() -> {
            synchronized (lock) {
                try {
                    // WRONG: no condition check before wait
                    lock.wait(500); // will time out because notify already fired
                    System.out.println("  S16 WRONG consumer woke (timeout/spurious) — flag=" + flag[0]);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "WrongConsumer");

        wrongConsumer.start();
        wrongConsumer.join(1000);
        if (wrongConsumer.isAlive()) {
            System.out.println("  S16 LOST NOTIFICATION: consumer stuck (timed out after 500ms join check)");
            wrongConsumer.interrupt();
        } else {
            System.out.println("  S16 LOST NOTIFICATION: consumer timed out — notify was lost");
        }

        // RIGHT: consumer checks volatile flag BEFORE calling wait
        final boolean[] rightFlag = {false};
        final Object rightLock = new Object();

        Thread rightProducer = new Thread(() -> {
            synchronized (rightLock) {
                rightFlag[0] = true;
                System.out.println("  S16 RIGHT  producer: flag=true, calling notifyAll()");
                rightLock.notifyAll();
            }
        }, "RightProducer");

        rightProducer.start();
        rightProducer.join();

        Thread rightConsumer = new Thread(() -> {
            synchronized (rightLock) {
                try {
                    while (!rightFlag[0]) rightLock.wait(); // RIGHT: checks flag FIRST
                    System.out.println("  S16 RIGHT  consumer: flag=" + rightFlag[0] + " — no wait needed");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "RightConsumer");

        rightConsumer.start();
        rightConsumer.join();
        // RULE: if notify fires before wait, notification is silently dropped;
        //       always check condition before waiting
    }

    // ─────────────────────────────────────────────────────────────
    // S17: synchronized on String literal trap
    // ─────────────────────────────────────────────────────────────
    static void s17_stringLiteralLockTrap() throws Exception {
        System.out.println("\n── S17: synchronized on String literal — shared interned monitor ──");
        // CONCEPT: String literals are interned by the JVM. "lock" in ClassA
        //          and "lock" in ClassB refer to the EXACT SAME object.
        //          They unexpectedly block each other.

        final String SHARED_LITERAL = "shared-lock"; // interned
        final AtomicInteger progress = new AtomicInteger(0);
        CountDownLatch latch = new CountDownLatch(1);

        // Simulates two unrelated classes both using the same string literal as lock
        Thread threadA = new Thread(() -> {
            synchronized ("shared-lock") {  // "shared-lock" is interned
                System.out.println("  S17 ClassA: holding 'shared-lock' monitor (sleeping 300ms)");
                latch.countDown();
                try { Thread.sleep(300); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                progress.set(1);
                System.out.println("  S17 ClassA: releasing 'shared-lock' monitor");
            }
        }, "ClassA-Thread");

        threadA.start();
        latch.await(); // wait until ClassA holds the lock

        long start = System.currentTimeMillis();
        // ClassB tries to use the SAME "shared-lock" literal — will be blocked!
        synchronized (SHARED_LITERAL) {   // same interned object as "shared-lock"
            long waited = System.currentTimeMillis() - start;
            System.out.println("  S17 ClassB: acquired 'shared-lock' after ~" + waited
                    + "ms — was blocked by ClassA (unexpected contention!)");
            System.out.println("  S17 progress when ClassB entered = " + progress.get()
                    + "  (ClassA had to finish first)");
        }

        threadA.join();
        System.out.println("  S17 Two unrelated classes blocked each other via interned String literal");
        System.out.println("  S17 Fix: use a private static final Object LOCK = new Object() instead");
        // RULE: String literals are interned (JVM pools them);
        //       "lock" in two classes is THE SAME object → shared monitor
    }

    // ─────────────────────────────────────────────────────────────
    // S18: wait(timeout) timed wait
    // ─────────────────────────────────────────────────────────────
    static void s18_waitTimeout() throws Exception {
        System.out.println("\n── S18: wait(timeout) — timed wait ──");
        // CONCEPT: wait(ms) wakes the thread after the timeout even if no notify()
        //          is ever called. The caller MUST re-check the condition on return —
        //          the wakeup could be a timeout OR a spurious wakeup.

        final Object lock = new Object();
        final boolean[] conditionMet = {false};

        Thread consumer = new Thread(() -> {
            synchronized (lock) {
                try {
                    long before = System.currentTimeMillis();
                    while (!conditionMet[0]) {
                        lock.wait(500);  // timed wait — wakes up even without notify
                        long elapsed = System.currentTimeMillis() - before;
                        System.out.println("  S18 consumer woke after ~" + elapsed
                                + "ms — condition=" + conditionMet[0] + " — exiting gracefully");
                        break; // no notify will come; accept the timeout
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "TimedConsumer");

        // Producer is absent — never notifies
        consumer.start();
        consumer.join();
        System.out.println("  S18 timed out after ~500ms — avoid permanent block");
        // RULE: wait(ms) = timed wait; ALWAYS re-check condition after return
        //       (may be spurious or timeout, not notify)
    }

    // ─────────────────────────────────────────────────────────────
    // S19: two instances — each has own lock → concurrent
    // ─────────────────────────────────────────────────────────────
    static void s19_twoInstances() throws Exception {
        System.out.println("\n── S19: two instances — each has own lock → run concurrently ──");
        // CONCEPT: synchronized instance method locks on `this`.
        //          Two different instances have two different `this` objects
        //          → two different monitors → threads run in parallel.

        class Instance {
            private final String name;
            Instance(String name) { this.name = name; }

            synchronized void work() throws InterruptedException {
                System.out.println("  S19 " + name + ": starting work at "
                        + System.currentTimeMillis() % 100_000 + "ms");
                Thread.sleep(200);
                System.out.println("  S19 " + name + ": finished work at "
                        + System.currentTimeMillis() % 100_000 + "ms");
            }
        }

        Instance i1 = new Instance("i1");
        Instance i2 = new Instance("i2");

        Thread t1 = new Thread(() -> {
            try { i1.work(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        Thread t2 = new Thread(() -> {
            try { i2.work(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });

        long start = System.currentTimeMillis();
        t1.start(); t2.start();
        t1.join(); t2.join();
        long elapsed = System.currentTimeMillis() - start;
        System.out.println("  S19 total elapsed ~" + elapsed
                + "ms (≈200ms, not 400ms — ran concurrently!)");
        // RULE: synchronized instance method locks on `this`;
        //       different instances = different monitors = concurrent
    }

    // ─────────────────────────────────────────────────────────────
    // S20: instance sync + static sync = two different locks
    // ─────────────────────────────────────────────────────────────
    static void s20_instancePlusStaticLocks() throws Exception {
        System.out.println("\n── S20: instance sync + static sync = two different locks ──");
        // CONCEPT: instance method locks on `this`; static method locks on
        //          ClassName.class. They are ENTIRELY UNRELATED monitors.
        //          Both can run simultaneously.

        class MixedLock {
            synchronized void instanceWork() throws InterruptedException {
                System.out.println("  S20 instanceWork start  (locks on `this`)          t="
                        + System.currentTimeMillis() % 100_000);
                Thread.sleep(200);
                System.out.println("  S20 instanceWork finish (releases `this`)           t="
                        + System.currentTimeMillis() % 100_000);
            }
            static synchronized void staticWork() throws InterruptedException {
                System.out.println("  S20 staticWork  start  (locks on MixedLock.class)  t="
                        + System.currentTimeMillis() % 100_000);
                Thread.sleep(200);
                System.out.println("  S20 staticWork  finish (releases MixedLock.class)  t="
                        + System.currentTimeMillis() % 100_000);
            }
        }

        MixedLock ml = new MixedLock();
        Thread t1 = new Thread(() -> {
            try { ml.instanceWork(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "T1-instance");
        Thread t2 = new Thread(() -> {
            try { MixedLock.staticWork(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "T2-static");

        long start = System.currentTimeMillis();
        t1.start(); t2.start();
        t1.join(); t2.join();
        long elapsed = System.currentTimeMillis() - start;
        System.out.println("  S20 elapsed ~" + elapsed + "ms (≈200ms — different locks, ran concurrently)");
        // RULE: `synchronized` instance method locks `this`;
        //       `static synchronized` locks `ClassName.class`; no relation
    }

    // ─────────────────────────────────────────────────────────────
    // S21: synchronized + non-synchronized on same object
    // ─────────────────────────────────────────────────────────────
    static void s21_syncPlusNonSync() throws Exception {
        System.out.println("\n── S21: synchronized + non-synchronized on same object ──");
        // CONCEPT: A non-synchronized method does NOT acquire any monitor.
        //          It runs freely even while another thread holds the same object's lock.

        class Mixed {
            synchronized void safeOp() throws InterruptedException {
                System.out.println("  S21 T1 safeOp: entered (holding lock)");
                Thread.sleep(300);
                System.out.println("  S21 T1 safeOp: exiting (releasing lock)");
            }
            void unsafeRead() {
                // NOT synchronized — ignores the monitor entirely
                System.out.println("  S21 T2 unsafeRead: entered (no lock required, bypasses monitor)");
            }
        }

        Mixed m = new Mixed();

        Thread t1 = new Thread(() -> {
            try { m.safeOp(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "T1-safeOp");

        Thread t2 = new Thread(() -> {
            m.unsafeRead(); // NOT blocked even though T1 holds the lock
        }, "T2-unsafeRead");

        Thread t3 = new Thread(() -> {
            try { m.safeOp(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "T3-safeOp");

        t1.start();
        Thread.sleep(50); // let T1 enter and hold lock
        t2.start(); // T2 runs immediately — not blocked
        t3.start(); // T3 blocks until T1 releases
        t1.join(); t2.join(); t3.join();
        System.out.println("  S21 T2 entered unsafeRead while T1 held lock — non-sync bypasses monitor");
        // RULE: non-synchronized method ignores the monitor entirely;
        //       sync protects critical section only for threads that also sync
    }

    // ─────────────────────────────────────────────────────────────
    // S22: two different synchronized methods — same lock
    // ─────────────────────────────────────────────────────────────
    static void s22_twoSyncMethodsSameInstance() throws Exception {
        System.out.println("\n── S22: two synchronized methods on same instance — same lock ──");
        // CONCEPT: All synchronized instance methods on the same object share
        //          the same monitor (this). Holding the lock for methodA also
        //          blocks any thread trying to enter methodB.

        class SameInstance {
            synchronized void methodA() throws InterruptedException {
                System.out.println("  S22 T1 methodA: entered (holds `this` lock)");
                Thread.sleep(300);
                System.out.println("  S22 T1 methodA: exiting");
            }
            synchronized void methodB() {
                System.out.println("  S22 T2 methodB: entered after methodA released `this` lock");
            }
        }

        SameInstance si = new SameInstance();
        long start = System.currentTimeMillis();

        Thread t1 = new Thread(() -> {
            try { si.methodA(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "T1");

        Thread t2 = new Thread(() -> {
            si.methodB();
            long waited = System.currentTimeMillis() - start;
            System.out.println("  S22 T2 waited ~" + waited + "ms before entering methodB");
        }, "T2");

        t1.start();
        Thread.sleep(20); // ensure T1 enters methodA first
        t2.start();
        t1.join(); t2.join();
        // RULE: all synchronized instance methods of same object share same lock (`this`)
    }

    // ─────────────────────────────────────────────────────────────
    // S23: subclass overrides synchronized without synchronized
    // ─────────────────────────────────────────────────────────────
    static void s23_subclassOverrideSync() throws Exception {
        System.out.println("\n── S23: subclass override drops synchronized — race condition ──");
        // CONCEPT: `synchronized` is a method-level keyword, not inheritable.
        //          Overriding without `synchronized` removes thread-safety silently.

        class Parent {
            int counter = 0;
            synchronized void compute() {
                counter++;
            }
        }

        // Baseline: Parent.compute() is synchronized — safe
        Parent p = new Parent();
        p.compute(); p.compute();
        System.out.println("  S23 Parent baseline: counter=" + p.counter + "  (synchronized, correct)");

        // WRONG: @Override removes synchronized — no lock acquired
        class Child extends Parent {
            @Override
            void compute() {   // no synchronized — race condition!
                counter++;
            }
        }

        Child child = new Child();
        Runnable task = () -> {
            for (int i = 0; i < 10_000; i++) child.compute();
        };
        Thread t1 = new Thread(task);
        Thread t2 = new Thread(task);
        t1.start(); t2.start();
        t1.join(); t2.join();

        System.out.println("  S23 WRONG (Child no sync): counter = " + child.counter
                + "  (expected 20000 — race → likely less)");

        // RIGHT: add synchronized to the override
        class SafeChild extends Parent {
            @Override
            synchronized void compute() {   // RIGHT: explicitly add synchronized
                counter++;
            }
        }

        SafeChild sc = new SafeChild();
        Runnable safeTask = () -> {
            for (int i = 0; i < 10_000; i++) sc.compute();
        };
        Thread st1 = new Thread(safeTask);
        Thread st2 = new Thread(safeTask);
        st1.start(); st2.start();
        st1.join(); st2.join();
        System.out.println("  S23 RIGHT (SafeChild with sync): counter = " + sc.counter
                + "  (expected 20000)");
        // RULE: `synchronized` is NOT inherited; overriding removes the guarantee;
        //       no compiler warning
    }

    // ─────────────────────────────────────────────────────────────
    // S24: synchronized(this) block vs synchronized method
    // ─────────────────────────────────────────────────────────────
    static void s24_syncBlockVsMethod() throws Exception {
        System.out.println("\n── S24: synchronized block vs synchronized method — throughput ──");
        // CONCEPT: synchronized block with `this` is equivalent to a synchronized method,
        //          BUT the block can be narrower — setup/cleanup run without holding the lock.
        //          Result: fewer threads waiting → higher throughput.

        class WorkSimulator {
            int resultA = 0;
            int resultB = 0;

            synchronized void fullMethod() throws InterruptedException {
                Thread.sleep(5);   // setup (while holding lock — wasteful)
                resultA++;
                Thread.sleep(5);   // cleanup (while holding lock — wasteful)
            }

            void partialBlock() throws InterruptedException {
                Thread.sleep(5);   // setup — NOT holding lock (concurrent)
                synchronized (this) {
                    resultB++;     // only critical section guarded
                }
                Thread.sleep(5);   // cleanup — NOT holding lock (concurrent)
            }
        }

        WorkSimulator ws = new WorkSimulator();
        int THREADS = 4;
        int OPS = 10;

        ExecutorService exec = Executors.newFixedThreadPool(THREADS);

        long startFull = System.currentTimeMillis();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < THREADS * OPS; i++) {
            futures.add(exec.submit(() -> {
                try { ws.fullMethod(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }));
        }
        for (Future<?> f : futures) f.get();
        long fullTime = System.currentTimeMillis() - startFull;

        long startPartial = System.currentTimeMillis();
        futures.clear();
        for (int i = 0; i < THREADS * OPS; i++) {
            futures.add(exec.submit(() -> {
                try { ws.partialBlock(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }));
        }
        for (Future<?> f : futures) f.get();
        long partialTime = System.currentTimeMillis() - startPartial;
        exec.shutdown();

        System.out.println("  S24 fullMethod (lock held during setup+cleanup): " + fullTime + "ms, resultA=" + ws.resultA);
        System.out.println("  S24 partialBlock (lock only around critical):    " + partialTime + "ms, resultB=" + ws.resultB);
        System.out.println("  S24 partialBlock faster by ~" + (fullTime - partialTime) + "ms — narrower lock = higher throughput");
        // RULE: synchronized block = same lock as synchronized method if using `this`;
        //       but can release sooner; also allows different lock object
    }

    // ─────────────────────────────────────────────────────────────
    // S25: two separate lock objects — no false contention
    // ─────────────────────────────────────────────────────────────
    static void s25_separateLockObjects() throws Exception {
        System.out.println("\n── S25: fine-grained locking — separate lock objects ──");
        // CONCEPT: Using a single coarse lock (like `this`) serializes ALL operations.
        //          Separate locks per independent data set allow true parallelism.

        class FineGrained {
            int counterA = 0;
            int counterB = 0;
            final Object lockA = new Object();
            final Object lockB = new Object();

            void incrementA() { synchronized (lockA) { counterA++; } }
            void incrementB() { synchronized (lockB) { counterB++; } }
        }

        class CoarseGrained {
            int counterA = 0;
            int counterB = 0;

            synchronized void incrementA() { counterA++; }
            synchronized void incrementB() { counterB++; }
        }

        int OPS = 50_000;

        // Fine-grained: lockA and lockB are independent
        FineGrained fg = new FineGrained();
        long fineStart = System.currentTimeMillis();
        Thread fg1 = new Thread(() -> { for (int i=0;i<OPS;i++) fg.incrementA(); }, "FG-A1");
        Thread fg2 = new Thread(() -> { for (int i=0;i<OPS;i++) fg.incrementA(); }, "FG-A2");
        Thread fg3 = new Thread(() -> { for (int i=0;i<OPS;i++) fg.incrementB(); }, "FG-B1");
        Thread fg4 = new Thread(() -> { for (int i=0;i<OPS;i++) fg.incrementB(); }, "FG-B2");
        fg1.start(); fg2.start(); fg3.start(); fg4.start();
        fg1.join(); fg2.join(); fg3.join(); fg4.join();
        long fineTime = System.currentTimeMillis() - fineStart;

        // Coarse-grained: single `this` lock serializes A and B threads
        CoarseGrained cg = new CoarseGrained();
        long coarseStart = System.currentTimeMillis();
        Thread cg1 = new Thread(() -> { for (int i=0;i<OPS;i++) cg.incrementA(); }, "CG-A1");
        Thread cg2 = new Thread(() -> { for (int i=0;i<OPS;i++) cg.incrementA(); }, "CG-A2");
        Thread cg3 = new Thread(() -> { for (int i=0;i<OPS;i++) cg.incrementB(); }, "CG-B1");
        Thread cg4 = new Thread(() -> { for (int i=0;i<OPS;i++) cg.incrementB(); }, "CG-B2");
        cg1.start(); cg2.start(); cg3.start(); cg4.start();
        cg1.join(); cg2.join(); cg3.join(); cg4.join();
        long coarseTime = System.currentTimeMillis() - coarseStart;

        System.out.println("  S25 FineGrained:   A=" + fg.counterA + " B=" + fg.counterB
                + "  time=" + fineTime + "ms");
        System.out.println("  S25 CoarseGrained: A=" + cg.counterA + " B=" + cg.counterB
                + "  time=" + coarseTime + "ms");
        System.out.println("  S25 Fine-grained faster by ~" + (coarseTime - fineTime)
                + "ms — lockA/lockB contention is independent");
        // RULE: fine-grained locking = less contention = higher throughput;
        //       cost = more complex code
    }
}
