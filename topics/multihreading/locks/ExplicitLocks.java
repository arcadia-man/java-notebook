package topics.multihreading.locks;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * ExplicitLocks.java — Comprehensive walkthrough of Java explicit lock primitives.
 *
 * Covers: ReentrantLock, ReadWriteLock, StampedLock, Semaphore,
 *         CountDownLatch, CyclicBarrier, Exchanger, Phaser,
 *         ScheduledExecutorService, ExecutorService lifecycle, rejection policies.
 *
 * Teaching pattern per scenario:
 *   CONCEPT  — what the primitive does
 *   WRONG    — the dangerous anti-pattern
 *   RIGHT    — the correct approach
 *   RULE     — one-line takeaway
 */
public class ExplicitLocks {

    // ─────────────────────────────────────────────────────────────────────────
    // L1: ReentrantLock basics
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: ReentrantLock is an explicit, reentrant mutex — same semantics as
    //          synchronized but with more control over lock acquisition.
    //
    // WRONG:
    //   lock.lock();
    //   doWork();       // throws!
    //   lock.unlock();  // NEVER reached → lock held forever → deadlock
    //
    // RIGHT:
    //   lock.lock();
    //   try { doWork(); } finally { lock.unlock(); }
    //
    // RULE: ALWAYS unlock in finally; otherwise exception = permanent deadlock.

    static void l1_reentrantLockBasics() throws InterruptedException {
        System.out.println("\n--- L1: ReentrantLock basics ---");

        final ReentrantLock lock = new ReentrantLock();
        final int[] counter = {0};

        Runnable increment = () -> {
            for (int i = 0; i < 10_000; i++) {
                lock.lock();
                try {
                    counter[0]++;
                } finally {
                    lock.unlock();
                }
            }
        };

        Thread t1 = new Thread(increment, "L1-T1");
        Thread t2 = new Thread(increment, "L1-T2");
        t1.start();
        t2.start();
        t1.join();
        t2.join();

        System.out.println("L1 counter (expected 20000) = " + counter[0]);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L2: tryLock(timeout) — bank account
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: tryLock(timeout) returns false instead of blocking forever when
    //          the lock cannot be acquired within the given window.
    //
    // WRONG:  lock.lock() — blocks indefinitely, no escape if holder is stuck.
    // RIGHT:  lock.tryLock(1000, MILLISECONDS) — returns false on timeout.
    //
    // RULE: tryLock(timeout) = non-blocking alternative; use when "skip and retry"
    //       is better than blocking forever.

    static class BankAccount {
        private long balance;
        private final ReentrantLock lock = new ReentrantLock();

        BankAccount(long initialBalance) {
            this.balance = initialBalance;
        }

        boolean withdraw(long amount) throws InterruptedException {
            if (lock.tryLock(1000, TimeUnit.MILLISECONDS)) {
                try {
                    if (balance >= amount) {
                        // simulate slow DB call handled by whoever holds lock
                        Thread.sleep(50);
                        balance -= amount;
                        System.out.println(Thread.currentThread().getName()
                                + " withdrew " + amount + ", balance=" + balance);
                        return true;
                    }
                    return false;
                } finally {
                    lock.unlock();
                }
            } else {
                System.out.println(Thread.currentThread().getName()
                        + " gave up waiting for lock");
                return false;
            }
        }

        ReentrantLock getLock() { return lock; }
    }

    static void l2_tryLockTimeout() throws InterruptedException {
        System.out.println("\n--- L2: tryLock(timeout) ---");

        BankAccount account = new BankAccount(1000);
        ReentrantLock internalLock = account.getLock();

        // t1 grabs the lock manually and holds it for 2000ms (simulates slow DB call)
        Thread t1 = new Thread(() -> {
            internalLock.lock();
            try {
                System.out.println("L2-T1 acquired lock, sleeping 2000ms...");
                Thread.sleep(2000);
                System.out.println("L2-T1 releasing lock");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                internalLock.unlock();
            }
        }, "L2-T1");

        // t2 tries tryLock(1000ms) — will time out while t1 holds for 2000ms
        Thread t2 = new Thread(() -> {
            try {
                Thread.sleep(100); // give t1 a moment to acquire first
                account.withdraw(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "L2-T2");

        t1.start();
        t2.start();
        t1.join();
        t2.join();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L3: lockInterruptibly()
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: lockInterruptibly() lets a waiting thread be unblocked via
    //          interrupt(), unlike synchronized which ignores interrupts.
    //
    // WRONG:
    //   synchronized(obj) { ... }
    //   // If thread is blocked waiting for the monitor and we call interrupt(),
    //   // the thread does NOT unblock — it stays blocked until the lock is released.
    //
    // RIGHT:
    //   lock.lockInterruptibly();
    //   // If blocked waiting and interrupt() is called → InterruptedException thrown.
    //
    // RULE: lockInterruptibly() = can escape lock-wait on interrupt; synchronized cannot.

    static void l3_lockInterruptibly() throws InterruptedException {
        System.out.println("\n--- L3: lockInterruptibly() ---");

        ReentrantLock lock = new ReentrantLock();

        // Holder acquires the lock and holds it for 3 seconds
        Thread holder = new Thread(() -> {
            lock.lock();
            try {
                System.out.println("L3-Holder: lock acquired, holding for 3s...");
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                lock.unlock();
                System.out.println("L3-Holder: lock released");
            }
        }, "L3-Holder");

        // Waiter tries lockInterruptibly() — will be interrupted before holder releases
        Thread waiter = new Thread(() -> {
            try {
                System.out.println("L3-Waiter: trying lockInterruptibly...");
                lock.lockInterruptibly();
                try {
                    System.out.println("L3-Waiter: acquired lock (should not reach here)");
                } finally {
                    lock.unlock();
                }
            } catch (InterruptedException e) {
                System.out.println("L3-Waiter: interrupted while waiting for lock — exiting cleanly");
            }
        }, "L3-Waiter");

        holder.start();
        Thread.sleep(200); // ensure holder gets the lock first
        waiter.start();
        Thread.sleep(500); // let waiter block on lockInterruptibly()

        System.out.println("L3-Main: interrupting waiter...");
        waiter.interrupt();

        waiter.join();
        holder.interrupt(); // clean up holder
        holder.join();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L4: fair vs unfair ReentrantLock
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: Unfair (default) allows barging — a new thread can steal the lock
    //          even if others are waiting. Fair (true) uses FIFO ordering.
    //
    // WRONG (for starvation-sensitive code): new ReentrantLock() — default unfair;
    //       some threads may wait indefinitely if lock is always contended.
    // RIGHT (when starvation matters):       new ReentrantLock(true) — FIFO order.
    //
    // RULE: unfair (default) = faster; fair = prevents starvation;
    //       use fair when starvation is a real risk.

    static void l4_fairVsUnfair() throws InterruptedException {
        System.out.println("\n--- L4: fair vs unfair ReentrantLock ---");

        runLockFairnessDemo("UNFAIR", new ReentrantLock(false));
        runLockFairnessDemo("FAIR  ", new ReentrantLock(true));
    }

    private static void runLockFairnessDemo(String label, ReentrantLock lock)
            throws InterruptedException {
        List<String> order = Collections.synchronizedList(new ArrayList<>());
        Thread[] threads = new Thread[5];

        for (int i = 0; i < 5; i++) {
            final int id = i;
            threads[i] = new Thread(() -> {
                for (int round = 0; round < 3; round++) {
                    lock.lock();
                    try {
                        order.add("T" + id);
                        // tiny yield to let others queue up
                        Thread.yield();
                    } finally {
                        lock.unlock();
                    }
                }
            }, "L4-" + label.trim() + "-T" + i);
        }

        for (Thread t : threads) t.start();
        for (Thread t : threads) t.join();

        System.out.println("L4 [" + label + "] acquisition order: " + order);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L5: Condition await/signal — producer-consumer
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: Condition objects (from lock.newCondition()) allow precise wait/signal
    //          on sub-conditions protected by the same lock.
    //
    // WRONG:  wait()/notifyAll() on synchronized — wakes ALL waiting threads;
    //         producers are woken even when only consumers should run.
    // RIGHT:  notFull.await() / notFull.signal() — wake only producers or only consumers.
    //
    // RULE: Condition replaces wait/notify; precise signaling (signal only producers
    //       or only consumers).

    static class BoundedBuffer {
        private final Queue<Integer> queue;
        private final int capacity;
        private final ReentrantLock lock = new ReentrantLock();
        private final Condition notFull  = lock.newCondition();
        private final Condition notEmpty = lock.newCondition();

        BoundedBuffer(int capacity) {
            this.capacity = capacity;
            this.queue    = new LinkedList<>();
        }

        void put(int item) throws InterruptedException {
            lock.lock();
            try {
                while (queue.size() == capacity) {
                    System.out.println(Thread.currentThread().getName()
                            + " buffer full — await notFull");
                    notFull.await();
                }
                queue.add(item);
                System.out.println(Thread.currentThread().getName()
                        + " put " + item + " | size=" + queue.size());
                notEmpty.signal();
            } finally {
                lock.unlock();
            }
        }

        int take() throws InterruptedException {
            lock.lock();
            try {
                while (queue.isEmpty()) {
                    System.out.println(Thread.currentThread().getName()
                            + " buffer empty — await notEmpty");
                    notEmpty.await();
                }
                int item = queue.poll();
                System.out.println(Thread.currentThread().getName()
                        + " took " + item + " | size=" + queue.size());
                notFull.signal();
                return item;
            } finally {
                lock.unlock();
            }
        }
    }

    static void l5_conditionAwaitSignal() throws InterruptedException {
        System.out.println("\n--- L5: Condition await/signal (producer-consumer) ---");

        BoundedBuffer buffer = new BoundedBuffer(3);
        int totalItems = 8;
        CountDownLatch producerDone = new CountDownLatch(totalItems);
        CountDownLatch consumerDone = new CountDownLatch(totalItems);

        // 2 producers, each putting 4 items
        Thread p1 = new Thread(() -> {
            try {
                for (int i = 1; i <= 4; i++) {
                    buffer.put(i);
                    producerDone.countDown();
                    Thread.sleep(50);
                }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "L5-Producer1");

        Thread p2 = new Thread(() -> {
            try {
                for (int i = 5; i <= 8; i++) {
                    buffer.put(i);
                    producerDone.countDown();
                    Thread.sleep(60);
                }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "L5-Producer2");

        // 2 consumers, each consuming 4 items
        Thread c1 = new Thread(() -> {
            try {
                for (int i = 0; i < 4; i++) {
                    buffer.take();
                    consumerDone.countDown();
                    Thread.sleep(80);
                }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "L5-Consumer1");

        Thread c2 = new Thread(() -> {
            try {
                for (int i = 0; i < 4; i++) {
                    buffer.take();
                    consumerDone.countDown();
                    Thread.sleep(90);
                }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "L5-Consumer2");

        p1.start(); p2.start(); c1.start(); c2.start();
        p1.join(); p2.join(); c1.join(); c2.join();

        System.out.println("L5 done — all " + totalItems + " items exchanged");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L6: multiple Conditions on one lock — precise wakeup
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: Multiple Condition objects on one lock allow targeted signaling —
    //          wake only the threads waiting on a specific condition.
    //
    // WRONG:  wait()/notifyAll() — wakes ALL threads waiting on ANY condition of
    //         the object; producers are needlessly woken when buffer is still full.
    // RIGHT:  notFull.signalAll()  — wakes only producers waiting for space.
    //         notEmpty.signalAll() — wakes only consumers waiting for items.
    //
    // RULE: multiple Conditions = precise wakeup targeting;
    //       eliminates wasted wakeups from notifyAll.

    static void l6_multipleConditions() throws InterruptedException {
        System.out.println("\n--- L6: multiple Conditions — precise wakeup ---");

        // Reuse BoundedBuffer (already uses two Conditions: notFull + notEmpty)
        BoundedBuffer buf = new BoundedBuffer(2);

        Thread producer = new Thread(() -> {
            try {
                for (int i = 1; i <= 5; i++) {
                    buf.put(i);
                    Thread.sleep(30);
                }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "L6-Producer");

        Thread consumer = new Thread(() -> {
            try {
                for (int i = 0; i < 5; i++) {
                    buf.take();
                    Thread.sleep(70); // consume slower than produce → shows notFull signal
                }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "L6-Consumer");

        producer.start(); consumer.start();
        producer.join();  consumer.join();

        System.out.println("L6 done — notFull.signal() woke only producer; " +
                "notEmpty.signal() woke only consumer");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L7: ReadWriteLock — multiple readers, single writer
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: ReentrantReadWriteLock allows many concurrent readers OR one
    //          exclusive writer — never both simultaneously.
    //
    // WRONG:  synchronized on every read — serialises readers unnecessarily.
    // RIGHT:  readLock() for reads (concurrent), writeLock() for mutations (exclusive).
    //
    // RULE: ReadWriteLock = multiple concurrent readers OR one exclusive writer;
    //       great for read-heavy workloads.

    static void l7_readWriteLock() throws InterruptedException {
        System.out.println("\n--- L7: ReadWriteLock ---");

        ReadWriteLock rwLock = new ReentrantReadWriteLock();
        Map<String, String> sharedMap = new HashMap<>();
        sharedMap.put("key", "initial");

        Runnable reader = () -> {
            rwLock.readLock().lock();
            try {
                long ts = System.currentTimeMillis() % 100_000;
                System.out.println(Thread.currentThread().getName()
                        + " reading @ " + ts + "ms: " + sharedMap.get("key"));
                Thread.sleep(200); // simulate read time; concurrent readers overlap here
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                rwLock.readLock().unlock();
            }
        };

        Thread writer = new Thread(() -> {
            rwLock.writeLock().lock();
            try {
                long ts = System.currentTimeMillis() % 100_000;
                System.out.println(Thread.currentThread().getName()
                        + " WRITING @ " + ts + "ms (exclusive)");
                sharedMap.put("key", "updated");
                Thread.sleep(150);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                rwLock.writeLock().unlock();
            }
        }, "L7-Writer");

        Thread r1 = new Thread(reader, "L7-Reader1");
        Thread r2 = new Thread(reader, "L7-Reader2");
        Thread r3 = new Thread(reader, "L7-Reader3");

        // Start 3 readers concurrently — they should overlap
        r1.start(); r2.start(); r3.start();
        Thread.sleep(100); // readers are mid-sleep when writer starts
        writer.start();

        r1.join(); r2.join(); r3.join(); writer.join();
        System.out.println("L7 done — observe readers ran concurrently; writer was exclusive");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L8: StampedLock optimistic read
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: StampedLock.tryOptimisticRead() reads WITHOUT acquiring any lock.
    //          validate(stamp) checks whether a writer snuck in; if so, fall back
    //          to a real readLock().
    //
    // WRONG:  always take readLock() even when writes are rare — unnecessary overhead.
    // RIGHT:  optimistic path → validate → fallback to readLock only if needed.
    //
    // RULE: optimistic read = zero lock overhead when no concurrent write;
    //       validate() detects if writer snuck in.

    static class Point {
        volatile double x, y;

        Point(double x, double y) { this.x = x; this.y = y; }
    }

    static void l8_stampedLockOptimisticRead() throws InterruptedException {
        System.out.println("\n--- L8: StampedLock optimistic read ---");

        StampedLock lock  = new StampedLock();
        Point       point = new Point(1.0, 2.0);
        AtomicInteger optimisticHits = new AtomicInteger(0);
        AtomicInteger fallbackHits   = new AtomicInteger(0);

        Thread writer = new Thread(() -> {
            for (int i = 0; i < 5; i++) {
                long stamp = lock.writeLock();
                try {
                    point.x += 1.0;
                    point.y += 1.0;
                    System.out.println("L8-Writer updated point to ("
                            + point.x + ", " + point.y + ")");
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    lock.unlockWrite(stamp);
                }
                try { Thread.sleep(200); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "L8-Writer");

        Thread reader = new Thread(() -> {
            for (int i = 0; i < 15; i++) {
                long stamp = lock.tryOptimisticRead();
                double x = point.x;
                double y = point.y;
                if (!lock.validate(stamp)) {
                    // writer modified data — fall back to full read lock
                    stamp = lock.readLock();
                    try {
                        x = point.x;
                        y = point.y;
                    } finally {
                        lock.unlockRead(stamp);
                    }
                    System.out.println("L8-Reader fell back to read lock → ("
                            + x + ", " + y + ")");
                    fallbackHits.incrementAndGet();
                } else {
                    System.out.println("L8-Reader optimistic read succeeded → ("
                            + x + ", " + y + ")");
                    optimisticHits.incrementAndGet();
                }
                try { Thread.sleep(80); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "L8-Reader");

        writer.start(); reader.start();
        writer.join();  reader.join();

        System.out.println("L8 summary — optimistic: " + optimisticHits
                + ", fallback: " + fallbackHits);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L9: ReadWriteLock upgrade trap — deadlock
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: ReentrantReadWriteLock does NOT support lock upgrade (read → write).
    //          Trying to acquire a write lock while holding a read lock = deadlock,
    //          because the write lock waits for ALL read locks to be released
    //          (including your own).
    //
    // WRONG (would deadlock — shown as comment only):
    //   rwLock.readLock().lock();
    //   // ... decide we need to write ...
    //   rwLock.writeLock().lock(); // DEADLOCK — holding read, waiting for write
    //   rwLock.readLock().unlock();
    //   rwLock.writeLock().unlock();
    //
    // RIGHT: release read lock first, then acquire write lock (re-check condition).
    //   rwLock.readLock().lock();
    //   try { /* read */ } finally { rwLock.readLock().unlock(); }
    //   // re-evaluate if write still needed
    //   rwLock.writeLock().lock();
    //   try { /* write */ } finally { rwLock.writeLock().unlock(); }
    //
    // RULE: ReadWriteLock does NOT support lock upgrade;
    //       release read first, then acquire write.

    static void l9_readWriteLockUpgradeTrap() throws InterruptedException {
        System.out.println("\n--- L9: ReadWriteLock upgrade trap ---");

        ReadWriteLock rwLock = new ReentrantReadWriteLock();
        Map<String, Integer> map = new HashMap<>();
        map.put("counter", 0);

        // Demonstrate the CORRECT pattern (avoid the deadlock)
        System.out.println("L9 WRONG pattern (would deadlock — NOT executed):");
        System.out.println("  rwLock.readLock().lock();");
        System.out.println("  // ... decide write needed ...");
        System.out.println("  rwLock.writeLock().lock(); // <-- DEADLOCK here");

        System.out.println("L9 RIGHT pattern (release read, then acquire write):");

        // Step 1: read under read lock
        int currentValue;
        rwLock.readLock().lock();
        try {
            currentValue = map.get("counter");
            System.out.println("L9 read value = " + currentValue);
        } finally {
            rwLock.readLock().unlock(); // MUST release before acquiring write lock
        }

        // Step 2: re-check and write under write lock
        rwLock.writeLock().lock();
        try {
            // Re-read inside write lock (value may have changed between read and write)
            int latestValue = map.get("counter");
            if (latestValue == currentValue) { // condition still holds
                map.put("counter", latestValue + 1);
                System.out.println("L9 wrote new value = " + map.get("counter"));
            } else {
                System.out.println("L9 value changed between read and write — skipping");
            }
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L10: Semaphore as connection pool
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: Semaphore(N) allows at most N threads to be in the critical section
    //          simultaneously. acquire() blocks if all N permits are taken.
    //
    // WRONG:  no limiting → all 6 threads hammer DB simultaneously.
    // RIGHT:  Semaphore(3) caps concurrent DB connections at 3.
    //
    // RULE: Semaphore controls number of concurrent accessors;
    //       great for rate limiting and resource pools.

    static void l10_semaphoreConnectionPool() throws InterruptedException {
        System.out.println("\n--- L10: Semaphore as connection pool (max 3 connections) ---");

        Semaphore         sem         = new Semaphore(3);
        AtomicInteger     activeCount = new AtomicInteger(0);
        CountDownLatch    done        = new CountDownLatch(6);
        Thread[]          threads     = new Thread[6];

        for (int i = 0; i < 6; i++) {
            final int id = i;
            threads[i] = new Thread(() -> {
                try {
                    sem.acquire();
                    int active = activeCount.incrementAndGet();
                    System.out.println(Thread.currentThread().getName()
                            + " acquired connection | active=" + active
                            + (active > 3 ? " *** OVER LIMIT! ***" : ""));
                    Thread.sleep(200); // simulate DB work
                    System.out.println(Thread.currentThread().getName()
                            + " released connection");
                    activeCount.decrementAndGet();
                    sem.release();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            }, "L10-DBThread-" + id);
        }

        for (Thread t : threads) t.start();
        done.await();
        System.out.println("L10 done — at most 3 threads were active concurrently");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L11: Semaphore as binary mutex
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: Semaphore(1) = binary semaphore. Unlike ReentrantLock, ANY thread
    //          can call release() — not just the one that acquired.
    //
    // WRONG (with ReentrantLock): Thread B tries to unlock a lock it doesn't own
    //       → IllegalMonitorStateException.
    // RIGHT (with Semaphore): Thread A acquires, Thread B releases — works fine.
    //
    // RULE: binary Semaphore = lock that can be released by DIFFERENT thread;
    //       useful for inter-thread signaling.

    static void l11_semaphoreBinaryMutex() throws InterruptedException {
        System.out.println("\n--- L11: Semaphore as binary mutex (cross-thread release) ---");

        Semaphore mutex = new Semaphore(1);

        Thread threadA = new Thread(() -> {
            try {
                mutex.acquire();
                System.out.println("L11-ThreadA: acquired semaphore (permit taken)");
                Thread.sleep(300);
                System.out.println("L11-ThreadA: done work, NOT releasing (threadB will release)");
                // intentionally NOT releasing — ThreadB will release it
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "L11-ThreadA");

        Thread threadB = new Thread(() -> {
            try {
                Thread.sleep(500); // wait until ThreadA has acquired
                System.out.println("L11-ThreadB: releasing semaphore on behalf of ThreadA");
                mutex.release(); // cross-thread release — perfectly valid for Semaphore
                System.out.println("L11-ThreadB: release succeeded (permits now = "
                        + mutex.availablePermits() + ")");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "L11-ThreadB");

        threadA.start();
        threadB.start();
        threadA.join();
        threadB.join();

        System.out.println("L11 note: with ReentrantLock, threadB calling unlock() " +
                "would throw IllegalMonitorStateException");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L12: CountDownLatch — wait for N tasks
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: CountDownLatch(N) — main thread blocks on await() until N threads
    //          each call countDown(). Count can never go back up (one-shot).
    //
    // WRONG:  join each thread sequentially — forces sequential wait, doesn't
    //         leverage parallelism.
    // RIGHT:  CountDownLatch → main awaits once; all workers run in parallel.
    //
    // RULE: CountDownLatch = one-shot; count goes to zero and stays;
    //       main waits for N parallel tasks.

    static void l12_countDownLatch() throws InterruptedException {
        System.out.println("\n--- L12: CountDownLatch ---");

        CountDownLatch latch   = new CountDownLatch(5);
        Random         rand    = new Random(42);
        Thread[]       workers = new Thread[5];

        for (int i = 0; i < 5; i++) {
            final int id      = i;
            final long sleepMs = 100 + rand.nextInt(400); // 100–500ms
            workers[i] = new Thread(() -> {
                try {
                    Thread.sleep(sleepMs);
                    System.out.println("L12-Worker" + id + " done after " + sleepMs + "ms");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            }, "L12-Worker" + i);
        }

        for (Thread w : workers) w.start();

        System.out.println("L12-Main: waiting for all workers...");
        latch.await();
        System.out.println("L12-Main: all workers finished — latch count = " + latch.getCount());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L13: CyclicBarrier — N threads meet at barrier
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: CyclicBarrier(N, action) — all N threads block at barrier.await()
    //          until the last one arrives; then the barrier action runs and all
    //          are released. Reusable (unlike CountDownLatch).
    //
    // WRONG:  CountDownLatch — one-shot; cannot be reset for next phase.
    // RIGHT:  CyclicBarrier — reset() or naturally reusable across phases.
    //
    // RULE: CyclicBarrier = N threads wait for each other; reusable
    //       (unlike CountDownLatch); barrier action runs when all arrive.

    static void l13_cyclicBarrier() throws InterruptedException, BrokenBarrierException {
        System.out.println("\n--- L13: CyclicBarrier ---");

        int           parties = 4;
        CyclicBarrier barrier = new CyclicBarrier(parties,
                () -> System.out.println(">>> barrier reached — all " + parties + " ready <<<"));

        int[]    partialResults = new int[parties];
        Thread[] threads        = new Thread[parties];

        for (int i = 0; i < parties; i++) {
            final int id      = i;
            final long sleepMs = 100L * (id + 1); // 100, 200, 300, 400ms
            threads[i] = new Thread(() -> {
                try {
                    // Each thread computes a partial result
                    Thread.sleep(sleepMs);
                    partialResults[id] = id * 10 + 1;
                    System.out.println(Thread.currentThread().getName()
                            + " computed partial=" + partialResults[id]
                            + " — waiting at barrier");
                    barrier.await(); // waits until all 4 arrive

                    // After barrier: can safely read all partial results
                    int sum = 0;
                    for (int v : partialResults) sum += v;
                    System.out.println(Thread.currentThread().getName()
                            + " post-barrier sum=" + sum);
                } catch (InterruptedException | BrokenBarrierException e) {
                    Thread.currentThread().interrupt();
                }
            }, "L13-T" + i);
        }

        for (Thread t : threads) t.start();
        for (Thread t : threads) t.join();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L14: Exchanger — two threads swap data
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: Exchanger<T> lets exactly 2 threads swap objects atomically at a
    //          synchronization point. Both block until the other is ready.
    //
    // RULE: Exchanger = exactly 2 threads swap objects at sync point;
    //       useful for pipeline handoff / double-buffering.

    static void l14_exchanger() throws InterruptedException {
        System.out.println("\n--- L14: Exchanger ---");

        Exchanger<String> exchanger = new Exchanger<>();

        Thread threadA = new Thread(() -> {
            try {
                String payload = "data-from-A";
                System.out.println("L14-ThreadA: prepared '" + payload + "', exchanging...");
                String received = exchanger.exchange(payload);
                System.out.println("L14-ThreadA: received '" + received + "'");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "L14-ThreadA");

        Thread threadB = new Thread(() -> {
            try {
                Thread.sleep(100); // slight delay to show blocking
                String payload = "data-from-B";
                System.out.println("L14-ThreadB: prepared '" + payload + "', exchanging...");
                String received = exchanger.exchange(payload);
                System.out.println("L14-ThreadB: received '" + received + "'");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "L14-ThreadB");

        threadA.start(); threadB.start();
        threadA.join();  threadB.join();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L15: Phaser — multi-phase barrier
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: Phaser is a flexible multi-phase barrier. Parties can dynamically
    //          register/deregister. arriveAndAwaitAdvance() = wait for this phase;
    //          arriveAndDeregister() = arrive and leave the phaser.
    //
    // WRONG:  multiple CyclicBarriers — no built-in dynamic party management.
    // RIGHT:  Phaser — parties can drop out mid-way; phaser adjusts automatically.
    //
    // RULE: Phaser = multi-phase barrier + dynamic party registration;
    //       more flexible than CyclicBarrier.

    static void l15_phaser() throws InterruptedException {
        System.out.println("\n--- L15: Phaser ---");

        Phaser   phaser  = new Phaser(3); // 3 parties initially
        Thread[] threads = new Thread[3];

        for (int i = 0; i < 3; i++) {
            final int id = i;
            threads[i] = new Thread(() -> {
                // ── Phase 0 ──
                System.out.println(Thread.currentThread().getName()
                        + " phase-0 work...");
                try { Thread.sleep(50L * (id + 1)); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                System.out.println(Thread.currentThread().getName()
                        + " done phase-0, advancing...");
                phaser.arriveAndAwaitAdvance(); // wait for all 3

                // ── Phase 1 ──
                System.out.println(Thread.currentThread().getName()
                        + " phase-1 work...");
                try { Thread.sleep(40L * (id + 1)); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                System.out.println(Thread.currentThread().getName()
                        + " done phase-1, advancing...");
                phaser.arriveAndAwaitAdvance(); // wait for all 3

                // ── Phase 2 — Thread 2 deregisters early ──
                if (id == 2) {
                    System.out.println(Thread.currentThread().getName()
                            + " deregistering before phase-2 (arriveAndDeregister)");
                    phaser.arriveAndDeregister(); // drops from 3 → 2 parties
                    return;
                }

                System.out.println(Thread.currentThread().getName()
                        + " phase-2 work (only 2 parties now)...");
                try { Thread.sleep(60); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                System.out.println(Thread.currentThread().getName()
                        + " done phase-2");
                phaser.arriveAndAwaitAdvance(); // only 2 parties now
            }, "L15-T" + i);
        }

        for (Thread t : threads) t.start();
        for (Thread t : threads) t.join();

        System.out.println("L15 done — phaser terminated: " + phaser.isTerminated());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L16: StampedLock not reentrant — deadlock trap
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: StampedLock is NOT reentrant. If the same thread calls writeLock()
    //          twice, the second call blocks waiting for the first to be released
    //          — but the first is held by the SAME thread → deadlock.
    //
    // WRONG (would deadlock — shown as comment only):
    //   StampedLock lock = new StampedLock();
    //   long stamp1 = lock.writeLock();          // acquired
    //   long stamp2 = lock.writeLock();          // DEADLOCKS — same thread, not reentrant
    //   lock.unlockWrite(stamp2);
    //   lock.unlockWrite(stamp1);
    //
    // RIGHT: use ReentrantLock (or ReentrantReadWriteLock) when reentrancy needed.
    //   ReentrantLock lock = new ReentrantLock();
    //   lock.lock();       // acquired, hold-count = 1
    //   lock.lock();       // re-entered,  hold-count = 2
    //   lock.unlock();     // hold-count = 1
    //   lock.unlock();     // released
    //
    // RULE: StampedLock is NOT reentrant; ReentrantLock is;
    //       calling twice from same thread = deadlock with StampedLock.

    static void l16_stampedLockNotReentrant() throws InterruptedException {
        System.out.println("\n--- L16: StampedLock not reentrant ---");

        System.out.println("L16 WRONG pattern (would deadlock — NOT executed):");
        System.out.println("  StampedLock lock = new StampedLock();");
        System.out.println("  long stamp1 = lock.writeLock();   // OK");
        System.out.println("  long stamp2 = lock.writeLock();   // DEADLOCK — not reentrant");

        System.out.println("L16 RIGHT pattern — ReentrantLock handles reentrancy:");

        ReentrantLock reentrantLock = new ReentrantLock();
        reentrantLock.lock(); // first acquisition, hold-count = 1
        System.out.println("L16 ReentrantLock: first lock() hold-count = "
                + reentrantLock.getHoldCount());
        reentrantLock.lock(); // re-entrant, hold-count = 2
        System.out.println("L16 ReentrantLock: second lock() hold-count = "
                + reentrantLock.getHoldCount());
        reentrantLock.unlock(); // hold-count = 1
        reentrantLock.unlock(); // hold-count = 0, released

        System.out.println("L16 ReentrantLock: after two unlock() calls, hold-count = "
                + reentrantLock.getHoldCount() + " — no deadlock");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L17: ScheduledExecutorService — scheduleAtFixedRate vs scheduleWithFixedDelay
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT:
    //   scheduleAtFixedRate(task, init, period, unit):
    //     Fires at clock-based intervals. If task overruns the period, the NEXT
    //     fire is delayed (doesn't stack up / overlap for single-threaded scheduler).
    //   scheduleWithFixedDelay(task, init, delay, unit):
    //     Fires `delay` ms AFTER the previous execution completes; effective period =
    //     task-duration + delay.
    //
    // WRONG:  scheduleAtFixedRate with slow tasks without understanding backlog behaviour.
    // RIGHT:  use WithFixedDelay when you want stable gap between invocations.
    //
    // RULE: AtFixedRate = clock-based (may skip if task overruns);
    //       WithFixedDelay = gap after completion.

    static void l17_scheduledExecutorService() throws InterruptedException {
        System.out.println("\n--- L17: ScheduledExecutorService ---");

        // ── Task A: fast (50ms), period 200ms ──
        ScheduledExecutorService schedA = Executors.newSingleThreadScheduledExecutor(
                r -> new Thread(r, "L17-SchedA"));
        AtomicInteger countA = new AtomicInteger(0);
        ScheduledFuture<?> futA = schedA.scheduleAtFixedRate(() -> {
            long ts = System.currentTimeMillis() % 100_000;
            System.out.println("L17-A [AtFixedRate  fast ] fire #"
                    + countA.incrementAndGet() + " @ " + ts + "ms");
            try { Thread.sleep(50); } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, 0, 200, TimeUnit.MILLISECONDS);

        Thread.sleep(1000);
        futA.cancel(false);
        schedA.shutdown();
        schedA.awaitTermination(2, TimeUnit.SECONDS);

        // ── Task B: slow (300ms) with period 200ms — overrun ──
        ScheduledExecutorService schedB = Executors.newSingleThreadScheduledExecutor(
                r -> new Thread(r, "L17-SchedB"));
        AtomicInteger countB = new AtomicInteger(0);
        ScheduledFuture<?> futB = schedB.scheduleAtFixedRate(() -> {
            long ts = System.currentTimeMillis() % 100_000;
            System.out.println("L17-B [AtFixedRate  slow ] fire #"
                    + countB.incrementAndGet() + " @ " + ts + "ms (task=300ms > period=200ms)");
            try { Thread.sleep(300); } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, 0, 200, TimeUnit.MILLISECONDS);

        Thread.sleep(1000);
        futB.cancel(false);
        schedB.shutdown();
        schedB.awaitTermination(2, TimeUnit.SECONDS);

        // ── Task C: scheduleWithFixedDelay — 100ms gap after 150ms task ──
        ScheduledExecutorService schedC = Executors.newSingleThreadScheduledExecutor(
                r -> new Thread(r, "L17-SchedC"));
        AtomicInteger countC = new AtomicInteger(0);
        ScheduledFuture<?> futC = schedC.scheduleWithFixedDelay(() -> {
            long ts = System.currentTimeMillis() % 100_000;
            System.out.println("L17-C [WithFixedDelay    ] fire #"
                    + countC.incrementAndGet() + " @ " + ts + "ms (task=150ms + delay=100ms)");
            try { Thread.sleep(150); } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, 0, 100, TimeUnit.MILLISECONDS);

        Thread.sleep(1000);
        futC.cancel(false);
        schedC.shutdown();
        schedC.awaitTermination(2, TimeUnit.SECONDS);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L18: ExecutorService lifecycle — shutdown properly
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: shutdown() stops accepting new tasks but waits for running tasks.
    //          Without awaitTermination() the main thread may exit before tasks finish.
    //          shutdownNow() interrupts running tasks and cancels queued ones.
    //
    // WRONG:
    //   pool.shutdown();
    //   // tasks may still be running! main proceeds immediately.
    //
    // RIGHT:
    //   pool.shutdown();
    //   if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
    //       pool.shutdownNow();
    //       if (!pool.awaitTermination(5, TimeUnit.SECONDS))
    //           System.out.println("pool did not terminate");
    //   }
    //
    // RULE: shutdown() = stop accepting + wait for running;
    //       shutdownNow() = interrupt all; always await after shutdown.

    static void l18_executorServiceLifecycle() throws InterruptedException {
        System.out.println("\n--- L18: ExecutorService lifecycle ---");

        ExecutorService pool = Executors.newFixedThreadPool(3,
                r -> new Thread(r, "L18-Worker"));

        for (int i = 0; i < 5; i++) {
            final int id = i;
            pool.submit(() -> {
                try {
                    System.out.println("L18-task" + id + " starting");
                    Thread.sleep(100);
                    System.out.println("L18-task" + id + " finished");
                } catch (InterruptedException e) {
                    System.out.println("L18-task" + id + " interrupted");
                    Thread.currentThread().interrupt();
                }
            });
        }

        // RIGHT shutdown pattern
        pool.shutdown(); // no new tasks; let running tasks finish
        if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
            System.out.println("L18 tasks did not finish in time — calling shutdownNow()");
            pool.shutdownNow(); // interrupt remaining tasks
            if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
                System.out.println("L18 pool did not terminate");
            }
        }
        System.out.println("L18 pool terminated cleanly: " + pool.isTerminated());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // L19: ThreadPoolExecutor rejection policies
    // ─────────────────────────────────────────────────────────────────────────
    // CONCEPT: When the queue is full AND all worker threads are busy, new tasks
    //          are rejected. There are 4 built-in rejection handlers:
    //
    //   AbortPolicy       (default) — throws RejectedExecutionException
    //   CallerRunsPolicy            — caller thread runs the task (backpressure)
    //   DiscardPolicy               — silently drops the task
    //   DiscardOldestPolicy         — drops the oldest queued task, retries submit
    //
    // RULE: rejection = queue full AND all threads busy;
    //       choose policy based on: fail-fast vs backpressure vs drop.

    static void l19_threadPoolRejectionPolicies() throws InterruptedException {
        System.out.println("\n--- L19: ThreadPoolExecutor rejection policies ---");

        // pool(2) + queue(2) = 4 handled; submitting 6 → 2 excess tasks rejected
        int coreSize  = 2;
        int queueSize = 2;
        int taskCount = 6;

        // ── AbortPolicy (default) — throws RejectedExecutionException ──
        System.out.println("L19 [AbortPolicy]:");
        {
            ThreadPoolExecutor pool = new ThreadPoolExecutor(
                    coreSize, coreSize, 0L, TimeUnit.MILLISECONDS,
                    new ArrayBlockingQueue<>(queueSize),
                    r -> new Thread(r, "L19-Abort"),
                    new ThreadPoolExecutor.AbortPolicy());

            for (int i = 0; i < taskCount; i++) {
                final int id = i;
                try {
                    pool.submit(() -> {
                        try { Thread.sleep(200); } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        System.out.println("L19-Abort task" + id + " done");
                    });
                    System.out.println("L19-Abort: submitted task" + id);
                } catch (RejectedExecutionException e) {
                    System.out.println("L19-Abort: task" + id + " REJECTED (RejectedExecutionException)");
                }
            }
            shutdownAndWait(pool, "L19-Abort");
        }

        // ── CallerRunsPolicy — caller thread runs the rejected task ──
        System.out.println("L19 [CallerRunsPolicy]:");
        {
            ThreadPoolExecutor pool = new ThreadPoolExecutor(
                    coreSize, coreSize, 0L, TimeUnit.MILLISECONDS,
                    new ArrayBlockingQueue<>(queueSize),
                    r -> new Thread(r, "L19-Caller"),
                    new ThreadPoolExecutor.CallerRunsPolicy());

            for (int i = 0; i < taskCount; i++) {
                final int id = i;
                pool.submit(() -> {
                    try { Thread.sleep(100); } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    System.out.println("L19-Caller task" + id
                            + " done by " + Thread.currentThread().getName());
                });
                System.out.println("L19-Caller: submitted task" + id
                        + " (if rejected, main thread runs it)");
            }
            shutdownAndWait(pool, "L19-Caller");
        }

        // ── DiscardPolicy — silently drops excess tasks ──
        System.out.println("L19 [DiscardPolicy]:");
        {
            AtomicInteger completed = new AtomicInteger(0);
            ThreadPoolExecutor pool = new ThreadPoolExecutor(
                    coreSize, coreSize, 0L, TimeUnit.MILLISECONDS,
                    new ArrayBlockingQueue<>(queueSize),
                    r -> new Thread(r, "L19-Discard"),
                    new ThreadPoolExecutor.DiscardPolicy());

            for (int i = 0; i < taskCount; i++) {
                final int id = i;
                pool.submit(() -> {
                    try { Thread.sleep(100); } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    System.out.println("L19-Discard task" + id + " completed");
                    completed.incrementAndGet();
                });
            }
            shutdownAndWait(pool, "L19-Discard");
            System.out.println("L19-Discard: completed=" + completed
                    + " out of " + taskCount + " submitted (excess silently dropped)");
        }

        // ── DiscardOldestPolicy — drops oldest queued task, retries newest ──
        System.out.println("L19 [DiscardOldestPolicy]:");
        {
            AtomicInteger completed = new AtomicInteger(0);
            ThreadPoolExecutor pool = new ThreadPoolExecutor(
                    coreSize, coreSize, 0L, TimeUnit.MILLISECONDS,
                    new ArrayBlockingQueue<>(queueSize),
                    r -> new Thread(r, "L19-DiscardOldest"),
                    new ThreadPoolExecutor.DiscardOldestPolicy());

            for (int i = 0; i < taskCount; i++) {
                final int id = i;
                pool.submit(() -> {
                    try { Thread.sleep(100); } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    System.out.println("L19-DiscardOldest task" + id + " completed");
                    completed.incrementAndGet();
                });
            }
            shutdownAndWait(pool, "L19-DiscardOldest");
            System.out.println("L19-DiscardOldest: completed=" + completed
                    + " (oldest queued tasks were replaced by newer ones)");
        }
    }

    /** Shared helper: graceful shutdown with awaitTermination fallback. */
    private static void shutdownAndWait(ExecutorService pool, String label)
            throws InterruptedException {
        pool.shutdown();
        if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
            System.out.println(label + " pool did not finish in 5s — forcing shutdown");
            pool.shutdownNow();
            if (!pool.awaitTermination(3, TimeUnit.SECONDS)) {
                System.out.println(label + " pool did not terminate");
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Main
    // ─────────────────────────────────────────────────────────────────────────

    public static void main(String[] args) throws Exception {
        System.out.println("\n═══ L — EXPLICIT LOCKS ═══");
        l1_reentrantLockBasics();
        l2_tryLockTimeout();
        l3_lockInterruptibly();
        l4_fairVsUnfair();
        l5_conditionAwaitSignal();
        l6_multipleConditions();
        l7_readWriteLock();
        l8_stampedLockOptimisticRead();
        l9_readWriteLockUpgradeTrap();
        l10_semaphoreConnectionPool();
        l11_semaphoreBinaryMutex();
        l12_countDownLatch();
        l13_cyclicBarrier();
        l14_exchanger();
        l15_phaser();
        l16_stampedLockNotReentrant();
        l17_scheduledExecutorService();
        l18_executorServiceLifecycle();
        l19_threadPoolRejectionPolicies();
    }
}
