package topics.multihreading.locks;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * ThreadBasics.java
 * Teaching file: Thread lifecycle, primitives, and race condition demos.
 * Each method = one scenario. Pattern: CONCEPT → WRONG → RIGHT → RULE.
 *
 * Compile: javac --enable-preview --release 21 ThreadBasics.java
 * Run:     java  --enable-preview topics.multihreading.locks.ThreadBasics
 */
public class ThreadBasics {

    // ─── Static fields required by multiple scenarios ───────────────────────
    static volatile boolean r2_stopFlag = false;
    static int              r3_data     = 0;
    static volatile boolean r3_ready    = false;
    static int              r8_staticCounter = 0;

    // ─── Helper ──────────────────────────────────────────────────────────────
    /** Blows the stack intentionally — used by T16. */
    static void deepRecurse(int d) { deepRecurse(d + 1); }

    // =========================================================================
    // ═══ T — THREAD BASICS ═══
    // =========================================================================

    // ─── T1: extend Thread ───────────────────────────────────────────────────
    static void t1_extendThread() throws Exception {
        // CONCEPT: subclass Thread, override run(), call start() then join()
        class Worker extends Thread {
            Worker() { super("t1-worker"); }
            @Override public void run() {
                System.out.println("T1 running in thread: " + Thread.currentThread().getName());
            }
        }
        Worker w = new Worker();
        w.start();
        w.join();
        System.out.println("T1 done.");
        // RULE: extend Thread only when no other superclass is needed
    }

    // ─── T2: implement Runnable ───────────────────────────────────────────────
    static void t2_implementRunnable() throws Exception {
        // CONCEPT: separate task (Runnable) from carrier (Thread)
        class Task implements Runnable {
            @Override public void run() {
                System.out.println("T2 running in thread: " + Thread.currentThread().getName());
            }
        }
        Thread t = new Thread(new Task(), "t2-worker");
        t.start();
        t.join();
        System.out.println("T2 done.");
        // RULE: Runnable decouples task from Thread — preferred; class can still extend something else
    }

    // ─── T3: lambda runnable ─────────────────────────────────────────────────
    static void t3_lambdaRunnable() throws Exception {
        // CONCEPT: Runnable is @FunctionalInterface → lambda works
        Thread t = new Thread(
            () -> System.out.println("T3 running in thread: " + Thread.currentThread().getName()),
            "t3-worker"
        );
        t.start();
        t.join();
        System.out.println("T3 done.");
        // RULE: Runnable is @FunctionalInterface → lambda works
    }

    // ─── T4: run() vs start() ────────────────────────────────────────────────
    static void t4_runVsStart() throws Exception {
        // CONCEPT: start() asks JVM to spawn a new OS thread; run() is a plain method call

        Thread t = new Thread(
            () -> System.out.println("T4 executing on thread: " + Thread.currentThread().getName()),
            "t4-worker"
        );

        // WRONG: calling run() directly — executes on the CURRENT (main) thread
        System.out.print("T4 WRONG (run()): ");
        t.run();   // prints "main" — the lambda runs on the calling thread, not t4-worker

        // RIGHT: calling start() — JVM spawns a new OS thread
        Thread t2 = new Thread(
            () -> System.out.println("T4 RIGHT executing on thread: " + Thread.currentThread().getName()),
            "t4-worker"
        );
        System.out.print("T4 RIGHT (start()): ");
        t2.start();
        t2.join();

        // RULE: run() = plain method call on current thread; start() = JVM spawns new OS thread
    }

    // ─── T5: can't restart same thread ───────────────────────────────────────
    static void t5_cantRestartThread() throws Exception {
        // CONCEPT: Thread state machine — once TERMINATED, you cannot restart
        Thread t = new Thread(() -> System.out.println("T5 first run"), "t5-worker");
        t.start();
        t.join(); // now TERMINATED

        // WRONG: calling start() again on a terminated thread
        try {
            t.start(); // throws IllegalThreadStateException
            System.out.println("T5 WRONG: start() again — should not reach here");
        } catch (IllegalThreadStateException e) {
            System.out.println("T5 caught IllegalThreadStateException: " + e.getMessage()
                + " — thread is TERMINATED, cannot restart");
        }

        // RIGHT: create a brand-new Thread
        Thread t2 = new Thread(() -> System.out.println("T5 RIGHT: new thread, second run"), "t5-worker-2");
        t2.start();
        t2.join();
        // RULE: Thread is one-shot; state = TERMINATED after join; create new Thread() to re-run
    }

    // ─── T6: sleep / join / isAlive ──────────────────────────────────────────
    static void t6_sleepJoinIsAlive() throws Exception {
        // CONCEPT: isAlive() reflects thread state; join() blocks until TERMINATED
        Thread t = new Thread(() -> {
            try { Thread.sleep(300); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "t6-sleeper");

        t.start();
        System.out.println("T6 isAlive() after start: " + t.isAlive()); // true

        t.join();
        System.out.println("T6 isAlive() after join : " + t.isAlive()); // false
        // RULE: join() blocks caller; isAlive() = false only after TERMINATED
    }

    // ─── T7: cooperative interrupt ───────────────────────────────────────────
    static void t7_cooperativeInterrupt() throws Exception {
        // CONCEPT: interrupt() sets a flag; the thread must check it — JVM never force-kills

        Thread t = new Thread(() -> {
            int count = 0;
            // Thread.interrupted() — static method — checks AND CLEARS the flag
            // NOTE: always restore with Thread.currentThread().interrupt() inside a catch block
            while (!Thread.interrupted()) {
                count++;
            }
            System.out.println("T7 worker exited after " + count + " iterations (interrupt flag was set)");
        }, "t7-worker");

        t.start();
        Thread.sleep(10); // let worker spin for a bit
        t.interrupt();    // set the flag
        t.join(2000);
        System.out.println("T7 done.");
        // RULE: interrupt() sets flag; thread must CHECK it; never force-kill
    }

    // ─── T8: yield hint ──────────────────────────────────────────────────────
    static void t8_yieldHint() throws Exception {
        // CONCEPT: Thread.yield() hints the scheduler to give up the CPU slice — no guarantee

        Runnable looper = () -> {
            String name = Thread.currentThread().getName();
            for (int i = 1; i <= 3; i++) {
                System.out.println("T8 " + name + " step " + i);
                Thread.yield(); // hint only — OS may ignore
            }
        };

        Thread a = new Thread(looper, "t8-alpha");
        Thread b = new Thread(looper, "t8-beta");
        a.start(); b.start();
        a.join();  b.join();

        System.out.println("T8 yield = scheduler HINT only — output non-deterministic");
        // RULE: yield() has no guarantee; OS may ignore
    }

    // ─── T9: priority ────────────────────────────────────────────────────────
    static void t9_priority() throws Exception {
        // CONCEPT: setPriority() hints the OS — not a scheduling guarantee

        Thread lo   = new Thread(() ->
            System.out.println("T9 " + Thread.currentThread().getName()
                + " priority=" + Thread.currentThread().getPriority()), "t9-low");
        Thread norm = new Thread(() ->
            System.out.println("T9 " + Thread.currentThread().getName()
                + " priority=" + Thread.currentThread().getPriority()), "t9-norm");
        Thread hi   = new Thread(() ->
            System.out.println("T9 " + Thread.currentThread().getName()
                + " priority=" + Thread.currentThread().getPriority()), "t9-high");

        lo.setPriority(Thread.MIN_PRIORITY);   // 1
        norm.setPriority(Thread.NORM_PRIORITY);// 5
        hi.setPriority(Thread.MAX_PRIORITY);   // 10

        lo.start(); norm.start(); hi.start();
        lo.join();  norm.join();  hi.join();

        System.out.println("T9 priority = hint to OS — NOT guaranteed execution order");
        // RULE: setPriority() hint; on Linux maps to OS nice values
    }

    // ─── T10: daemon thread ───────────────────────────────────────────────────
    static void t10_daemonThread() throws Exception {
        // CONCEPT: JVM exits when all non-daemon threads finish; daemon threads are killed mid-run

        Thread daemon = new Thread(() -> {
            int n = 0;
            while (true) {
                System.out.println("T10 daemon tick " + (++n));
                try { Thread.sleep(80); }
                catch (InterruptedException e) { break; }
            }
        }, "t10-daemon");

        // must call setDaemon(true) BEFORE start() — otherwise IllegalThreadStateException
        daemon.setDaemon(true);
        daemon.start();

        Thread.sleep(200);
        System.out.println("T10 main done — JVM kills daemon mid-run");
        // (daemon is still "running" here but JVM will not wait for it once main exits)
        // RULE: setDaemon(true) before start() or IllegalThreadStateException; JVM doesn't wait for daemons
    }

    // ─── T11: lifecycle states ────────────────────────────────────────────────
    static void t11_lifecycleStates() throws Exception {
        // CONCEPT:
        //   NEW           — created, not started
        //   RUNNABLE      — ready OR running (JVM's view; OS decides which CPU it gets)
        //   BLOCKED       — waiting to acquire a monitor lock
        //   WAITING       — wait() / join() with no timeout
        //   TIMED_WAITING — sleep(n) / wait(n)
        //   TERMINATED    — run() returned

        final Object lock = new Object();

        Thread t = new Thread(() -> {
            synchronized (lock) {
                try { lock.wait(500); } // TIMED_WAITING while inside wait(n)
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
        }, "t11-worker");

        System.out.println("T11 before start : " + t.getState()); // NEW

        t.start();
        Thread.sleep(50); // let it enter wait()
        System.out.println("T11 inside wait  : " + t.getState()); // TIMED_WAITING

        t.join();
        System.out.println("T11 after join   : " + t.getState()); // TERMINATED
        // RULE: RUNNABLE = ready OR running; OS decides which
    }

    // ─── T12: name, ID, currentThread() ──────────────────────────────────────
    static void t12_nameIdCurrentThread() throws Exception {
        // CONCEPT: every Thread has a unique ID, configurable name, and a ThreadGroup

        Thread t = new Thread(() -> {
            Thread me = Thread.currentThread();
            System.out.println("T12 worker — name=" + me.getName()
                + "  id=" + me.threadId()
                + "  group=" + me.getThreadGroup().getName());
        }, "t12-worker");

        t.start();
        t.join();

        System.out.println("T12 main thread id=" + Thread.currentThread().threadId());
        // RULE: getId() unique within JVM lifetime; getName() in every log line for traceability
    }

    // ─── T13: thread groups ───────────────────────────────────────────────────
    static void t13_threadGroups() throws Exception {
        // CONCEPT: ThreadGroup lets you interrupt a set of threads at once

        ThreadGroup group = new ThreadGroup("t13-batch");

        Runnable sleeper = () -> {
            try { Thread.sleep(300); }
            catch (InterruptedException e) {
                System.out.println("T13 " + Thread.currentThread().getName() + " interrupted");
            }
        };

        Thread a = new Thread(group, sleeper, "t13-worker-a");
        Thread b = new Thread(group, sleeper, "t13-worker-b");
        a.start(); b.start();

        Thread.sleep(50);
        System.out.println("T13 activeCount = " + group.activeCount());

        group.interrupt(); // interrupt all threads in group at once

        a.join(); b.join();
        System.out.println("T13 group interrupt done.");
        // RULE: ThreadGroup for bulk interrupt; superseded by ExecutorService + Future.cancel()
    }

    // ─── T14: uncaught exception handler ─────────────────────────────────────
    static void t14_uncaughtExceptionHandler() throws Exception {
        // CONCEPT: exceptions that escape run() reach the UncaughtExceptionHandler

        Thread t = new Thread(() -> {
            throw new RuntimeException("boom from t14-worker");
        }, "t14-worker");

        t.setUncaughtExceptionHandler((thread, ex) ->
            System.out.println("T14 caught — thread=" + thread.getName() + " ex=" + ex.getMessage())
        );

        t.start();
        t.join();
        System.out.println("T14 main still alive after worker threw.");
        // RULE: exceptions escaping run() go here; ExecutorService wraps them in ExecutionException
    }

    // ─── T15: ThreadFactory ───────────────────────────────────────────────────
    static void t15_threadFactory() throws Exception {
        // CONCEPT: ThreadFactory centralises thread configuration for every thread a pool creates

        ThreadFactory factory = r -> {
            Thread t = new Thread(r, "t15-factory-thread");
            t.setDaemon(false);
            t.setPriority(Thread.NORM_PRIORITY);
            return t;
        };

        Thread t = factory.newThread(
            () -> System.out.println("T15 running in: " + Thread.currentThread().getName())
        );
        t.start();
        t.join();
        System.out.println("T15 thread name was: " + t.getName());
        // RULE: ThreadFactory used by all ExecutorService — control naming/daemon/priority centrally
    }

    // ─── T16: each thread has own stack ──────────────────────────────────────
    static void t16_independentStack() throws Exception {
        // CONCEPT: each thread has its own call stack — a crash in one does not crash others

        Thread t = new Thread(() -> {
            try {
                deepRecurse(0); // will blow the stack
            } catch (StackOverflowError e) {
                System.out.println("T16 worker caught StackOverflowError — its stack is gone");
            }
        }, "t16-recursion");

        t.start();
        t.join();

        System.out.println("T16 main still running — each thread has independent stack");
        // RULE: stack per thread; OOM if too many threads exhaust native stack memory
    }

    // ─── T17: sleep holds lock vs wait releases lock ──────────────────────────
    static void t17_sleepVsWait() throws Exception {
        // CONCEPT: sleep() retains the monitor; wait() releases it

        // Part A — sleep holds the lock ─────────────────────────────────────
        final Object lockA = new Object();

        Thread sleeper = new Thread(() -> {
            synchronized (lockA) {
                try { Thread.sleep(400); } // holds lockA for 400ms
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                System.out.println("T17-A sleeper released lock");
            }
        }, "t17-sleeper");

        Thread blocker = new Thread(() -> {
            long start = System.currentTimeMillis();
            synchronized (lockA) { // BLOCKED until sleeper exits
                long waited = System.currentTimeMillis() - start;
                System.out.println("T17-A blocker waited ~" + waited + "ms (sleep holds lock)");
            }
        }, "t17-blocker");

        sleeper.start();
        Thread.sleep(20); // ensure sleeper enters synchronized block first
        blocker.start();
        sleeper.join(); blocker.join();

        // Part B — wait releases the lock ────────────────────────────────────
        final Object lockB = new Object();

        Thread waiter = new Thread(() -> {
            synchronized (lockB) {
                try { lockB.wait(400); } // releases lockB while waiting
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
        }, "t17-waiter");

        Thread other = new Thread(() -> {
            synchronized (lockB) { // can enter because waiter released lockB
                System.out.println("T17-B other: entered while waiter was waiting (wait releases lock)");
            }
        }, "t17-other");

        waiter.start();
        Thread.sleep(20); // ensure waiter is inside wait() before other tries
        other.start();
        waiter.join(); other.join();

        // RULE: sleep() holds monitor; wait() releases monitor → others can enter
    }

    // ─── T18: interrupted() vs isInterrupted() ───────────────────────────────
    static void t18_interruptedVsIsInterrupted() throws Exception {
        // CONCEPT: two methods — different behavior on the interrupt flag
        //   Thread.interrupted()      — STATIC,   reads AND CLEARS the flag
        //   thread.isInterrupted()    — INSTANCE, reads, DOES NOT clear

        Thread t = new Thread(() -> {
            Thread.currentThread().interrupt(); // manually set flag

            System.out.println("T18 isInterrupted()  first  call: " + Thread.currentThread().isInterrupted()); // true  (preserved)
            System.out.println("T18 interrupted()    first  call: " + Thread.interrupted());                   // true  (CLEARED)
            System.out.println("T18 isInterrupted()  second call: " + Thread.currentThread().isInterrupted()); // false (flag is gone)
            System.out.println("T18 interrupted()    second call: " + Thread.interrupted());                   // false
        }, "t18-worker");

        t.start();
        t.join();
        // RULE: interrupted() static, clears flag; isInterrupted() instance, preserves;
        //       calling interrupted() twice = loses signal
    }

    // ─── T19: Callable + FutureTask + Future.get() ───────────────────────────
    static void t19_callableFutureTask() throws Exception {
        // CONCEPT: Callable<V> = Runnable + return value + checked exception
        //          FutureTask bridges Callable → Thread
        //          future.get() blocks until result is ready (or throws ExecutionException)

        Callable<String> task = () -> {
            Thread.sleep(200);
            return "result-from-callable";
        };

        FutureTask<String> future = new FutureTask<>(task);
        Thread t = new Thread(future, "t19-callable-worker");
        t.start();

        System.out.println("T19 doing other work while callable runs...");

        String result = future.get(); // blocks until callable completes
        System.out.println("T19 result  = " + result);
        System.out.println("T19 isDone  = " + future.isDone());

        t.join();
        // NOTE: future.get(timeout, unit) throws TimeoutException if callable takes too long
        // RULE: Callable<V> = Runnable + return + checked exception;
        //       FutureTask bridges Callable→Thread; get(timeout,unit) throws TimeoutException
    }

    // =========================================================================
    // ═══ R — RACE CONDITIONS & THREAD SAFETY ═══
    // =========================================================================

    // ─── R1: unsynchronized counter race ─────────────────────────────────────
    static void r1_unsynchronizedCounterRace() throws Exception {
        // CONCEPT: count++ is NOT atomic — it compiles to: GETFIELD / IADD / PUTFIELD
        // Two threads interleaving those 3 ops lose updates

        int[] count = {0};
        int iterations = 10_000;

        Runnable inc = () -> {
            for (int i = 0; i < iterations; i++) {
                count[0]++; // read + add + write = 3 ops; interleaving loses updates
            }
        };

        Thread a = new Thread(inc, "r1-alpha");
        Thread b = new Thread(inc, "r1-beta");
        a.start(); b.start();
        a.join();  b.join();

        int expected = iterations * 2;
        String lost = count[0] < expected ? " ← LOST UPDATES" : " (lucky, no interleave this run)";
        System.out.println("R1 expected=" + expected + " actual=" + count[0] + lost);
        // RULE: non-atomic compound op + shared mutable state + no sync = race condition
    }

    // ─── R2: visibility / volatile ───────────────────────────────────────────
    static void r2_visibilityVolatile() throws Exception {
        // CONCEPT:
        //   CPU L1/L2 cache per core + store buffer → writes may NOT be immediately visible
        //   to other cores. Without volatile, each thread may read a stale cached copy.
        //
        //   volatile:
        //     write → flushes to main memory immediately (store barrier)
        //     read  → always reads from main memory    (load barrier)
        //
        // r2_stopFlag is declared 'static volatile boolean' at class level.
        // A local variable would NOT work — the worker thread captures the value at lambda
        // creation time and the JIT may hoist the read out of the loop entirely.

        r2_stopFlag = false; // reset for this run

        Thread runner = new Thread(() -> {
            long i = 0;
            while (!r2_stopFlag) { // volatile read — always fresh from main memory
                i++;
            }
            System.out.println("R2 runner stopped after " + i + " iterations");
        }, "r2-runner");

        runner.start();
        Thread.sleep(20);
        r2_stopFlag = true; // volatile write — immediately visible to runner

        runner.join(2000);
        if (runner.isAlive()) {
            runner.interrupt();
            System.out.println("R2 stuck in cache loop — volatile was NOT used!");
        } else {
            System.out.println("R2 thread stopped cleanly — volatile ensured visibility");
        }
        // RULE: volatile fixes VISIBILITY (stale cache), NOT race on compound ops
    }

    // ─── R3: happens-before ───────────────────────────────────────────────────
    static void r3_happensBefore() throws Exception {
        // CONCEPT: JMM happens-before (HB) rules:
        //   volatile write HB volatile read of the SAME variable
        //   → all writes done BEFORE the volatile write are visible AFTER the volatile read
        //
        //   r3_data = 42 (plain write) HB r3_ready = true (volatile write)
        //   r3_ready == true (volatile read) HB reading r3_data
        //   ∴ reader is guaranteed to see r3_data = 42

        r3_data  = 0;
        r3_ready = false;

        Thread writer = new Thread(() -> {
            r3_data  = 42;     // plain write — but happens-before the volatile write below
            r3_ready = true;   // volatile write — flushes everything to main memory
        }, "r3-writer");

        Thread reader = new Thread(() -> {
            while (!r3_ready) {         // volatile read — spin until writer publishes
                Thread.onSpinWait();    // CPU hint to avoid wasting power in tight spin
            }
            // Because volatile write HB volatile read, r3_data MUST be 42 here
            System.out.println("R3 reader sees r3_data = " + r3_data + " (must be 42)");
        }, "r3-reader");

        writer.start();
        reader.start();
        writer.join();
        reader.join();
        // RULE: volatile write HB volatile read; JMM ordering guarantee
    }

    // ─── R4: thread-unsafe ArrayList → CopyOnWriteArrayList ──────────────────
    static void r4_arrayListVsCOWAL() throws Exception {
        // CONCEPT: ArrayList is not thread-safe; concurrent add() can corrupt internal array

        // WRONG: ArrayList under concurrent writes
        List<Integer> unsafe = new ArrayList<>();
        int perThread = 500;

        Thread a1 = new Thread(() -> {
            for (int i = 0; i < perThread; i++) unsafe.add(i);
        }, "r4-wrong-a");
        Thread b1 = new Thread(() -> {
            for (int i = 0; i < perThread; i++) unsafe.add(i);
        }, "r4-wrong-b");
        a1.start(); b1.start(); a1.join(); b1.join();
        System.out.println("R4 WRONG ArrayList  size expected=" + (perThread * 2)
            + " actual=" + unsafe.size() + " (may differ or throw)");

        // RIGHT: CopyOnWriteArrayList — every mutation copies the underlying array
        List<Integer> safe = new CopyOnWriteArrayList<>();
        Thread a2 = new Thread(() -> {
            for (int i = 0; i < perThread; i++) safe.add(i);
        }, "r4-right-a");
        Thread b2 = new Thread(() -> {
            for (int i = 0; i < perThread; i++) safe.add(i);
        }, "r4-right-b");
        a2.start(); b2.start(); a2.join(); b2.join();
        System.out.println("R4 RIGHT  COWAL     size expected=" + (perThread * 2)
            + " actual=" + safe.size());
        // RULE: ArrayList/HashMap/HashSet not thread-safe; use concurrent equivalents
    }

    // ─── R5 helpers — must be static nested classes (local classes can't have static members) ──

    // WRONG: no volatile → JIT may reorder: allocate → publish ref → call constructor
    // Another thread reads non-null but sees an uninitialized object
    static class R5SingletonWrong {
        private static R5SingletonWrong instance; // NOT volatile — UNSAFE
        private final int value;
        private R5SingletonWrong() { value = 42; }
        static R5SingletonWrong get() {
            if (instance == null) {
                synchronized (R5SingletonWrong.class) {
                    if (instance == null) {
                        instance = new R5SingletonWrong(); // reorder risk without volatile
                    }
                }
            }
            return instance;
        }
        int value() { return value; }
    }

    // RIGHT: volatile prevents publish-before-init reorder
    static class R5SingletonRight {
        private static volatile R5SingletonRight instance; // volatile — SAFE
        private final int value;
        private R5SingletonRight() { value = 42; }
        static R5SingletonRight get() {
            if (instance == null) {
                synchronized (R5SingletonRight.class) {
                    if (instance == null) {
                        instance = new R5SingletonRight();
                    }
                }
            }
            return instance;
        }
        int value() { return value; }
    }

    // ─── R5: double-checked locking ───────────────────────────────────────────
    static void r5_doubleCheckedLocking() {
        // CONCEPT: JIT/CPU can reorder object creation into three visible steps:
        //   1. allocate memory for Foo
        //   2. publish reference (instance != null)  ← JIT may reorder BEFORE step 3
        //   3. call constructor (initialize fields)
        // A racing thread can see a non-null but UNINITIALIZED object!

        System.out.println("R5 WRONG: no volatile → JIT may publish ref before constructor runs"
            + " → another thread reads non-null but uninitialized object");
        System.out.println("R5 RIGHT: volatile instance → write visible only after ctor completes");
        System.out.println("R5 BEST : static holder idiom (class-load is atomic per JVM spec)");
        System.out.println("R5 wrong value (single-threaded, fine here): "
            + R5SingletonWrong.get().value()
            + "  right value: " + R5SingletonRight.get().value());
        // RULE: double-checked locking REQUIRES volatile; or use static holder idiom
    }

    // ─── R6: immutable = thread-safe ─────────────────────────────────────────
    static void r6_immutableThreadSafe() throws Exception {
        // CONCEPT: if data cannot change, no synchronization is needed

        record Point(int x, int y) {}  // Java 16+ record — all fields final, no setters

        Point p = new Point(3, 7);

        Thread a = new Thread(() ->
            System.out.println("R6 thread-a sees point: " + p), "r6-reader-a");
        Thread b = new Thread(() ->
            System.out.println("R6 thread-b sees point: " + p), "r6-reader-b");

        a.start(); b.start();
        a.join();  b.join();
        // RULE: final fields + no mutation = zero synchronization needed
    }

    // ─── R7: StringBuilder not thread-safe ───────────────────────────────────
    static void r7_stringBuilderVsBuffer() throws Exception {
        // CONCEPT: StringBuilder is unsynchronized; StringBuffer is synchronized

        int iterations = 200;
        String chunk   = "XX"; // 2 chars × 200 iterations × 2 threads = 800 chars expected

        // WRONG: two threads sharing a StringBuilder
        StringBuilder sb = new StringBuilder();
        try {
            Thread a1 = new Thread(() -> {
                for (int i = 0; i < iterations; i++) sb.append(chunk);
            }, "r7-sb-a");
            Thread b1 = new Thread(() -> {
                for (int i = 0; i < iterations; i++) sb.append(chunk);
            }, "r7-sb-b");
            a1.start(); b1.start(); a1.join(); b1.join();
            int expected = chunk.length() * iterations * 2;
            System.out.println("R7 WRONG StringBuilder length expected=" + expected
                + " actual=" + sb.length()
                + (sb.length() != expected ? " ← CORRUPTED (or got lucky)" : ""));
        } catch (Exception e) {
            System.out.println("R7 WRONG StringBuilder threw: " + e.getClass().getSimpleName());
        }

        // RIGHT: StringBuffer — every method is synchronized
        StringBuffer buf = new StringBuffer();
        Thread a2 = new Thread(() -> {
            for (int i = 0; i < iterations; i++) buf.append(chunk);
        }, "r7-buf-a");
        Thread b2 = new Thread(() -> {
            for (int i = 0; i < iterations; i++) buf.append(chunk);
        }, "r7-buf-b");
        a2.start(); b2.start(); a2.join(); b2.join();
        System.out.println("R7 RIGHT  StringBuffer  length=" + buf.length()
            + " (expected " + (chunk.length() * iterations * 2) + ")");
        // NOTE: better in practice → per-thread StringBuilder + merge at end
        // RULE: StringBuilder = single thread only; StringBuffer = synchronized
    }

    // ─── R8: static field race ────────────────────────────────────────────────
    static void r8_staticFieldRace() throws Exception {
        // CONCEPT: static fields are shared across ALL instances AND all threads — same race risk

        // WRONG: two threads racing on r8_staticCounter (static field at class level)
        r8_staticCounter = 0;
        int iterations   = 5_000;

        Thread a1 = new Thread(() -> {
            for (int i = 0; i < iterations; i++) r8_staticCounter++;
        }, "r8-wrong-a");
        Thread b1 = new Thread(() -> {
            for (int i = 0; i < iterations; i++) r8_staticCounter++;
        }, "r8-wrong-b");
        a1.start(); b1.start(); a1.join(); b1.join();
        System.out.println("R8 WRONG static int expected=" + (iterations * 2)
            + " actual=" + r8_staticCounter + " ← may have LOST UPDATES");

        // RIGHT: AtomicInteger for lock-free atomic increments
        AtomicInteger counter = new AtomicInteger(0);
        Thread a2 = new Thread(() -> {
            for (int i = 0; i < iterations; i++) counter.incrementAndGet();
        }, "r8-right-a");
        Thread b2 = new Thread(() -> {
            for (int i = 0; i < iterations; i++) counter.incrementAndGet();
        }, "r8-right-b");
        a2.start(); b2.start(); a2.join(); b2.join();
        System.out.println("R8 RIGHT  AtomicInteger expected=" + (iterations * 2)
            + " actual=" + counter.get());
        // RULE: static fields shared across ALL instances AND threads — same race as instance fields
    }

    // ─── R9: what IS and ISN'T atomic ────────────────────────────────────────
    static void r9_atomicityFacts() {
        // CONCEPT: the JMM defines which operations are guaranteed atomic

        // ATOMIC (single-step memory operation):
        int     a = 8;           // ✓ int   assignment
        Object  b = new Object();// ✓ reference assignment (write of reference address is atomic)
        boolean c = true;        // ✓ boolean assignment
        float   f = 3.14f;       // ✓ float assignment (≤32 bits)

        // NOT ATOMIC (multiple steps):
        //   a++   → GETFIELD a / IADD 1 / PUTFIELD a  = 3 operations
        //   a--   → same 3 ops
        //   a += 5 → same 3 ops
        a++; a--; a += 5; // use them to suppress unused-variable warning

        // SPECIAL CASE: long and double on 32-bit JVMs
        //   64-bit value written as two 32-bit halves → WORD TEARING possible
        //   Another thread can read the HIGH 32 bits from one write
        //   and the LOW  32 bits from a different write = garbage value!
        long   lo = 0L;   // potentially non-atomic on 32-bit JVM without volatile
        double dd = 0.0;  // same risk
        lo += 1; dd += 1.0; // use them

        System.out.println("R9 atomic    : int/boolean/float/ref assignment — " + a + " " + b + " " + c + " " + f);
        System.out.println("R9 NOT atomic: a++ a-- a+=n — read+modify+write = 3 ops");
        System.out.println("R9 SPECIAL   : long/double on 32-bit JVM = 2×32-bit writes = word tearing");
        System.out.println("R9 FIX       : volatile long/double  OR  AtomicLong/AtomicInteger");
        System.out.println("R9 long used : " + lo + "  double used: " + dd);
        // RULE: only single-field reads/writes of ≤32-bit primitives and references are atomic by default
    }

    // ─── R10: race vs visibility side-by-side ────────────────────────────────
    static void r10_raceVsVisibility() {
        // CONCEPT: two different problems — different causes, different fixes

        System.out.println("R10 ─── RACE CONDITION ──────────────────────────────────────");
        System.out.println("  Cause    : concurrent modification of shared mutable state");
        System.out.println("  Mechanism: T1 reads counter=0, T2 reads counter=0,");
        System.out.println("             T1 writes 1, T2 writes 1 → counter=1 not 2 (lost update)");
        System.out.println("  Fix      : synchronized / Lock / AtomicInteger");

        System.out.println("R10 ─── VISIBILITY (stale cache) ────────────────────────────");
        System.out.println("  Cause    : each CPU core has its own L1/L2 cache + write buffer");
        System.out.println("             writes may sit in the buffer/cache before reaching main memory");
        System.out.println("  Hardware diagram:");
        System.out.println("    CPU1_write → store_buffer → L1 → main_memory [delayed]");
        System.out.println("    CPU2_read  ← L1 cache (stale copy)");
        System.out.println("  Fix      : volatile (forces flush on write, bypass on read)");

        System.out.println("R10 ─── SUMMARY ─────────────────────────────────────────────");
        System.out.println("  synchronized fixes BOTH  (mutual exclusion + memory barrier)");
        System.out.println("  volatile    fixes VISIBILITY ONLY (no mutual exclusion)");
        // RULE: race = concurrent modification problem; visibility = stale cache problem;
        //       different causes, different fixes
    }

    // ─── R11: thread interference step-by-step ───────────────────────────────
    static void r11_threadInterference() throws Exception {
        // CONCEPT: exact interleaving that causes a lost update:
        //
        //   T1: LOAD  counter → reg1 = 0
        //   T2: LOAD  counter → reg2 = 0   ← T1 hasn't stored yet
        //   T1: ADD   reg1 = 1
        //   T2: ADD   reg2 = 1
        //   T1: STORE counter = 1
        //   T2: STORE counter = 1           ← overwrites T1's write → count=1 not 2
        //
        // This is why a single "counter++" in Java is NOT atomic.

        int[] counter = {0};
        int   iters   = 10_000;

        Thread t1 = new Thread(() -> {
            for (int i = 0; i < iters; i++) counter[0]++;
        }, "r11-t1");
        Thread t2 = new Thread(() -> {
            for (int i = 0; i < iters; i++) counter[0]++;
        }, "r11-t2");

        t1.start(); t2.start();
        t1.join();  t2.join();

        System.out.println("R11 interference demo: expected=" + (iters * 2)
            + " actual=" + counter[0]
            + (counter[0] < iters * 2 ? " ← LOST UPDATES from interleaved LOAD/STORE" : ""));
        // RULE: interference = interleaved LOAD/STORE of non-atomic ops on shared mutable state
    }

    // =========================================================================
    // ═══ MAIN ═══
    // =========================================================================

    public static void main(String[] args) throws Exception {

        System.out.println("\n═══ T — THREAD BASICS ═══");
        t1_extendThread();
        t2_implementRunnable();
        t3_lambdaRunnable();
        t4_runVsStart();
        t5_cantRestartThread();
        t6_sleepJoinIsAlive();
        t7_cooperativeInterrupt();
        t8_yieldHint();
        t9_priority();
        t10_daemonThread();
        t11_lifecycleStates();
        t12_nameIdCurrentThread();
        t13_threadGroups();
        t14_uncaughtExceptionHandler();
        t15_threadFactory();
        t16_independentStack();
        t17_sleepVsWait();
        t18_interruptedVsIsInterrupted();
        t19_callableFutureTask();

        System.out.println("\n═══ R — RACE CONDITION & THREAD SAFETY ═══");
        r1_unsynchronizedCounterRace();
        r2_visibilityVolatile();
        r3_happensBefore();
        r4_arrayListVsCOWAL();
        r5_doubleCheckedLocking();
        r6_immutableThreadSafe();
        r7_stringBuilderVsBuffer();
        r8_staticFieldRace();
        r9_atomicityFacts();
        r10_raceVsVisibility();
        r11_threadInterference();
    }
}
