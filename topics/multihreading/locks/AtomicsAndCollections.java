package topics.multihreading.locks;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * AtomicsAndCollections.java
 *
 * Teaching pattern: CONCEPT → WRONG → RIGHT → RULE
 *
 * Sections:
 *   A1–A14 : Atomics / volatile / CAS
 *   C1–C12 : Concurrent Collections
 */
public class AtomicsAndCollections {

    // ─────────────────────────────────────────────────────────────────────────
    // Shared Node class used by A3, A5, A6
    // ─────────────────────────────────────────────────────────────────────────
    static final class Node<T> {
        final T value;
        volatile Node<T> next;   // volatile so readers see up-to-date next
        Node(T value, Node<T> next) { this.value = value; this.next = next; }
    }

    // =========================================================================
    // A1: volatile — visibility not atomicity
    // =========================================================================
    // CONCEPT: volatile guarantees that every read sees the latest write, but
    //          it does NOT make compound operations (read-modify-write) atomic.
    // WRONG  : volatile int count++  →  race condition, result < 20000
    // RIGHT  : AtomicInteger.incrementAndGet()
    // RULE   : volatile count++ = read(volatile) + add + write(volatile) —
    //          three separate ops; interleaving still possible.
    //          volatile guarantees visibility (no stale cache); does NOT make
    //          compound ops atomic.
    static volatile int volatileCount = 0;

    static void a1_volatileNotAtomic() throws InterruptedException {
        System.out.println("\n--- A1: volatile NOT atomic ---");

        volatileCount = 0;
        Runnable wrongTask = () -> {
            for (int i = 0; i < 10_000; i++) {
                volatileCount++;   // WRONG: read + increment + write — NOT atomic
            }
        };

        Thread t1 = new Thread(wrongTask, "A1-T1");
        Thread t2 = new Thread(wrongTask, "A1-T2");
        t1.start(); t2.start();
        t1.join();  t2.join();
        System.out.println("WRONG (volatile count++): expected=20000, got=" + volatileCount
                + " — race still exists (likely < 20000)");

        // RIGHT: AtomicInteger
        AtomicInteger atomicCount = new AtomicInteger(0);
        Runnable rightTask = () -> {
            for (int i = 0; i < 10_000; i++) atomicCount.incrementAndGet();
        };
        Thread t3 = new Thread(rightTask, "A1-T3");
        Thread t4 = new Thread(rightTask, "A1-T4");
        t3.start(); t4.start();
        t3.join();  t4.join();
        System.out.println("RIGHT  (AtomicInteger):  expected=20000, got=" + atomicCount.get());
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A2: AtomicInteger — incrementAndGet + compareAndSet
    // =========================================================================
    // CONCEPT: AtomicInteger wraps a single int and exposes CAS-backed ops.
    // Part A  : two threads incrementAndGet() 10_000 each → always 20000
    // Part B  : manual CAS loop — do { old=get; new=old+10; } while(!CAS(old,new))
    // RULE   : AtomicInteger uses CPU CAS instruction (lock-free); no thread
    //          blocking; faster than synchronized at low contention.
    static void a2_atomicInteger() throws InterruptedException {
        System.out.println("\n--- A2: AtomicInteger incrementAndGet + CAS ---");

        // Part A: safe increment
        AtomicInteger counter = new AtomicInteger(0);
        Runnable inc = () -> {
            for (int i = 0; i < 10_000; i++) counter.incrementAndGet();
        };
        Thread t1 = new Thread(inc, "A2-T1");
        Thread t2 = new Thread(inc, "A2-T2");
        t1.start(); t2.start();
        t1.join();  t2.join();
        System.out.println("Part A — incrementAndGet x2 threads: " + counter.get()
                + " (expected 20000)");

        // Part B: manual CAS — add 10 atomically
        AtomicInteger ref = new AtomicInteger(0);
        int old, newer;
        int attempts = 0;
        do {
            old = ref.get();
            newer = old + 10;
            attempts++;
        } while (!ref.compareAndSet(old, newer));
        System.out.println("Part B — CAS succeeded after " + attempts
                + " attempt(s); final value=" + ref.get());
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A3: AtomicReference — CAS on objects (lock-free stack push)
    // =========================================================================
    // CONCEPT: AtomicReference<T> provides CAS semantics for any object ref.
    // RIGHT  : lock-free push using CAS loop; two threads push 5 items each.
    // RULE   : AtomicReference<T> = CAS on any object reference; foundation of
    //          lock-free data structures.
    static void a3_atomicReference() throws InterruptedException {
        System.out.println("\n--- A3: AtomicReference lock-free push ---");

        AtomicReference<Node<String>> head = new AtomicReference<>(null);

        Runnable pusher = () -> {
            String prefix = Thread.currentThread().getName();
            for (int i = 0; i < 5; i++) {
                String val = prefix + "-" + i;
                Node<String> oldHead, newNode;
                do {
                    oldHead = head.get();
                    newNode = new Node<>(val, oldHead);
                } while (!head.compareAndSet(oldHead, newNode));
            }
        };

        Thread t1 = new Thread(pusher, "A3-T1");
        Thread t2 = new Thread(pusher, "A3-T2");
        t1.start(); t2.start();
        t1.join();  t2.join();

        System.out.print("Stack contents: ");
        Node<String> cur = head.get();
        int count = 0;
        while (cur != null) { System.out.print(cur.value + " "); cur = cur.next; count++; }
        System.out.println("\nTotal nodes=" + count + " (expected 10)");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A4: LongAdder vs AtomicLong — high contention
    // =========================================================================
    // CONCEPT: Under high contention, many CAS retries on a single AtomicLong
    //          waste CPU; LongAdder distributes updates across per-thread cells.
    // WRONG  : AtomicLong under 8-thread contention — frequent CAS retries
    // RIGHT  : LongAdder — per-thread cells; sum() combines at read time
    // RULE   : LongAdder wins under high contention; AtomicLong better when
    //          reads are frequent (no cell bookkeeping needed).
    static void a4_longAdderVsAtomicLong() throws InterruptedException {
        System.out.println("\n--- A4: LongAdder vs AtomicLong ---");

        final int THREADS = 8;
        final int OPS     = 1_000_000;

        // AtomicLong
        AtomicLong atomicLong = new AtomicLong(0);
        ExecutorService pool1 = Executors.newFixedThreadPool(THREADS);
        long start1 = System.nanoTime();
        List<Future<?>> futures1 = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) {
            futures1.add(pool1.submit(() -> {
                for (int i = 0; i < OPS; i++) atomicLong.incrementAndGet();
            }));
        }
        for (Future<?> f : futures1) { try { f.get(); } catch (Exception ignored) {} }
        long time1 = System.nanoTime() - start1;
        pool1.shutdown();

        // LongAdder
        LongAdder longAdder = new LongAdder();
        ExecutorService pool2 = Executors.newFixedThreadPool(THREADS);
        long start2 = System.nanoTime();
        List<Future<?>> futures2 = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) {
            futures2.add(pool2.submit(() -> {
                for (int i = 0; i < OPS; i++) longAdder.increment();
            }));
        }
        for (Future<?> f : futures2) { try { f.get(); } catch (Exception ignored) {} }
        long time2 = System.nanoTime() - start2;
        pool2.shutdown();

        System.out.printf("AtomicLong : value=%d, time=%,d ms%n",
                atomicLong.get(), TimeUnit.NANOSECONDS.toMillis(time1));
        System.out.printf("LongAdder  : value=%d, time=%,d ms%n",
                longAdder.sum(), TimeUnit.NANOSECONDS.toMillis(time2));
        System.out.println("LongAdder is typically faster under high contention.");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A5: Lock-free stack via AtomicReference
    // =========================================================================
    // CONCEPT: A complete lock-free stack using CAS on AtomicReference<Node<T>>.
    // push(): CAS loop — set node.next=old, try CAS(old, node)
    // pop() : CAS loop — get old, get old.next, try CAS(old, old.next)
    // 3 push threads (4 items each) + 2 pop threads
    // RULE   : lock-free stack = CAS retry loop; safe under any interleaving;
    //          no deadlock possible.

    static class LockFreeStack<T> {
        private final AtomicReference<Node<T>> head = new AtomicReference<>(null);

        void push(T val) {
            Node<T> newNode = new Node<>(val, null);
            Node<T> oldHead;
            do {
                oldHead = head.get();
                newNode.next = oldHead;
            } while (!head.compareAndSet(oldHead, newNode));
            System.out.println(Thread.currentThread().getName() + " pushed: " + val);
        }

        Optional<T> pop() {
            Node<T> oldHead, newHead;
            do {
                oldHead = head.get();
                if (oldHead == null) return Optional.empty();
                newHead = oldHead.next;
            } while (!head.compareAndSet(oldHead, newHead));
            System.out.println(Thread.currentThread().getName() + " popped: " + oldHead.value);
            return Optional.of(oldHead.value);
        }
    }

    static void a5_lockFreeStack() throws InterruptedException {
        System.out.println("\n--- A5: Lock-free stack (no synchronized) ---");

        LockFreeStack<Integer> stack = new LockFreeStack<>();
        List<Thread> threads = new ArrayList<>();

        // 3 push threads, 4 items each
        for (int t = 0; t < 3; t++) {
            final int base = t * 4;
            threads.add(new Thread(() -> {
                for (int i = base; i < base + 4; i++) stack.push(i);
            }, "A5-Pusher-" + t));
        }

        // 2 pop threads — try to pop 6 items total (may get empty sometimes)
        for (int t = 0; t < 2; t++) {
            threads.add(new Thread(() -> {
                for (int i = 0; i < 6; i++) {
                    stack.pop(); // may return empty if stack not yet populated
                    try { Thread.sleep(5); } catch (InterruptedException ignored) {}
                }
            }, "A5-Popper-" + t));
        }

        threads.forEach(Thread::start);
        for (Thread th : threads) th.join();
        System.out.println("A5 complete — no synchronized used.");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A6: ABA problem + AtomicStampedReference fix
    // =========================================================================
    // CONCEPT: Thread T1 reads A, pauses; T2 changes A→B→A; T1's CAS sees A
    //          and succeeds — but the value has been through B (state corrupted).
    // FIX    : AtomicStampedReference<T> — stamp (version) must also match.
    // RULE   : ABA = CAS sees same value but state has changed;
    //          stamp = version counter that survives ABA.
    static void a6_abaProblem() throws InterruptedException {
        System.out.println("\n--- A6: ABA problem + AtomicStampedReference ---");

        // PROBLEM: plain AtomicReference — ABA goes undetected
        AtomicReference<String> ref = new AtomicReference<>("A");

        String t1Snapshot = ref.get();                    // T1 reads "A"
        // Simulate T2 doing A→B→A
        ref.set("B");
        ref.set("A");
        // T1 resumes and does CAS — succeeds even though value changed twice
        boolean casResult = ref.compareAndSet(t1Snapshot, "C");
        System.out.println("ABA (plain AtomicReference): CAS succeeded=" + casResult
                + " but value secretly changed A→B→A");

        // FIX: AtomicStampedReference
        AtomicStampedReference<String> stampedRef =
                new AtomicStampedReference<>("A", 0);

        int[] capturedStamp = new int[1];
        String capturedVal = stampedRef.get(capturedStamp);   // T1 reads "A", stamp=0
        int t1Stamp = capturedStamp[0];

        // Simulate T2: A→B→A with stamp increments
        stampedRef.compareAndSet("A", "B", 0, 1);   // stamp: 0→1
        stampedRef.compareAndSet("B", "A", 1, 2);   // stamp: 1→2

        // T1 tries CAS with original value "A" and original stamp 0 — FAILS
        boolean stampedCas = stampedRef.compareAndSet(capturedVal, "C", t1Stamp, t1Stamp + 1);
        System.out.println("ABA (AtomicStampedReference): CAS succeeded=" + stampedCas
                + " — ABA detected, CAS failed (stamp mismatch: expected stamp="
                + t1Stamp + ", actual stamp=" + stampedRef.getStamp() + ")");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A7: AtomicIntegerArray — atomic array element ops
    // =========================================================================
    // CONCEPT: Each element of AtomicIntegerArray is independently atomic.
    // WRONG  : plain int[] under concurrent access → lost updates
    // RIGHT  : AtomicIntegerArray.addAndGet(index, delta)
    // RULE   : AtomicIntegerArray makes each element independently atomic;
    //          useful for concurrent histograms/counters.
    static void a7_atomicIntegerArray() throws InterruptedException {
        System.out.println("\n--- A7: AtomicIntegerArray ---");

        final int BUCKETS  = 10;
        final int THREADS  = 5;
        final int OPS_EACH = 200;

        AtomicIntegerArray arr = new AtomicIntegerArray(BUCKETS);
        Random rng = new Random(42);
        // Pre-generate indices so both plain and atomic use same distribution
        int[][] indices = new int[THREADS][OPS_EACH];
        for (int t = 0; t < THREADS; t++)
            for (int i = 0; i < OPS_EACH; i++)
                indices[t][i] = rng.nextInt(BUCKETS);

        // RIGHT: AtomicIntegerArray
        List<Thread> threads = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) {
            final int[] myIdx = indices[t];
            threads.add(new Thread(() -> {
                for (int idx : myIdx) arr.addAndGet(idx, 1);
            }, "A7-T" + t));
        }
        threads.forEach(Thread::start);
        for (Thread th : threads) th.join();

        int total = 0;
        System.out.print("AtomicIntegerArray buckets: ");
        for (int i = 0; i < BUCKETS; i++) { System.out.print(arr.get(i) + " "); total += arr.get(i); }
        System.out.println("\nTotal=" + total + " (expected=" + (THREADS * OPS_EACH) + ")");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A8: AtomicBoolean — one-shot cancellation / init flag
    // =========================================================================
    // CONCEPT: Only one of N racing threads should "win" and process the result.
    // RIGHT  : done.compareAndSet(false, true) — exactly one thread returns true.
    // RULE   : AtomicBoolean.compareAndSet = exactly-once guarantee;
    //          safe for one-shot flags/initialization.
    static void a8_atomicBoolean() throws InterruptedException {
        System.out.println("\n--- A8: AtomicBoolean one-shot flag ---");

        AtomicBoolean done = new AtomicBoolean(false);
        Runnable racer = () -> {
            String name = Thread.currentThread().getName();
            if (done.compareAndSet(false, true)) {
                System.out.println(name + " won the CAS — processing");
            } else {
                System.out.println(name + ": already done, skipping");
            }
        };

        List<Thread> threads = new ArrayList<>();
        for (int i = 1; i <= 3; i++)
            threads.add(new Thread(racer, "A8-Thread-" + i));
        threads.forEach(Thread::start);
        for (Thread th : threads) th.join();
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A9: AtomicLong vs synchronized long — benchmark
    // =========================================================================
    // CONCEPT: synchronized = OS mutex + possible context switch;
    //          AtomicLong = CAS, no OS involvement.
    // RULE   : AtomicLong = CAS, no OS scheduling; synchronized = mutex +
    //          possible context switch; atomic typically wins at low-medium
    //          contention.
    static void a9_atomicLongVsSynchronized() throws InterruptedException {
        System.out.println("\n--- A9: AtomicLong vs synchronized long ---");

        final int THREADS = 8;
        final int OPS     = 500_000;

        // AtomicLong
        AtomicLong atomicLong = new AtomicLong(0);
        ExecutorService pool1 = Executors.newFixedThreadPool(THREADS);
        long t0 = System.nanoTime();
        List<Future<?>> f1 = new ArrayList<>();
        for (int t = 0; t < THREADS; t++)
            f1.add(pool1.submit(() -> {
                for (int i = 0; i < OPS; i++) atomicLong.incrementAndGet();
            }));
        for (Future<?> f : f1) { try { f.get(); } catch (Exception ignored) {} }
        long atomicTime = System.nanoTime() - t0;
        pool1.shutdown();

        // synchronized long
        final long[] syncVal = {0L};
        final Object lock = new Object();
        ExecutorService pool2 = Executors.newFixedThreadPool(THREADS);
        long t1 = System.nanoTime();
        List<Future<?>> f2 = new ArrayList<>();
        for (int t = 0; t < THREADS; t++)
            f2.add(pool2.submit(() -> {
                for (int i = 0; i < OPS; i++) {
                    synchronized (lock) { syncVal[0]++; }
                }
            }));
        for (Future<?> f : f2) { try { f.get(); } catch (Exception ignored) {} }
        long syncTime = System.nanoTime() - t1;
        pool2.shutdown();

        System.out.printf("AtomicLong   : value=%d, time=%,d ms%n",
                atomicLong.get(), TimeUnit.NANOSECONDS.toMillis(atomicTime));
        System.out.printf("synchronized : value=%d, time=%,d ms%n",
                syncVal[0], TimeUnit.NANOSECONDS.toMillis(syncTime));
        System.out.println("AtomicLong is typically faster (no OS mutex).");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A10: CAS retry loop pattern — generic (multiply by 2)
    // =========================================================================
    // CONCEPT: optimistic concurrency — try the update; if value changed, retry.
    // 4 threads each multiply the shared value by 2 atomically.
    // Show per-thread retry count to visualise contention.
    // RULE   : CAS retry loop = optimistic concurrency; works when conflicts are
    //          RARE; heavy contention → many retries → slow.
    static void a10_casRetryPattern() throws InterruptedException {
        System.out.println("\n--- A10: CAS retry loop (multiply by 2) ---");

        AtomicLong val = new AtomicLong(1L);
        List<Thread> threads = new ArrayList<>();
        for (int t = 0; t < 4; t++) {
            threads.add(new Thread(() -> {
                int retries = 0;
                long oldVal, newVal;
                do {
                    oldVal = val.get();
                    newVal = oldVal * 2;
                    retries++;
                } while (!val.compareAndSet(oldVal, newVal));
                System.out.println(Thread.currentThread().getName()
                        + " applied *2 after " + retries + " attempt(s)");
            }, "A10-T" + t));
        }
        threads.forEach(Thread::start);
        for (Thread th : threads) th.join();
        System.out.println("Final value (1 * 2^4): " + val.get() + " (expected 16)");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A11: volatile array trap — elements NOT volatile
    // =========================================================================
    // CONCEPT: volatile on an array variable makes only the REFERENCE volatile.
    //          Individual element reads/writes are NOT volatile; still racy.
    // WRONG  : volatile int[] arr — arr[0]++ still races
    // RIGHT  : AtomicIntegerArray
    // RULE   : volatile on array makes REFERENCE volatile; individual element
    //          reads/writes are NOT volatile.
    static volatile int[] volatileArr = new int[3];

    static void a11_volatileArrayTrap() throws InterruptedException {
        System.out.println("\n--- A11: volatile array trap ---");

        volatileArr = new int[3];

        // WRONG: reference is volatile but elements are not
        Runnable wrongTask = () -> {
            for (int i = 0; i < 10_000; i++) volatileArr[0]++;
        };
        Thread t1 = new Thread(wrongTask, "A11-T1");
        Thread t2 = new Thread(wrongTask, "A11-T2");
        t1.start(); t2.start();
        t1.join();  t2.join();
        System.out.println("WRONG (volatile int[] arr[0]++): expected=20000, got="
                + volatileArr[0] + " — likely < 20000 (elements NOT volatile)");

        // RIGHT: AtomicIntegerArray
        AtomicIntegerArray atomicArr = new AtomicIntegerArray(3);
        Runnable rightTask = () -> {
            for (int i = 0; i < 10_000; i++) atomicArr.incrementAndGet(0);
        };
        Thread t3 = new Thread(rightTask, "A11-T3");
        Thread t4 = new Thread(rightTask, "A11-T4");
        t3.start(); t4.start();
        t3.join();  t4.join();
        System.out.println("RIGHT (AtomicIntegerArray):       expected=20000, got="
                + atomicArr.get(0));
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A12: Spin lock via AtomicBoolean — CAS busy-wait
    // =========================================================================
    // CONCEPT: acquire via CAS busy-loop; release via plain set(false).
    //          Burns CPU — only valid for ultra-short critical sections.
    // RULE   : spin lock = lock-free in code but busy-waits CPU; use ONLY for
    //          ultra-short critical sections (microsecond-level).
    static class SpinLock {
        private final AtomicBoolean locked = new AtomicBoolean(false);

        void acquire() {
            while (!locked.compareAndSet(false, true)) {
                Thread.onSpinWait(); // hint to CPU that we're spinning
            }
        }

        void release() {
            locked.set(false);
        }
    }

    static void a12_spinLock() throws InterruptedException {
        System.out.println("\n--- A12: SpinLock via AtomicBoolean ---");
        System.out.println("SpinLock: NOT for production — burns CPU; only justified"
                + " for microsecond-level critical sections");

        SpinLock spinLock = new SpinLock();
        int[] counter = {0};
        Runnable task = () -> {
            for (int i = 0; i < 10_000; i++) {
                spinLock.acquire();
                try { counter[0]++; }
                finally { spinLock.release(); }
            }
        };

        Thread t1 = new Thread(task, "A12-T1");
        Thread t2 = new Thread(task, "A12-T2");
        t1.start(); t2.start();
        t1.join();  t2.join();
        System.out.println("SpinLock counter: " + counter[0] + " (expected 20000)");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A13: final fields — safe publication via JMM freeze action
    // =========================================================================
    // CONCEPT: JMM guarantees that final fields are fully written before the
    //          constructor exits; any thread that obtains the reference after
    //          construction sees correctly initialized final fields — no sync needed.
    // WRONG  : mutable fields without final/volatile must be synced across threads.
    // RULE   : final fields = safe publication; JMM freezes them at constructor
    //          exit; accessible to all threads without sync.
    static final class SafePoint {
        final int x;
        final int y;
        SafePoint(int x, int y) { this.x = x; this.y = y; }
    }

    static volatile SafePoint sharedPoint; // volatile reference for visibility

    static void a13_finalFieldsSafePublication() throws InterruptedException {
        System.out.println("\n--- A13: final fields safe publication ---");

        // Writer constructs SafePoint in one thread
        Thread writer = new Thread(() -> {
            sharedPoint = new SafePoint(3, 7); // x, y final → safe to share
        }, "A13-Writer");

        writer.start();
        writer.join();

        // Readers in other threads see correct x and y (no extra sync needed)
        List<Thread> readers = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            readers.add(new Thread(() -> {
                SafePoint p = sharedPoint;
                if (p != null)
                    System.out.println(Thread.currentThread().getName()
                            + " reads SafePoint(" + p.x + "," + p.y
                            + ") — final fields always correctly visible");
            }, "A13-Reader-" + i));
        }
        readers.forEach(Thread::start);
        for (Thread th : readers) th.join();
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // A14: LockSupport.park() / unpark()
    // =========================================================================
    // CONCEPT: park/unpark are the primitive building blocks that all Java
    //          blocking primitives (wait, Condition.await, Lock.lock) sit on.
    //          unpark is idempotent; calling unpark BEFORE park means park()
    //          returns immediately (permit is pre-consumed).
    // RULE   : park/unpark = primitive building block; unpark is idempotent;
    //          all Java blocking (wait, Condition.await, Lock.lock) built on this.
    static void a14_lockSupport() throws InterruptedException {
        System.out.println("\n--- A14: LockSupport.park/unpark ---");

        // Case 1: unpark BEFORE park → park() returns immediately
        Thread t1 = new Thread(() -> {
            System.out.println("A14-T1: about to park (permit already granted)");
            LockSupport.park(); // returns immediately — permit was pre-consumed
            System.out.println("A14-T1: park() returned immediately (permit consumed)");
        }, "A14-T1");

        LockSupport.unpark(t1);  // grant permit BEFORE thread starts parking
        t1.start();
        t1.join();

        // Case 2: park then unpark → thread wakes up
        Thread t2 = new Thread(() -> {
            System.out.println("A14-T2: parking now — waiting for unpark...");
            LockSupport.park();
            System.out.println("A14-T2: unparked — thread resumed");
        }, "A14-T2");

        t2.start();
        Thread.sleep(50); // let t2 reach park()
        System.out.println("Main: calling unpark(t2)");
        LockSupport.unpark(t2);
        t2.join();

        System.out.println("Note: ReentrantLock.lock() internally calls "
                + "LockSupport.park() when the lock is held by another thread.");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C1: ConcurrentHashMap vs synchronizedMap
    // =========================================================================
    // CONCEPT: synchronizedMap wraps the whole map in a single mutex — every
    //          get/put serialises on that one lock. ConcurrentHashMap uses
    //          segment-level locking / CAS for much higher throughput.
    // RULE   : synchronizedMap = full-map lock = contention bottleneck;
    //          ConcurrentHashMap = segment locks = concurrent puts/gets.
    static void c1_concurrentHashMapVsSynchronized() throws InterruptedException {
        System.out.println("\n--- C1: ConcurrentHashMap vs synchronizedMap ---");

        final int THREADS  = 8;
        final int PER_THREAD = 1000;

        // synchronizedMap
        Map<Integer, Integer> syncMap =
                Collections.synchronizedMap(new HashMap<>());
        ExecutorService pool1 = Executors.newFixedThreadPool(THREADS);
        long t0 = System.nanoTime();
        List<Future<?>> f1 = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) {
            final int base = t * PER_THREAD;
            f1.add(pool1.submit(() -> {
                for (int i = base; i < base + PER_THREAD; i++)
                    syncMap.put(i, i);
            }));
        }
        for (Future<?> f : f1) { try { f.get(); } catch (Exception ignored) {} }
        long syncTime = System.nanoTime() - t0;
        pool1.shutdown();

        // ConcurrentHashMap
        Map<Integer, Integer> chm = new ConcurrentHashMap<>();
        ExecutorService pool2 = Executors.newFixedThreadPool(THREADS);
        long t1 = System.nanoTime();
        List<Future<?>> f2 = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) {
            final int base = t * PER_THREAD;
            f2.add(pool2.submit(() -> {
                for (int i = base; i < base + PER_THREAD; i++)
                    chm.put(i, i);
            }));
        }
        for (Future<?> f : f2) { try { f.get(); } catch (Exception ignored) {} }
        long chmTime = System.nanoTime() - t1;
        pool2.shutdown();

        System.out.printf("synchronizedMap : size=%d, time=%,d ms%n",
                syncMap.size(), TimeUnit.NANOSECONDS.toMillis(syncTime));
        System.out.printf("ConcurrentHashMap: size=%d, time=%,d ms%n",
                chm.size(), TimeUnit.NANOSECONDS.toMillis(chmTime));
        System.out.println("Both sizes should be " + (THREADS * PER_THREAD));
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C2: CopyOnWriteArrayList — safe iteration while modifying
    // =========================================================================
    // CONCEPT: Writes copy the entire underlying array; iteration works on an
    //          immutable snapshot taken at iterator creation time.
    // WRONG  : ArrayList — ConcurrentModificationException when modified mid-iter
    // RIGHT  : CopyOnWriteArrayList — iterator sees snapshot; writes don't affect it
    // RULE   : CopyOnWriteArrayList = copy-on-write; iteration is lock-free on
    //          immutable snapshot; expensive writes.
    static void c2_copyOnWriteArrayList() throws InterruptedException {
        System.out.println("\n--- C2: CopyOnWriteArrayList safe iteration ---");

        // Seed with 5 initial elements
        CopyOnWriteArrayList<Integer> cowList = new CopyOnWriteArrayList<>();
        for (int i = 0; i < 5; i++) cowList.add(i);

        CountDownLatch iterStarted = new CountDownLatch(1);
        CountDownLatch iterDone    = new CountDownLatch(1);

        // T1: iterate slowly (sees snapshot of 5 items)
        Thread t1 = new Thread(() -> {
            int seen = 0;
            iterStarted.countDown();
            for (@SuppressWarnings("unused") Integer item : cowList) {   // snapshot taken here — item counted via seen++
                try { Thread.sleep(20); } catch (InterruptedException ignored) {}
                seen++;
            }
            System.out.println("T1 iterated snapshot of " + seen
                    + " elements (original size, not T2's additions)");
            iterDone.countDown();
        }, "C2-Iterator");

        // T2: adds 3 more items while T1 iterates
        Thread t2 = new Thread(() -> {
            try { iterStarted.await(); } catch (InterruptedException ignored) {}
            for (int i = 10; i < 13; i++) {
                cowList.add(i);
                System.out.println("C2-Writer added: " + i);
            }
        }, "C2-Writer");

        t1.start(); t2.start();
        t1.join();  t2.join();
        System.out.println("Final list size (includes T2's adds): " + cowList.size());
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C3: ArrayBlockingQueue — bounded producer-consumer
    // =========================================================================
    // CONCEPT: put() blocks when queue is full; take() blocks when empty.
    //          Capacity=3 forces natural backpressure.
    // RULE   : ArrayBlockingQueue = bounded; put() blocks on full; take() blocks
    //          on empty; built-in producer-consumer backpressure.
    static void c3_arrayBlockingQueue() throws InterruptedException {
        System.out.println("\n--- C3: ArrayBlockingQueue producer-consumer ---");

        ArrayBlockingQueue<Integer> queue = new ArrayBlockingQueue<>(3);
        CountDownLatch done = new CountDownLatch(7);

        Thread producer = new Thread(() -> {
            for (int i = 1; i <= 7; i++) {
                try {
                    queue.put(i);   // BLOCKS when capacity=3 is full
                    System.out.println("put " + i);
                } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
        }, "C3-Producer");

        Thread consumer = new Thread(() -> {
            for (int i = 0; i < 7; i++) {
                try {
                    int v = queue.take(); // BLOCKS when empty
                    System.out.println("took " + v);
                    done.countDown();
                } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
        }, "C3-Consumer");

        producer.start();
        consumer.start();
        done.await(5, TimeUnit.SECONDS);
        producer.join(2000);
        consumer.join(2000);
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C4: LinkedBlockingQueue — unbounded risk
    // =========================================================================
    // CONCEPT: Default capacity = Integer.MAX_VALUE → producer never blocks →
    //          memory grows until OOM.
    // RULE   : LinkedBlockingQueue unbounded by default → producer never blocks
    //          → OOM risk; use bounded constructor: new LinkedBlockingQueue<>(N).
    static void c4_linkedBlockingQueueUnboundedRisk() throws InterruptedException {
        System.out.println("\n--- C4: LinkedBlockingQueue unbounded risk ---");

        // Unbounded — producer races ahead; queue grows
        LinkedBlockingQueue<Integer> unbounded = new LinkedBlockingQueue<>();

        Thread producer = new Thread(() -> {
            for (int i = 0; i < 500; i++) {
                try { unbounded.put(i); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
            }
        }, "C4-Producer");

        producer.start();
        Thread.sleep(50); // let producer run for a bit
        System.out.println("After 50ms — unbounded queue size: " + unbounded.size()
                + " (producer ran unchecked)");
        producer.join(500);

        // Bounded alternative — just instantiate to show the API; no threads needed
        System.out.println("Bounded LinkedBlockingQueue(5) capacity: "
                + new LinkedBlockingQueue<Integer>(5).remainingCapacity()
                + " — producer blocks when full; OOM risk eliminated.");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C5: PriorityBlockingQueue — priority ordering
    // =========================================================================
    // CONCEPT: Elements dequeued in Comparable order, NOT insertion order.
    // RULE   : PriorityBlockingQueue = unbounded; elements dequeued in
    //          Comparable/Comparator order.
    static final class PTask implements Comparable<PTask> {
        final int priority;
        final String name;
        PTask(int priority, String name) { this.priority = priority; this.name = name; }
        @Override public int compareTo(PTask o) { return Integer.compare(this.priority, o.priority); }
        @Override public String toString() { return name + "(p=" + priority + ")"; }
    }

    static void c5_priorityBlockingQueue() throws InterruptedException {
        System.out.println("\n--- C5: PriorityBlockingQueue ---");

        PriorityBlockingQueue<PTask> pq = new PriorityBlockingQueue<>();
        int[] priorities = {3, 1, 4, 1, 5, 9, 2, 6};
        for (int i = 0; i < priorities.length; i++)
            pq.put(new PTask(priorities[i], "T" + i));

        System.out.print("Dequeued in priority order: ");
        while (!pq.isEmpty()) System.out.print(pq.take() + " ");
        System.out.println("\n(lowest priority value first = natural ordering)");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C6: ConcurrentLinkedQueue — lock-free non-blocking
    // =========================================================================
    // CONCEPT: poll() returns null when empty (non-blocking); compare with
    //          ArrayBlockingQueue.take() which blocks.
    // RULE   : ConcurrentLinkedQueue = lock-free FIFO; poll()=non-blocking;
    //          use when you want "try or skip"; no blocking API.
    static void c6_concurrentLinkedQueue() throws InterruptedException {
        System.out.println("\n--- C6: ConcurrentLinkedQueue lock-free ---");

        ConcurrentLinkedQueue<Integer> clq = new ConcurrentLinkedQueue<>();

        // 2 enqueue threads
        List<Thread> enqueueThreads = new ArrayList<>();
        for (int t = 0; t < 2; t++) {
            final int base = t * 5;
            enqueueThreads.add(new Thread(() -> {
                for (int i = base; i < base + 5; i++) clq.offer(i);
            }, "C6-Enqueuer-" + t));
        }
        enqueueThreads.forEach(Thread::start);
        for (Thread th : enqueueThreads) th.join();

        // 2 poll threads — non-blocking; returns null when empty
        AtomicInteger polled = new AtomicInteger(0);
        List<Thread> pollThreads = new ArrayList<>();
        for (int t = 0; t < 2; t++) {
            pollThreads.add(new Thread(() -> {
                Integer item;
                while ((item = clq.poll()) != null) {  // non-blocking: null = empty
                    polled.incrementAndGet();
                    System.out.println(Thread.currentThread().getName() + " polled: " + item);
                }
                System.out.println(Thread.currentThread().getName()
                        + " — poll() returned null (non-blocking, queue empty)");
            }, "C6-Poller-" + t));
        }
        pollThreads.forEach(Thread::start);
        for (Thread th : pollThreads) th.join();
        System.out.println("Total polled: " + polled.get());
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C7: ConcurrentSkipListMap — sorted + thread-safe
    // =========================================================================
    // CONCEPT: Thread-safe NavigableMap with O(log n) ops; sorted by key.
    // RULE   : ConcurrentSkipListMap = thread-safe TreeMap; sorted NavigableMap
    //          operations; O(log n) for most ops.
    static void c7_concurrentSkipListMap() throws InterruptedException {
        System.out.println("\n--- C7: ConcurrentSkipListMap sorted ---");

        ConcurrentSkipListMap<Integer, String> map = new ConcurrentSkipListMap<>();
        List<Thread> threads = new ArrayList<>();

        for (int t = 0; t < 4; t++) {
            final int base = t * 5;
            threads.add(new Thread(() -> {
                for (int i = base; i < base + 5; i++)
                    map.put(i, "val-" + i);
            }, "C7-T" + t));
        }
        threads.forEach(Thread::start);
        for (Thread th : threads) th.join();

        System.out.println("All entries in sorted key order: " + map.keySet());
        System.out.println("firstKey=" + map.firstKey()
                + ", lastKey=" + map.lastKey()
                + ", headMap(5) keys=" + map.headMap(5).keySet());
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C8: computeIfAbsent — atomic check-then-act
    // =========================================================================
    // CONCEPT: get + check-null + put is NOT atomic; two threads can both see
    //          null and both insert. computeIfAbsent is atomic.
    // RULE   : computeIfAbsent = atomic "get or create"; eliminates
    //          check-then-act race in map operations.
    static void c8_computeIfAbsentAtomic() throws InterruptedException {
        System.out.println("\n--- C8: computeIfAbsent atomic ---");

        ConcurrentHashMap<String, List<String>> multimap = new ConcurrentHashMap<>();
        String key = "colors";
        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<Future<?>> futures = new ArrayList<>();

        String[] values = {"red","blue","green","yellow","purple",
                           "orange","cyan","magenta","lime","pink"};
        for (int i = 0; i < 10; i++) {
            final String v = values[i];
            futures.add(pool.submit(() -> {
                // RIGHT: computeIfAbsent is atomic — only one list is ever created
                multimap.computeIfAbsent(key, k -> Collections.synchronizedList(new ArrayList<>()))
                        .add(v);
            }));
        }
        for (Future<?> f : futures) { try { f.get(); } catch (Exception ignored) {} }
        pool.shutdown();

        System.out.println("multimap[" + key + "] size=" + multimap.get(key).size()
                + " (expected 10, no lost entries)");
        System.out.println("Values: " + multimap.get(key));
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C9: SynchronousQueue — zero-capacity handoff
    // =========================================================================
    // CONCEPT: put() blocks until a matching take() arrives, and vice versa.
    //          There is no buffer — it's a direct thread-to-thread handoff.
    //          Used internally by Executors.newCachedThreadPool().
    // RULE   : SynchronousQueue = zero-buffer; every put must be matched by a
    //          take; newCachedThreadPool() uses this.
    static void c9_synchronousQueueHandoff() throws InterruptedException {
        System.out.println("\n--- C9: SynchronousQueue zero-buffer handoff ---");

        SynchronousQueue<String> sq = new SynchronousQueue<>();

        Thread producer = new Thread(() -> {
            try {
                System.out.println("C9-Producer: put — waiting for consumer...");
                sq.put("message");
                System.out.println("C9-Producer: consumer took — handoff complete");
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "C9-Producer");

        Thread consumer = new Thread(() -> {
            try {
                Thread.sleep(100); // arrive after producer is already waiting
                String msg = sq.take();
                System.out.println("C9-Consumer: took '" + msg + "'");
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "C9-Consumer");

        producer.start();
        consumer.start();
        producer.join(2000);
        consumer.join(2000);
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C10: DelayQueue — time-delayed elements
    // =========================================================================
    // CONCEPT: Elements can only be taken after their delay expires.
    //          Dequeued in delay order (shortest delay first), not insertion order.
    // RULE   : DelayQueue = elements available only after delay; use for
    //          scheduled retries, session expiry, rate limiting.
    static final class DelayedTask implements Delayed {
        private final String name;
        private final long readyAt; // nanoTime when task becomes available

        DelayedTask(String name, long delayMs) {
            this.name    = name;
            this.readyAt = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(delayMs);
        }

        @Override
        public long getDelay(TimeUnit unit) {
            return unit.convert(readyAt - System.nanoTime(), TimeUnit.NANOSECONDS);
        }

        @Override
        public int compareTo(Delayed other) {
            return Long.compare(this.getDelay(TimeUnit.NANOSECONDS),
                                other.getDelay(TimeUnit.NANOSECONDS));
        }

        @Override public String toString() { return name; }
    }

    static void c10_delayQueue() throws InterruptedException {
        System.out.println("\n--- C10: DelayQueue time-delayed elements ---");

        DelayQueue<DelayedTask> dq = new DelayQueue<>();
        long start = System.currentTimeMillis();

        dq.put(new DelayedTask("Task-300ms", 300));
        dq.put(new DelayedTask("Task-100ms", 100));
        dq.put(new DelayedTask("Task-200ms", 200));

        for (int i = 0; i < 3; i++) {
            DelayedTask t = dq.take(); // blocks until delay expires
            System.out.printf("took %-14s at ~%dms%n",
                    t, System.currentTimeMillis() - start);
        }
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C11: synchronizedList iteration trap
    // =========================================================================
    // CONCEPT: synchronizedList protects each individual method call, but an
    //          iterator spans multiple calls → window for ConcurrentModificationException.
    // WRONG  : iterate without external sync → CME possible
    // RIGHT  : synchronized(list) { for (Integer i : list) { ... } }
    // RULE   : synchronizedList protects individual methods; iterator spans
    //          multiple calls → must externally sync.
    static void c11_synchronizedListIterationTrap() throws InterruptedException {
        System.out.println("\n--- C11: synchronizedList iteration trap ---");

        List<Integer> list = Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < 100; i++) list.add(i);

        AtomicBoolean cmeDetected = new AtomicBoolean(false);
        CountDownLatch ready = new CountDownLatch(1);

        // Writer thread: keeps adding while reader iterates
        Thread writer = new Thread(() -> {
            try { ready.await(); } catch (InterruptedException ignored) {}
            for (int i = 100; i < 200; i++) {
                list.add(i);
                try { Thread.sleep(1); } catch (InterruptedException ignored) {}
            }
        }, "C11-Writer");

        // Reader thread — WRONG: iterates without external sync
        Thread reader = new Thread(() -> {
            ready.countDown();
            try {
                for (@SuppressWarnings("unused") Integer ignored : list) {    // NOT covered by synchronizedList's lock
                    Thread.sleep(1);
                }
            } catch (ConcurrentModificationException e) {
                cmeDetected.set(true);
                System.out.println("WRONG: ConcurrentModificationException caught"
                        + " (iteration not externally synced)");
            } catch (InterruptedException ignored) {}
        }, "C11-Reader");

        writer.start(); reader.start();
        writer.join(2000); reader.join(2000);

        if (!cmeDetected.get())
            System.out.println("WRONG: CME did not fire this run (timing-dependent)"
                    + " — but it CAN occur without external sync.");

        // RIGHT: externally synchronise on the list during iteration
        List<Integer> list2 = Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < 10; i++) list2.add(i);
        synchronized (list2) {          // RIGHT: holds list's intrinsic lock
            for (Integer item : list2) {
                // safe — writer would block trying to add
                @SuppressWarnings("unused")
                int ignored = item;
            }
        }
        System.out.println("RIGHT: synchronized(list) { for (...) } — safe iteration.");
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // C12: ConcurrentHashMap compute / merge — atomic read-modify-write
    // =========================================================================
    // CONCEPT: get + check + put is a compound op — racy.
    //          compute() and merge() are atomic read-modify-write operations.
    // RULE   : compute/merge = atomic read-modify-write; eliminates get-check-put
    //          race; use instead of lock + get + put.
    static void c12_concurrentHashMapComputeMerge() throws InterruptedException {
        System.out.println("\n--- C12: ConcurrentHashMap compute/merge ---");

        // Word-count simulation: 5 threads, 100 "words" each
        String[] words = {"apple", "banana", "cherry", "date", "elderberry"};
        ConcurrentHashMap<String, Integer> wordCount = new ConcurrentHashMap<>();

        ExecutorService pool = Executors.newFixedThreadPool(5);
        List<Future<?>> futures = new ArrayList<>();
        for (int t = 0; t < 5; t++) {
            futures.add(pool.submit(() -> {
                Random r = new Random();
                for (int i = 0; i < 100; i++) {
                    String word = words[r.nextInt(words.length)];
                    // merge: if absent put 1; else apply Integer::sum
                    wordCount.merge(word, 1, Integer::sum);
                }
            }));
        }
        for (Future<?> f : futures) { try { f.get(); } catch (Exception ignored) {} }
        pool.shutdown();

        int total = wordCount.values().stream().mapToInt(Integer::intValue).sum();
        System.out.println("Word counts (merge): " + wordCount);
        System.out.println("Total counted=" + total + " (expected 500, no lost updates)");

        // compute() equivalent
        ConcurrentHashMap<String, Integer> wordCount2 = new ConcurrentHashMap<>();
        for (String w : words)
            wordCount2.compute(w, (k, v) -> v == null ? 1 : v + 1);
        System.out.println("compute() demo (one pass): " + wordCount2);
        // RULE (see javadoc above method)
    }

    // =========================================================================
    // MAIN
    // =========================================================================
    public static void main(String[] args) throws Exception {
        System.out.println("\n═══ A — ATOMICS / VOLATILE / CAS ═══");
        a1_volatileNotAtomic();
        a2_atomicInteger();
        a3_atomicReference();
        a4_longAdderVsAtomicLong();
        a5_lockFreeStack();
        a6_abaProblem();
        a7_atomicIntegerArray();
        a8_atomicBoolean();
        a9_atomicLongVsSynchronized();
        a10_casRetryPattern();
        a11_volatileArrayTrap();
        a12_spinLock();
        a13_finalFieldsSafePublication();
        a14_lockSupport();

        System.out.println("\n═══ C — CONCURRENT COLLECTIONS ═══");
        c1_concurrentHashMapVsSynchronized();
        c2_copyOnWriteArrayList();
        c3_arrayBlockingQueue();
        c4_linkedBlockingQueueUnboundedRisk();
        c5_priorityBlockingQueue();
        c6_concurrentLinkedQueue();
        c7_concurrentSkipListMap();
        c8_computeIfAbsentAtomic();
        c9_synchronousQueueHandoff();
        c10_delayQueue();
        c11_synchronizedListIterationTrap();
        c12_concurrentHashMapComputeMerge();
    }
}
