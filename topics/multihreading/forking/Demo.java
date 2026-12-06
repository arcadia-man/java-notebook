package topics.multihreading.forking;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;
import java.util.stream.*;

public class Demo {

    // ─── RecursiveTask helper: parallel array sum ───
    static class SumTask extends RecursiveTask<Long> {
        private final int[] arr;
        private final int lo, hi;
        static final int THRESHOLD = 10_000;

        SumTask(int[] arr, int lo, int hi) {
            this.arr = arr;
            this.lo = lo;
            this.hi = hi;
        }

        @Override
        protected Long compute() {
            if (hi - lo <= THRESHOLD) {
                long s = 0;
                for (int i = lo; i < hi; i++)
                    s += arr[i];
                return s;
            }
            int mid = (lo + hi) >>> 1;
            SumTask left = new SumTask(arr, lo, mid);
            SumTask right = new SumTask(arr, mid, hi);
            left.fork(); // submit left to pool async
            return right.compute() + left.join(); // run right here, wait for left
        }
    }

    // ─── RecursiveAction helper: parallel array fill ───
    static class FillAction extends RecursiveAction {
        private final int[] arr;
        private final int lo, hi, value;
        static final int THRESHOLD = 10_000;

        FillAction(int[] arr, int lo, int hi, int value) {
            this.arr = arr;
            this.lo = lo;
            this.hi = hi;
            this.value = value;
        }

        @Override
        protected void compute() {
            if (hi - lo <= THRESHOLD) {
                Arrays.fill(arr, lo, hi, value);
                return;
            }
            int mid = (lo + hi) >>> 1;
            invokeAll(new FillAction(arr, lo, mid, value),
                    new FillAction(arr, mid, hi, value));
        }
    }

    // ══════════════════════════════════════════════════════
    // FORK / JOIN
    // ══════════════════════════════════════════════════════

    static void f1_recursiveTask() throws Exception {
        System.out.println("\n╔══ F1: RecursiveTask<V> (Java 7) — divide-and-conquer, returns value ══╗");
        // CONCEPT: split array in half recursively, fork left branch, compute right
        // here,
        // join left when ready. ForkJoinPool workers steal from each other's queues.
        int[] arr = new int[2_000_000];
        Arrays.fill(arr, 1); // expected sum = 2_000_000

        long fj;
        long fjMs;
        try (ForkJoinPool pool = new ForkJoinPool()) {
            long t = System.nanoTime();
            fj = pool.invoke(new SumTask(arr, 0, arr.length));
            fjMs = (System.nanoTime() - t) / 1_000_000;
        }

        long t = System.nanoTime();
        long seq = 0;
        for (int x : arr)
            seq += x;
        long seqMs = (System.nanoTime() - t) / 1_000_000;

        System.out.println("Expected:    2000000");
        System.out.println("ForkJoin:    " + fj + " in ~" + fjMs + "ms");
        System.out.println("Sequential:  " + seq + " in ~" + seqMs + "ms");
        System.out.println("[NOTE] left.fork()    = submit left to pool (async, returns immediately)");
        System.out.println("[NOTE] right.compute()= run right in THIS thread (not submitted to pool)");
        System.out.println("[NOTE] left.join()    = block until left result ready");
        System.out.println("[NOTE] Pattern: fork left → compute right → join left = maximizes parallelism");
        System.out.println("[RULE] RecursiveTask<V>: override compute(), return V. pool.invoke(task) to run.");
    }

    static void f2_recursiveAction() {
        System.out.println("\n╔══ F2: RecursiveAction (Java 7) — void, in-place side-effect tasks ══╗");
        // CONCEPT: RecursiveAction = no return value. Use for in-place array ops,
        // sorting, etc.
        int[] arr = new int[1_000_000];
        try (ForkJoinPool pool = new ForkJoinPool()) {
            pool.invoke(new FillAction(arr, 0, arr.length, 42));
        }
        System.out.println("arr[0]=" + arr[0] + "  arr[500000]=" + arr[500_000] + "  arr[999999]=" + arr[999_999]);
        System.out.println("[NOTE] invokeAll(left, right) = fork BOTH + join BOTH in one call");
        System.out.println("[NOTE] invokeAll is shorthand for: left.fork(); right.fork(); right.join(); left.join()");
        System.out.println(
                "[RULE] RecursiveAction: no return. invokeAll() for symmetric splits. Use for sort/fill/transform in-place.");
    }

    static void f3_wrongDirectCall() {
        System.out.println("\n╔══ F3: WRONG — calling compute() directly, bypassing pool ══╗");
        // PROBLEM: compute() is a regular method call — no pool involved.
        // When compute() internally calls left.fork(), that goes to commonPool.
        // But the CALLING thread is not a pool worker → it just blocks on left.join()
        // instead of stealing other tasks from the pool queue = wasted thread.
        int[] arr = new int[2_000_000];
        Arrays.fill(arr, 1);

        SumTask task = new SumTask(arr, 0, arr.length);
        long t = System.nanoTime();
        long result = task.compute(); // caller blocks on join() — not a FJP worker
        long ms = (System.nanoTime() - t) / 1_000_000;
        System.out.println("[WRONG] task.compute(): " + result + " in ~" + ms + "ms");
        System.out.println("        caller is NOT a pool worker → can't steal other tasks while waiting");

        long right;
        try (ForkJoinPool pool = new ForkJoinPool()) {
            t = System.nanoTime();
            right = pool.invoke(new SumTask(arr, 0, arr.length));
            ms = (System.nanoTime() - t) / 1_000_000;
        }
        System.out
                .println("[RIGHT] pool.invoke():  " + right + " in ~" + ms + "ms ← caller JOINS pool, can steal tasks");
        System.out.println(
                "[RULE] Always pool.invoke(task). Direct compute() = caller blocks idle. pool.invoke = caller becomes worker.");
    }

    static void f4_commonPoolVsCustom() throws Exception {
        System.out.println("\n╔══ F4: commonPool (Java 8) vs custom ForkJoinPool ══╗");
        // commonPool: JVM-wide shared pool. parallelism = available processors - 1.
        // NEVER call shutdown() on it — shared resource, shutdown() is a no-op.
        int[] arr = new int[1_000_000];
        Arrays.fill(arr, 1);

        System.out.println(
                "commonPool parallelism: " + ForkJoinPool.commonPool().getParallelism() + " (= CPU cores - 1)");
        long r1 = ForkJoinPool.commonPool().invoke(new SumTask(arr, 0, arr.length));
        System.out.println("commonPool result: " + r1);

        long r2;
        try (ForkJoinPool custom = new ForkJoinPool(2)) {
            r2 = custom.invoke(new SumTask(arr, 0, arr.length));
        }
        System.out.println("custom(2 threads): " + r2);

        System.out.println("[TRAP] commonPool.shutdown() compiles but does NOTHING — JVM ignores it");
        System.out.println("[TRAP] CompletableFuture.supplyAsync() ALSO uses commonPool by default");
        System.out.println(
                "[RULE] commonPool: general CPU tasks. Custom: isolation, blocking I/O tasks, specific thread count.");
    }

    static void f5_workStealingPool() throws Exception {
        System.out.println("\n╔══ F5: Executors.newWorkStealingPool (Java 8) — ForkJoin behind the scenes ══╗");
        // CONCEPT: work-stealing = idle workers steal tasks from BACK of busy workers'
        // deques
        // newWorkStealingPool wraps ForkJoinPool as ExecutorService
        // But: you submit Callable/Runnable, NOT RecursiveTask

        ExecutorService pool = Executors.newWorkStealingPool();
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            final int v = i;
            tasks.add(() -> v * v);
        }
        List<Future<Integer>> futures = pool.invokeAll(tasks);
        System.out.print("squares: ");
        for (Future<Integer> f : futures)
            System.out.print(f.get() + " ");
        System.out.println();
        pool.shutdown();

        System.out.println("[TRAP] newWorkStealingPool threads are DAEMON — JVM may exit before all tasks finish");
        System.out.println("[TRAP] order NOT guaranteed — work-stealing is non-deterministic");
        System.out.println("[NOTE] still suggested to prefer RecursiveTask for divide-conquer patterns");
        System.out.println(
                "[RULE] newWorkStealingPool: Callable-API over ForkJoin. For general parallel tasks, not divide-conquer.");
    }

    static void f6_thresholdMatters() throws Exception {
        System.out.println("\n╔══ F6: Threshold — key tuning knob, too small kills performance ══╗");
        // PROBLEM: each fork = task object + queue enqueue + possible thread context
        // switch
        // threshold=1 on 100k array = 100k tasks = fork overhead >> parallel benefit

        int[] arr = new int[100_000];
        Arrays.fill(arr, 1);

        class TinyTask extends RecursiveTask<Long> {
            int lo, hi;

            TinyTask(int lo, int hi) {
                this.lo = lo;
                this.hi = hi;
            }

            @Override
            protected Long compute() {
                if (hi - lo <= 1)
                    return (long) arr[lo]; // threshold=1 = max fork overhead
                int mid = (lo + hi) >>> 1;
                TinyTask l = new TinyTask(lo, mid);
                TinyTask r = new TinyTask(mid, hi);
                l.fork();
                return r.compute() + l.join();
            }
        }

        long t, goodMs, badMs;
        try (ForkJoinPool pool = new ForkJoinPool()) {
            // warm up JIT
            for (int w = 0; w < 2; w++) {
                pool.invoke(new SumTask(arr, 0, arr.length));
                pool.invoke(new TinyTask(0, arr.length));
            }

            t = System.nanoTime();
            pool.invoke(new SumTask(arr, 0, arr.length)); // threshold=10000 → ~10 tasks
            goodMs = (System.nanoTime() - t) / 1_000;

            t = System.nanoTime();
            pool.invoke(new TinyTask(0, arr.length)); // threshold=1 → 100000 tasks!
            badMs = (System.nanoTime() - t) / 1_000;
        }
        System.out.println("threshold=10000 (good): ~" + goodMs + "µs");
        System.out.println("threshold=1  (too small): ~" + badMs + "µs ← more tasks = more fork/join overhead");
        System.out.println(
                "[RULE] Threshold = biggest FJ tuning variable. Rule of thumb: 1000–10000 elements. Benchmark for your workload.");
    }

    // ══════════════════════════════════════════════════════
    // COMPLETABLE FUTURE
    // ══════════════════════════════════════════════════════

    static void cf1_whyFutureFails() throws Exception {
        System.out.println("\n╔══ CF1: WHY Future<T> (Java 5) is not enough ══╗");
        // PROBLEM: Future.get() is BLOCKING. Can't chain. Can't combine. Can't recover
        // inline.
        ExecutorService exec = Executors.newFixedThreadPool(2);

        Future<Integer> step1 = exec.submit(() -> 42);
        int userId = step1.get(); // BLOCK — main thread stops here, wasting it
        Future<String> step2 = exec.submit(() -> "user:" + userId);
        String name = step2.get(); // BLOCK again — we're sequential despite using threads!
        System.out.println("[Future chain] " + name);

        System.out.println("[PROBLEM 1] get() BLOCKS the calling thread — you submitted async work but still block");
        System.out.println("[PROBLEM 2] chaining = get result, start next Future = forced sequential");
        System.out.println("[PROBLEM 3] no inline error recovery — try/catch every get()");
        System.out.println("[PROBLEM 4] can't combine two Futures without blocking on both");
        System.out.println("[PROBLEM 5] can't add timeout to a chain stage");
        exec.shutdown();
        System.out.println("[RULE] Future = submit+block. CompletableFuture = submit+chain+combine+recover+timeout.");
    }

    static void cf2_supplyAsyncThenApply() throws Exception {
        System.out.println("\n╔══ CF2: supplyAsync + thenApply (Java 8) — async pipeline ══╗");
        // supplyAsync: start async task (default = ForkJoinPool.commonPool())
        // thenApply: transform result synchronously (like Stream.map, but for CF
        // stages)

        String result = CompletableFuture
                .supplyAsync(() -> 42) // stage 1: async, returns int
                .thenApply(id -> "User#" + id) // stage 2: sync transform int→String
                .thenApply(String::toUpperCase) // stage 3: sync transform String→String
                .get(); // only block here, at the end

        System.out.println("result: " + result); // USER#42
        System.out.println("[NOTE] supplyAsync default executor = ForkJoinPool.commonPool()");
        System.out.println("[NOTE] thenApply lambda runs in thread that completed previous stage (no new thread)");
        System.out.println("[NOTE] thenApplyAsync (with Async) = runs in commonPool (or given executor)");
        System.out.println("[RULE] supplyAsync→thenApply = async pipeline. Block ONCE at end with .get().");
    }

    static void cf3_thenCompose() throws Exception {
        System.out.println("\n╔══ CF3: thenCompose (Java 8) — flatMap, next step is also async ══╗");
        // PROBLEM: if the transform function returns a CompletableFuture,
        // thenApply wraps it: CF<CF<String>> — need .get().get() to unwrap

        // WRONG: thenApply with a CF-returning function = nested CF
        CompletableFuture<CompletableFuture<String>> nested = CompletableFuture
                .supplyAsync(() -> 42)
                .thenApply(id -> CompletableFuture.supplyAsync(() -> "User#" + id)); // CF<CF<String>>!
        System.out.println(
                "[WRONG] thenApply with CF-fn → type: " + nested.get().getClass().getSimpleName() + "<String>");
        System.out.println("        must call .get().get() to reach the String — ugly nesting");

        // RIGHT: thenCompose = flatMap, unwraps the inner CF
        String right = CompletableFuture
                .supplyAsync(() -> 42)
                .thenCompose(id -> CompletableFuture.supplyAsync(() -> "User#" + id)) // CF<String>
                .get(); // single .get()
        System.out.println("[RIGHT] thenCompose: '" + right + "' ← single .get(), no nesting");
        System.out.println(
                "[RULE] thenCompose = flatMap. Next step async (returns CF) → thenCompose. Sync transform → thenApply.");
    }

    static void cf4_thenCombine() throws Exception {
        System.out.println("\n╔══ CF4: thenCombine (Java 8) — two independent tasks, merge when both done ══╗");
        // CONCEPT: A and B run in parallel. When BOTH complete, BiFunction merges
        // results.
        // PROBLEM with sequential Future: step1.get() → step2 → both block calling
        // thread

        long start = System.nanoTime();
        CompletableFuture<String> user = CompletableFuture.supplyAsync(() -> "Alice");
        CompletableFuture<Integer> score = CompletableFuture.supplyAsync(() -> 95);

        String result = user.thenCombine(score, (u, s) -> u + " scored " + s).get();
        long ms = (System.nanoTime() - start) / 1_000_000;
        System.out.println("combined: " + result + " in ~" + ms + "ms (ran in parallel)");
        System.out.println("[NOTE] both CFs start immediately — parallel, not sequential");
        System.out.println("[NOTE] BiFunction receives (userResult, scoreResult) when BOTH complete");
        System.out.println(
                "[RULE] thenCombine: 2 independent CFs run parallel, merge via BiFunction. Time = slowest one.");
    }

    static void cf5_allOfAnyOf() throws Exception {
        System.out.println("\n╔══ CF5: allOf / anyOf (Java 8) — N parallel tasks ══╗");

        // allOf: wait for ALL N tasks
        List<CompletableFuture<String>> apiFutures = Arrays.asList(
                CompletableFuture.supplyAsync(() -> "API-1 result"),
                CompletableFuture.supplyAsync(() -> "API-2 result"),
                CompletableFuture.supplyAsync(() -> "API-3 result"));
        CompletableFuture.allOf(apiFutures.toArray(new CompletableFuture[0]))
                .thenRun(() -> {
                    List<String> results = apiFutures.stream()
                            .map(CompletableFuture::join)
                            .collect(Collectors.toList());
                    System.out.println("[allOf] all results: " + results);
                }).get();

        // anyOf: first one wins
        Object first = CompletableFuture.anyOf(
                CompletableFuture.supplyAsync(() -> "fast"),
                CompletableFuture.supplyAsync(() -> "slow")).get();
        System.out.println("[anyOf] first: " + first);

        System.out.println("[TRAP] allOf returns CF<Void> — must .join() on each original CF to get values");
        System.out.println("[TRAP] anyOf returns CF<Object> — result is untyped, cast needed");
        System.out
                .println("[RULE] allOf=wait-all. anyOf=first-wins. Combine with thenRun/thenApply to collect results.");
    }

    static void cf6_errorHandling() throws Exception {
        System.out.println("\n╔══ CF6: exceptionally / handle (Java 8) — inline error recovery ══╗");

        // WRONG: no recovery. Exception bubbles up as ExecutionException at .get()
        try {
            CompletableFuture.<String>supplyAsync(() -> {
                throw new RuntimeException("DB down");
            })
                    .get();
        } catch (ExecutionException e) {
            System.out.println("[WRONG] get() throws ExecutionException wrapping: " + e.getCause().getMessage());
        }

        // exceptionally: runs ONLY on failure, provides fallback
        String fallback = CompletableFuture.<String>supplyAsync(() -> {
            throw new RuntimeException("DB down");
        })
                .exceptionally(ex -> "fallback: " + ex.getMessage())
                .get();
        System.out.println("[exceptionally] " + fallback);

        // handle: BiFunction(result, exception) — runs on BOTH success AND failure
        String ok = CompletableFuture.supplyAsync(() -> "live data")
                .handle((val, ex) -> ex != null ? "ERROR: " + ex.getMessage() : "OK: " + val)
                .get();
        System.out.println("[handle success] " + ok);

        String err = CompletableFuture.<String>supplyAsync(() -> {
            throw new RuntimeException("timeout");
        })
                .handle((val, ex) -> ex != null ? "ERROR: " + ex.getMessage() : "OK: " + val)
                .get();
        System.out.println("[handle failure] " + err);

        System.out.println(
                "[RULE] exceptionally=fallback-only (error path). handle(val,ex)=always runs both paths. Use handle when need both.");
    }

    static void cf7_customExecutor() throws Exception {
        System.out.println("\n╔══ CF7: Custom executor — I/O tasks must not use commonPool ══╗");
        // PROBLEM: commonPool shared by ForkJoin AND CompletableFuture.
        // Blocking I/O tasks occupy pool workers → CPU-bound tasks can't run =
        // starvation.
        // SOLUTION: supply your own ExecutorService for I/O-heavy stages

        ExecutorService ioPool = Executors.newFixedThreadPool(10,
                r -> {
                    Thread t = new Thread(r, "io-worker");
                    t.setDaemon(true);
                    return t;
                });

        String result = CompletableFuture
                .supplyAsync(() -> "db-result", ioPool) // explicitly on ioPool
                .thenApplyAsync(String::toUpperCase, ioPool) // async transform also on ioPool
                .thenApply(s -> "[" + s + "]") // no executor = inline, no new thread
                .get();

        System.out.println("[custom executor] " + result);
        System.out.println("[NOTE] thenApply    (no Async) = inline in whatever thread completed prior stage");
        System.out.println("[NOTE] thenApplyAsync (Async)  = commonPool or supplied executor");
        ioPool.shutdown();
        System.out.println("[RULE] I/O stages → dedicated pool. CPU stages → commonPool. Never mix in same pool.");
    }

    static void cf8_parallelApiCalls() throws Exception {
        System.out.println("\n╔══ CF8: Real pattern — parallel API/DB calls, merge results ══╗");
        // CLASSIC: dashboard page needs user + orders + config simultaneously
        // Sequential Future: 3 × T ms = 3T total
        // Parallel CF: max(T, T, T) = T total

        ExecutorService pool = Executors.newFixedThreadPool(3);
        long start = System.nanoTime();

        CompletableFuture<String> userF = CompletableFuture.supplyAsync(() -> "User:Alice", pool);
        CompletableFuture<String> orderF = CompletableFuture.supplyAsync(() -> "Order:#123", pool);
        CompletableFuture<String> configF = CompletableFuture.supplyAsync(() -> "Theme:dark", pool);

        String combined = CompletableFuture
                .allOf(userF, orderF, configF)
                .thenApply(v -> userF.join() + " | " + orderF.join() + " | " + configF.join())
                .get();

        System.out.println("result: " + combined);
        System.out.println("time:   ~" + (System.nanoTime() - start) / 1_000_000 + "ms (all parallel)");
        pool.shutdown();
        System.out.println("[PATTERN] allOf(A,B,C).thenApply(v→A.join()+B.join()+C.join())");
        System.out.println(
                "[RULE] Parallel CF: kick all tasks, allOf().thenApply() to collect. Time = slowest task, not sum.");
    }

    // ══════════════════════════════════════════════════════
    // THREAD LOCAL
    // ══════════════════════════════════════════════════════

    static void tl1_perThreadVariable() throws Exception {
        System.out.println("\n╔══ TL1: ThreadLocal (Java 1.2) — per-thread isolated copy ══╗");
        // PROBLEM: shared field = race condition. local var = lost when thread returns.
        // ThreadLocal: every thread has its OWN independently managed copy.
        // Common use: request ID, SecurityContext, DB connection, user session.

        ThreadLocal<String> reqId = ThreadLocal.withInitial(() -> "no-request");

        Thread a = new Thread(() -> {
            reqId.set("req-A");
            System.out.println("[thread-a] sees: " + reqId.get());
            reqId.remove(); // clean up
        }, "thread-a");

        Thread b = new Thread(() -> {
            reqId.set("req-B");
            System.out.println("[thread-b] sees: " + reqId.get());
            reqId.remove();
        }, "thread-b");

        a.start();
        b.start();
        a.join();
        b.join();

        System.out.println("[main]     sees: " + reqId.get() + " ← main has its own copy, untouched by a or b");
        reqId.remove();

        // local variable vs ThreadLocal: key difference
        System.out.println("[local var] scope = stack frame of ONE thread. Inaccessible from spawned threads.");
        System.out.println("[ThreadLocal] scope = thread lifetime, accessible anywhere that thread runs.");
        System.out.println(
                "[RULE] ThreadLocal: each thread = own value. No sync needed. withInitial for default. Always remove().");
    }

    static void tl2_threadPoolMemoryLeak() throws Exception {
        System.out.println("\n╔══ TL2: ThreadLocal memory leak — thread pool reuses threads ══╗");
        // PROBLEM: pool reuses threads. If task-1 sets ThreadLocal and doesn't
        // remove(),
        // the SAME thread picks up task-2 and sees task-1's stale value.
        // This causes: data leak, wrong behavior, memory leak (entries accumulate in
        // ThreadLocalMap).

        ThreadLocal<String> ctx = new ThreadLocal<>();
        ExecutorService pool = Executors.newFixedThreadPool(1); // 1 thread, forces reuse

        // Task-1: sets value, forgets to remove
        pool.submit(() -> {
            ctx.set("user=Alice/secret");
            System.out.println("[task-1] set: " + ctx.get());
            // BUG: forgot ctx.remove()
        }).get();

        // Task-2: DIFFERENT request, same thread → sees task-1's data!
        pool.submit(() -> {
            System.out.println("[task-2 WRONG] sees task-1 data: " + ctx.get()); // user=Alice/secret ← leaked!
        }).get();

        // RIGHT: always remove in finally block
        pool.submit(() -> {
            ctx.set("user=Bob/data");
            try {
                System.out.println("[task-3 RIGHT] " + ctx.get());
            } finally {
                ctx.remove(); // guaranteed cleanup even on exception
            }
        }).get();

        pool.submit(() -> {
            System.out.println("[task-4] clean: " + ctx.get()); // null — properly cleaned
        }).get();

        pool.shutdown();
        System.out.println("[TRAP] InheritableThreadLocal: child threads inherit parent's value — also leaks in pools");
        System.out.println("[RULE] Thread pool = thread reuse = ThreadLocal persists. ALWAYS ctx.remove() in finally.");
    }

    // ══════════════════════════════════════════════════════
    // VIRTUAL THREADS (Java 21)
    // ══════════════════════════════════════════════════════

    static void vt1_platformThreadCost() throws Exception {
        System.out.println("\n╔══ VT1: Platform thread (Java 1.0) — JVM thread = OS thread (1:1) ══╗");
        // CONCEPT: each Thread = 1 OS thread. OS allocates ~1MB stack. Context switch =
        // expensive.
        // PROBLEM: web app serving 10k requests = 10k threads = OS breaks.
        // "Fix" = thread pool. But I/O still BLOCKS the OS thread → thread idle,
        // wasted.

        int n = 2_000;
        long start = System.nanoTime();
        List<Thread> ts = new ArrayList<>();
        AtomicInteger done = new AtomicInteger();
        for (int i = 0; i < n; i++) {
            Thread t = new Thread(done::incrementAndGet);
            ts.add(t);
            t.start();
        }
        for (Thread t : ts)
            t.join();
        System.out.println(
                n + " platform threads: done=" + done + " in ~" + (System.nanoTime() - start) / 1_000_000 + "ms");
        System.out.println("[NOTE] each platform thread → 1 OS thread. Stack ~1MB. OS limit: ~thousands.");
        System.out.println("[PROBLEM] I/O blocks OS thread. Thread sits idle. Throughput limited by thread count.");
        System.out.println(
                "[RULE] Platform threads: expensive, limited. Thread pool fixes unbounded creation. Not I/O blocking.");
    }

    static void vt2_virtualThreadBasics() throws Exception {
        System.out.println("\n╔══ VT2: Virtual Thread (Java 21) — M:N model, JVM parks on I/O ══╗");
        // CONCEPT: virtual threads managed by JVM, not OS. Many VTs → few OS carrier
        // threads.
        // When VT blocks on I/O: JVM PARKS it (saves to heap), OS thread picks another
        // VT.
        // Stack stored on heap (small, grows dynamically) → millions of VTs possible.
        // Virtual threads are DAEMON by default — JVM doesn't wait for them on exit.

        // TRAP: Thread.startVirtualThread / Thread.ofVirtual().start() — main does NOT
        // wait
        Thread vt = Thread.ofVirtual().name("my-vt")
                .start(() -> System.out.println("[vt basic] isVirtual=" + Thread.currentThread().isVirtual()));
        vt.join(); // must join explicitly — virtual thread is daemon, JVM won't wait

        System.out.println("[isDaemon] " + vt.isDaemon() + " ← true: JVM exits without waiting for daemon threads");

        int n = 50_000;
        long start = System.nanoTime();
        List<Thread> vts = new ArrayList<>();
        AtomicInteger done = new AtomicInteger();
        for (int i = 0; i < n; i++) {
            Thread t = Thread.ofVirtual().start(done::incrementAndGet);
            vts.add(t);
        }
        for (Thread t : vts)
            t.join();
        System.out.println(
                n + " virtual threads: done=" + done + " in ~" + (System.nanoTime() - start) / 1_000_000 + "ms");
        System.out
                .println("[RULE] Virtual threads: heap-backed, daemon, cheap. Must join() manually. isVirtual()=true.");
    }

    static void vt3_virtualThreadExecutor() throws Exception {
        System.out.println("\n╔══ VT3: newVirtualThreadPerTaskExecutor (Java 21) — preferred API ══╗");
        // WHY preferred over Thread.ofVirtual():
        // - Familiar ExecutorService API (submit/Future)
        // - try-with-resources: exec.close() = wait for all tasks then shutdown
        // - No manual join() per task
        // - 1 virtual thread per submitted task — no pool size limit

        List<Future<String>> futures;
        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            futures = new ArrayList<>();
            for (int i = 1; i <= 5; i++) {
                final int id = i;
                futures.add(exec.submit(() -> "task-" + id + " | isVirtual=" + Thread.currentThread().isVirtual()));
            }
        } // exec.close() here: waits for ALL submitted tasks, then shuts down

        for (Future<String> f : futures)
            System.out.println("[vt-exec] " + f.get());

        System.out
                .println("[NOTE] try-with-resources on ExecutorService: waits for all tasks (Java 19+ AutoCloseable)");
        System.out.println("[NOTE] no pool size — submit 1M tasks = 1M virtual threads (JVM manages scheduling)");
        System.out.println(
                "[RULE] newVirtualThreadPerTaskExecutor: preferred for I/O-bound code. try-with-resources pattern.");
    }

    static void vt4_ioVsCpuBound() throws Exception {
        System.out.println("\n╔══ VT4: Virtual threads = I/O-bound win, CPU-bound no gain ══╗");
        // I/O-bound: thread mostly waits. VT parks → OS thread free → handles more VTs.
        // Result: much higher throughput with same OS resources.
        // CPU-bound: thread always computing. VT still needs OS thread. No extra
        // parallelism.
        // Use ForkJoinPool with platform threads for CPU-bound work.

        int tasks = 5_000;
        AtomicInteger counter = new AtomicInteger();

        counter.set(0);
        long start = System.nanoTime();
        try (ExecutorService vExec = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> fs = new ArrayList<>();
            for (int i = 0; i < tasks; i++)
                fs.add(vExec.submit(counter::incrementAndGet));
            for (Future<?> f : fs)
                f.get();
        }
        long vtMs = (System.nanoTime() - start) / 1_000_000;

        counter.set(0);
        start = System.nanoTime();
        ExecutorService pExec = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors());
        List<Future<?>> fs2 = new ArrayList<>();
        for (int i = 0; i < tasks; i++)
            fs2.add(pExec.submit(counter::incrementAndGet));
        for (Future<?> f : fs2)
            f.get();
        pExec.shutdown();
        long ptMs = (System.nanoTime() - start) / 1_000_000;

        System.out.println(tasks + " tasks — virtualThread: ~" + vtMs + "ms  platformFixed: ~" + ptMs + "ms");
        System.out.println("[I/O use case] DB queries, HTTP calls, file reads → virtual threads = more throughput");
        System.out.println("[CPU use case] math, image processing, sorting → ForkJoinPool, not virtual threads");
        System.out.println("[TRAP] synchronized block PINS virtual thread to carrier OS thread → defeats parking!");
        System.out.println("       [FIX] replace synchronized with ReentrantLock in virtual-thread code");
        System.out.println(
                "[TRAP] ThreadLocal in virtual threads: millions of VTs = millions of TL entries = heap pressure");
        System.out.println(
                "[RULE] Virtual threads = I/O throughput. CPU-bound → ForkJoinPool. synchronized → ReentrantLock.");
    }

    // ══════════════════════════════════════════════════════
    // FORK / JOIN (continued)
    // ══════════════════════════════════════════════════════

    static void f7_recursiveTaskWithList() throws Exception {
        System.out.println("\n╔══ F7: RecursiveTask with List — split List, not just arrays ══╗");
        // CONCEPT: FJ works on ANY splittable structure. List.subList() = zero-copy
        // split view.
        // Same pattern: files in directory, DB rows, tree nodes, anything countable.

        List<String> words = new ArrayList<>();
        for (int i = 0; i < 500_000; i++)
            words.add("word" + i);

        class WordLengthTask extends RecursiveTask<Long> {
            private final List<String> list;

            WordLengthTask(List<String> list) {
                this.list = list;
            }

            @Override
            protected Long compute() {
                if (list.size() <= 10_000) {
                    long sum = 0;
                    for (String s : list)
                        sum += s.length();
                    return sum;
                }
                int mid = list.size() / 2;
                WordLengthTask left = new WordLengthTask(list.subList(0, mid));
                WordLengthTask right = new WordLengthTask(list.subList(mid, list.size()));
                left.fork();
                return right.compute() + left.join();
            }
        }

        long result;
        try (ForkJoinPool pool = new ForkJoinPool()) {
            result = pool.invoke(new WordLengthTask(words));
        }
        System.out.println("total char count: " + result);
        System.out.println("[NOTE] List.subList(0,mid) is a VIEW — no copy, no memory overhead for splitting");
        System.out.println("[NOTE] Same pattern: dirs(0..N/2) + dirs(N/2..N), rows(0..mid) + rows(mid..N)");
        System.out.println("[RULE] FJ not just for arrays. Any subList/sub-range splittable works. subList=zero-copy.");
    }

    static long fibIterative(int n) {
        if (n <= 1)
            return n;
        long a = 0, b = 1;
        for (int i = 2; i <= n; i++) {
            long c = a + b;
            a = b;
            b = c;
        }
        return b;
    }

    static void f8_fibonacciWrongUse() throws Exception {
        System.out.println("\n╔══ F8: Fibonacci with ForkJoin — why FJ is wrong for pure recursion ══╗");
        // PROBLEM: naive recursive fibonacci has OVERLAPPING subproblems
        // fib(10) → fib(9) + fib(8)
        // fib(9) → fib(8) + fib(7) ← fib(8) computed TWICE, redundant forks
        // FJ designed for INDEPENDENT tasks. Overlapping = exponential wasted work.

        class FibTask extends RecursiveTask<Long> {
            private final int n;

            FibTask(int n) {
                this.n = n;
            }

            @Override
            protected Long compute() {
                if (n <= 1)
                    return (long) n;
                FibTask left = new FibTask(n - 1);
                FibTask right = new FibTask(n - 2);
                left.fork();
                return right.compute() + left.join();
            }
        }

        try (ForkJoinPool pool = new ForkJoinPool()) {
            long t = System.nanoTime();
            long fj = pool.invoke(new FibTask(30));
            long fjUs = (System.nanoTime() - t) / 1_000;

            t = System.nanoTime();
            long seq = fibIterative(30);
            long seqUs = (System.nanoTime() - t) / 1_000;

            System.out.println("fib(30) ForkJoin:   " + fj + " in ~" + fjUs + "µs ← 2^30 tasks, massive overhead");
            System.out.println("fib(30) iterative:  " + seq + " in ~" + seqUs + "µs ← 30 steps, trivial");
        }
        System.out.println("[WRONG] FJ fibonacci: exponential task explosion, redundant subproblem computation");
        System.out.println(
                "[RIGHT] Fibonacci → iteration or DP (memoization). FJ for INDEPENDENT, non-overlapping work.");
        System.out.println(
                "[RULE] FJ = independent large subtasks (sum, sort, fill). NOT for overlapping recursion. Use DP there.");
    }

    static void f9_parallelStreamVsForkJoin() throws Exception {
        System.out.println("\n╔══ F9: parallelStream (Java 8) secretly uses ForkJoinPool.commonPool() ══╗");
        // CONCEPT: list.parallelStream() splits work into ForkJoinTask and submits to
        // commonPool
        // TRAP: your FJ tasks + parallelStream in same program compete for the SAME
        // commonPool workers
        // FIX: wrap parallelStream in custom ForkJoinPool.submit() to isolate it

        List<Integer> numbers = new ArrayList<>();
        for (int i = 1; i <= 1_000_000; i++)
            numbers.add(i);

        long t = System.nanoTime();
        long parSum = numbers.parallelStream().mapToLong(Integer::longValue).sum();
        long parMs = (System.nanoTime() - t) / 1_000_000;

        t = System.nanoTime();
        long seqSum = numbers.stream().mapToLong(Integer::longValue).sum();
        long seqMs = (System.nanoTime() - t) / 1_000_000;

        System.out.println("parallelStream: " + parSum + " in ~" + parMs + "ms");
        System.out.println("stream:         " + seqSum + " in ~" + seqMs + "ms");

        // ISOLATION: run parallelStream inside a custom pool so it doesn't touch
        // commonPool
        try (ForkJoinPool isolated = new ForkJoinPool(2)) {
            long isolatedSum = isolated.submit(
                    () -> numbers.parallelStream().mapToLong(Integer::longValue).sum()).get();
            System.out.println("isolated(2-thread): " + isolatedSum + " ← uses isolated pool, not commonPool");
        }

        System.out.println("[TRAP] parallelStream + FJ tasks in same app fight for commonPool → starvation");
        System.out.println("[FIX] pool.submit(() -> list.parallelStream()...) inside custom ForkJoinPool");
        System.out.println(
                "[RULE] parallelStream = implicit FJ commonPool. Isolate with custom ForkJoinPool.submit() when needed.");
    }

    // ══════════════════════════════════════════════════════
    // COMPLETABLE FUTURE (continued)
    // ══════════════════════════════════════════════════════

    static void cf9_thenAcceptThenRun() throws Exception {
        System.out.println("\n╔══ CF9: thenAccept / thenRun (Java 8) — side effects, no return ══╗");
        // thenApply: T → U (transform, returns CF<U>)
        // thenAccept: T → void (consume result, returns CF<Void>) — side effect with
        // result
        // thenRun: () → void (no input, returns CF<Void>) — side effect after
        // completion

        CompletableFuture.supplyAsync(() -> "order-#123")
                .thenAccept(id -> System.out.println("[thenAccept] saving order: " + id)) // has id
                .get(); // CF<Void>

        CompletableFuture.supplyAsync(() -> "payment processed")
                .thenRun(() -> System.out.println("[thenRun] email sent (no result needed)")) // no input
                .get();

        // Chain: fetch → transform → consume → act
        CompletableFuture.supplyAsync(() -> 42)
                .thenApply(id -> "user:" + id) // CF<String>
                .thenAccept(u -> System.out.println("[chain thenAccept] " + u)) // CF<Void>
                .thenRun(() -> System.out.println("[chain thenRun] pipeline complete")) // CF<Void>
                .get();

        System.out.println("[NOTE] thenAccept/thenRun both return CF<Void> — can't pass values forward after them");
        System.out.println("[NOTE] Use at END of pipeline for logging, saving, notifying");
        System.out.println("[RULE] thenApply=transform. thenAccept=consume result. thenRun=act on completion.");
    }

    static void cf10_timeout() throws Exception {
        System.out.println("\n╔══ CF10: orTimeout / completeOnTimeout (Java 9) ══╗");
        // PROBLEM: CF.get(timeout) throws on caller side but stage keeps running
        // Java 9 adds timeout DIRECTLY on the CF, in the pipeline

        // orTimeout: if not completed in N ms → complete EXCEPTIONALLY with
        // TimeoutException
        try {
            CompletableFuture.<String>supplyAsync(() -> {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return "late";
            })
                    .orTimeout(50, TimeUnit.MILLISECONDS)
                    .get();
        } catch (ExecutionException e) {
            System.out.println("[orTimeout] after 50ms → " + e.getCause().getClass().getSimpleName()); // TimeoutException
        }

        // completeOnTimeout: if not completed in N ms → complete with FALLBACK (no
        // exception)
        String result = CompletableFuture.<String>supplyAsync(() -> {
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "late";
        })
                .completeOnTimeout("fallback-cached-value", 50, TimeUnit.MILLISECONDS)
                .get();
        System.out.println("[completeOnTimeout] after 50ms → " + result);

        System.out.println("[NOTE] orTimeout adds TimeoutException to error path — handle with exceptionally/handle");
        System.out.println("[NOTE] completeOnTimeout is silent — graceful degradation without exception");
        System.out
                .println("[RULE] orTimeout=fail-fast on timeout. completeOnTimeout=fallback-on-timeout. Both Java 9+.");
    }

    static void cf11_preResolvedFutures() throws Exception {
        System.out.println("\n╔══ CF11: completedFuture / failedFuture — pre-resolved CFs ══╗");
        // Use case 1: cache hit → no async needed, wrap in CF to match return type
        // Use case 2: test stubs — mock async method without actual thread
        // Use case 3: error propagation — already know it failed, skip computation

        // completedFuture: already done, no thread created
        String cached = CompletableFuture.completedFuture("cached-data").get();
        System.out.println("[completedFuture] " + cached + " ← no thread, instant");

        // failedFuture (Java 9): already failed with exception
        try {
            CompletableFuture.<String>failedFuture(new RuntimeException("record not found")).get();
        } catch (ExecutionException e) {
            System.out.println("[failedFuture] " + e.getCause().getMessage());
        }

        // Conditional async pattern: return from cache or fetch async
        Map<Integer, String> cache = new HashMap<>();
        cache.put(1, "Alice");
        int userId = 1;

        CompletableFuture<String> userF = cache.containsKey(userId)
                ? CompletableFuture.completedFuture(cache.get(userId)) // instant
                : CompletableFuture.supplyAsync(() -> "fetched-from-db"); // async

        System.out.println("[conditional] " + userF.get() + " ← from cache, no thread spawned");
        System.out.println(
                "[RULE] completedFuture: cache hits, test stubs, defaults. failedFuture: known-error propagation.");
    }

    // ══════════════════════════════════════════════════════
    // THREAD LOCAL (continued)
    // ══════════════════════════════════════════════════════

    static void tl3_inheritableThreadLocal() throws Exception {
        System.out.println("\n╔══ TL3: InheritableThreadLocal (Java 1.2) — child inherits parent value at spawn ══╗");
        // CONCEPT: when parent calls new Thread(), child gets a COPY of parent's
        // InheritableThreadLocal
        // TRAP: thread pool reuses threads that were NOT spawned from your context → no
        // inheritance

        InheritableThreadLocal<String> traceId = new InheritableThreadLocal<>();

        // STEP 1: create pool FIRST and warm it up — its internal thread exists before
        // traceId is set
        ExecutorService pool = Executors.newFixedThreadPool(1);
        pool.submit(() -> {
        }).get(); // warm-up: forces the pool thread to be created now

        // STEP 2: set traceId on main thread AFTER pool thread already exists
        traceId.set("trace-abc-123");
        System.out.println("[parent] traceId: " + traceId.get());

        // STEP 3: new Thread() spawned AFTER the set → inherits value correctly
        Thread child = new Thread(() -> {
            System.out.println("[new-child] inherited: " + traceId.get()); // trace-abc-123
            traceId.set("child-modified");
            System.out.println("[new-child] after set: " + traceId.get());
        });
        child.start();
        child.join();
        System.out.println("[parent-after-child] " + traceId.get() + " ← parent unaffected by child.set()");

        // STEP 4: pool thread was created BEFORE traceId.set() → never inherited → sees
        // null
        pool.submit(() -> {
            System.out.println("[pool-thread TRAP] traceId: " + traceId.get()
                    + " ← null, pool thread was created before traceId was set, so it never inherited the value");
        }).get();
        pool.shutdown();
        traceId.remove();

        System.out.println("[NOTE] Java 21 ScopedValue is the recommended replacement in virtual-thread world");
        System.out.println(
                "[RULE] InheritableThreadLocal: new Thread() inherits. Pool threads do NOT. ScopedValue for VT.");
    }

    // ══════════════════════════════════════════════════════
    // VIRTUAL THREADS (continued)
    // ══════════════════════════════════════════════════════

    static void vt5_synchronizedPinning() throws Exception {
        System.out.println("\n╔══ VT5: synchronized PINS virtual thread — use ReentrantLock instead ══╗");
        // PROBLEM: when a VT enters a synchronized block, JVM PINS it to its carrier OS
        // thread.
        // Carrier can't run other VTs while pinned → defeats parking, kills throughput.
        // Two pinning causes: (1) synchronized, (2) native/JNI method calls.
        // FIX: ReentrantLock doesn't pin — VT parks while waiting, carrier is free.

        int tasks = 200;
        AtomicLong counter = new AtomicLong();
        Object lock = new Object();

        // WRONG: synchronized in VT code
        counter.set(0);
        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> fs = new ArrayList<>();
            for (int i = 0; i < tasks; i++) {
                fs.add(exec.submit(() -> {
                    synchronized (lock) { // PINS the VT to carrier OS thread!
                        counter.incrementAndGet();
                    }
                }));
            }
            for (Future<?> f : fs)
                f.get();
        }
        System.out.println("[synchronized WRONG] counter=" + counter + " (correct count but pins carrier)");

        // RIGHT: ReentrantLock — VT parks while waiting, carrier picks up other VTs
        counter.set(0);
        ReentrantLock rl = new ReentrantLock();
        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> fs = new ArrayList<>();
            for (int i = 0; i < tasks; i++) {
                fs.add(exec.submit(() -> {
                    rl.lock();
                    try {
                        counter.incrementAndGet();
                    } finally {
                        rl.unlock();
                    }
                }));
            }
            for (Future<?> f : fs)
                f.get();
        }
        System.out
                .println("[ReentrantLock RIGHT] counter=" + counter + " ← VT parks while waiting, carrier stays free");

        System.out.println("[NOTE] Detect pinning: -Djdk.tracePinnedThreads=full prints pinning stack traces");
        System.out.println("[NOTE] AtomicLong / LongAdder: no locking, no pinning — always safe in VTs");
        System.out.println(
                "[RULE] Virtual thread code: synchronized → ReentrantLock. Pinning = carrier blocked = no VT benefit.");
    }

    // ══════════════════════════════════════════════════════
    // INTERVIEW
    // ══════════════════════════════════════════════════════

    static void i1_versionTimeline() {
        System.out.println("\n╔══ I1: Java Concurrency — version timeline ══╗");
        System.out.println("Java 1.0 (1996):");
        System.out.println("  Thread, Runnable, synchronized, wait/notify/notifyAll");
        System.out.println("  ThreadLocal, InheritableThreadLocal");
        System.out.println("  ← raw OS threads, no pool, no future, manual everything");
        System.out.println();
        System.out.println("Java 5 (2004) ← FIRST MAJOR ADDITION:");
        System.out.println("  Executor, ExecutorService, ThreadPoolExecutor, ScheduledExecutorService");
        System.out.println("  Callable<V>, Future<V>, FutureTask<V>");
        System.out.println("  ReentrantLock, ReentrantReadWriteLock, Condition");
        System.out.println("  Semaphore, CountDownLatch, CyclicBarrier, Exchanger");
        System.out.println("  AtomicInteger/Long/Reference/Boolean");
        System.out.println("  ConcurrentHashMap, CopyOnWriteArrayList, BlockingQueue, PriorityBlockingQueue");
        System.out.println("  ← java.util.concurrent born");
        System.out.println();
        System.out.println("Java 7 (2011):");
        System.out.println("  ForkJoinPool, ForkJoinTask<V>, RecursiveTask<V>, RecursiveAction");
        System.out.println("  Phaser (flexible CyclicBarrier/CountDownLatch hybrid)");
        System.out.println("  ← divide-and-conquer parallel algorithms");
        System.out.println();
        System.out.println("Java 8 (2014) ← SECOND MAJOR ADDITION:");
        System.out.println("  CompletableFuture<T>, CompletionStage<T>");
        System.out.println("  parallelStream() — uses FJ commonPool internally");
        System.out.println("  LongAdder, LongAccumulator — better than AtomicLong under high contention");
        System.out.println("  StampedLock — optimistic reads");
        System.out.println("  ← async pipelines + parallel streams");
        System.out.println();
        System.out.println("Java 9 (2017):");
        System.out.println("  CompletableFuture: orTimeout, completeOnTimeout, failedFuture, copy()");
        System.out.println("  Flow API (Reactive Streams: Publisher/Subscriber/Processor/Subscription)");
        System.out.println();
        System.out.println("Java 19-20 (2022-23) — PREVIEW:");
        System.out.println("  Virtual Threads (preview)");
        System.out.println("  Structured Concurrency (incubator)");
        System.out.println("  ScopedValue (incubator) — ThreadLocal replacement for VT world");
        System.out.println();
        System.out.println("Java 21 (2023) ← THIRD MAJOR ADDITION:");
        System.out.println("  Virtual Threads STABLE — Thread.ofVirtual(), newVirtualThreadPerTaskExecutor()");
        System.out.println("  SequencedCollection (not concurrency but key collections change)");
        System.out.println();
        System.out.println("Java 24 (2024):");
        System.out.println("  Structured Concurrency STABLE");
        System.out.println("  ScopedValue STABLE — use instead of ThreadLocal in VT code");
    }

    static void i2_decisionGuide() {
        System.out.println("\n╔══ I2: Which concurrency tool — complete decision guide ══╗");
        System.out.println("NEED                                             → USE");
        System.out.println("─────────────────────────────────────────────────────────────────────");
        System.out.println("Fire-and-forget async, no result                 → executor.execute(runnable)");
        System.out.println("Async task, need result, simple                  → executor.submit(callable) → Future");
        System.out.println("Async pipeline (chain transforms)                → CF.supplyAsync().thenApply()...");
        System.out.println("Two parallel tasks, merge result                 → CF.thenCombine(CF, BiFunction)");
        System.out.println("N parallel tasks, wait ALL                       → CF.allOf(...).thenApply(...)");
        System.out.println("N parallel tasks, first wins                     → CF.anyOf(...)");
        System.out.println("Async with error recovery                        → CF.exceptionally() / CF.handle()");
        System.out.println("Async with timeout                               → CF.orTimeout / completeOnTimeout");
        System.out.println("CPU-bound, divide-and-conquer (sum, sort, count) → ForkJoinPool + RecursiveTask<V>");
        System.out.println("CPU-bound, in-place parallel (fill, transform)   → ForkJoinPool + RecursiveAction");
        System.out.println("Parallel array/collection processing             → parallelStream() (= FJ commonPool)");
        System.out.println("I/O-bound, massive concurrency (DB, HTTP)        → newVirtualThreadPerTaskExecutor()");
        System.out.println("Per-thread context (request ID, session)         → ThreadLocal (remove() in finally)");
        System.out.println("Cache hit path in async method                   → CF.completedFuture(value)");
        System.out.println("Known-error path in async method                 → CF.failedFuture(exception)");
        System.out.println("N threads start at same instant                  → CountDownLatch / CyclicBarrier");
        System.out.println("Limit concurrent access to resource              → Semaphore(N)");
        System.out.println("High-contention counter (metrics, sums)          → LongAdder (not AtomicLong)");
        System.out.println("Thread-safe Map, general                         → ConcurrentHashMap");
        System.out.println("Thread-safe List, read-heavy                     → CopyOnWriteArrayList");
        System.out.println("Lock without pinning VTs                         → ReentrantLock (not synchronized)");
        System.out.println();
        System.out.println("AVOID:");
        System.out.println("  new Thread() per request    → thread pool instead");
        System.out.println("  Future.get() in a loop      → submit all first, then collect");
        System.out.println("  I/O tasks in commonPool     → custom executor for supplyAsync");
        System.out.println("  synchronized in VT code     → ReentrantLock instead");
        System.out.println("  ThreadLocal without remove  → memory + data leak in pools");
        System.out.println("  FJ without threshold        → too-small tasks = overhead kills gain");
        System.out.println("  FJ for overlapping recursion→ DP/iteration instead");
        System.out.println("  commonPool.shutdown()       → no-op, shared JVM resource");
        System.out.println("  Thread.ofVirtual().start()  → without join() main exits (VT is daemon)");
        System.out.println();
        System.out.println("PERFORMANCE REMINDERS:");
        System.out.println("  Platform thread create:     ~100µs  |  Virtual thread create: ~1µs");
        System.out.println("  Platform context switch:    ~1-10µs |  Virtual park/unpark:   ~100ns");
        System.out.println("  ForkJoin speedup:           O(N/P)  |  P = pool parallelism");
        System.out.println("  parallelStream useful when: N > ~10_000 elements AND CPU-bound work");
    }

    static void i3_topTraps() {
        System.out.println("\n╔══ I3: Top interview traps — wrong pattern → correct pattern ══╗");

        System.out.println("[TRAP 1] Future.get() in submit loop = sequential (defeats async)");
        System.out.println("  WRONG: for (task : tasks) { exec.submit(task).get(); }");
        System.out.println("  RIGHT: List<Future> fs = tasks.stream().map(exec::submit).toList();");
        System.out.println("         for (f : fs) f.get();   // submit ALL first, collect after");
        System.out.println();

        System.out.println("[TRAP 2] thenApply when next step is async = CF<CF<T>>");
        System.out.println("  WRONG: cf.thenApply(x -> fetchAsync(x))   → CF<CF<T>>, need .get().get()");
        System.out.println("  RIGHT: cf.thenCompose(x -> fetchAsync(x)) → CF<T>, single .get()");
        System.out.println();

        System.out.println("[TRAP 3] CF.allOf() doesn't carry values");
        System.out.println("  WRONG: allOf(a,b,c).get() → Void, no results");
        System.out.println("  RIGHT: allOf(a,b,c).thenApply(v → a.join() + b.join() + c.join())");
        System.out.println();

        System.out.println("[TRAP 4] I/O tasks in commonPool starve CPU tasks");
        System.out.println("  WRONG: CF.supplyAsync(() -> httpCall())            // httpCall blocks commonPool");
        System.out.println("  RIGHT: CF.supplyAsync(() -> httpCall(), ioPool)    // dedicated I/O pool");
        System.out.println();

        System.out.println("[TRAP 5] ThreadLocal without remove() in thread pool");
        System.out.println("  WRONG: ctx.set(value); processRequest();           // forgot remove()");
        System.out.println("  RIGHT: ctx.set(value); try { ... } finally { ctx.remove(); }");
        System.out.println();

        System.out.println("[TRAP 6] synchronized in virtual thread code = pinning");
        System.out.println("  WRONG: synchronized(lock) { dbCall(); }            // pins carrier during I/O");
        System.out.println("  RIGHT: rl.lock(); try { dbCall(); } finally { rl.unlock(); }");
        System.out.println();

        System.out.println("[TRAP 7] task.compute() directly = caller not a FJP worker");
        System.out.println("  WRONG: task.compute();                             // caller blocks, can't steal");
        System.out.println("  RIGHT: pool.invoke(task);                          // caller joins pool");
        System.out.println();

        System.out.println("[TRAP 8] ForkJoinPool.commonPool().shutdown() = no-op");
        System.out.println("  WRONG: ForkJoinPool.commonPool().shutdown();       // silently ignored");
        System.out.println("  RIGHT: new ForkJoinPool(n) for lifecycle control, shutdown that instead");
        System.out.println();

        System.out.println("[TRAP 9] Virtual threads are daemon — JVM exits without waiting");
        System.out.println("  WRONG: Thread.ofVirtual().start(task);             // main exits immediately");
        System.out.println("  RIGHT: vt.join();  OR  newVirtualThreadPerTaskExecutor() + try-with-resources");
        System.out.println();

        System.out.println("[TRAP 10] ForkJoin for overlapping recursion (Fibonacci, naive DP)");
        System.out.println("  WRONG: FibTask forks fib(n-1)+fib(n-2) → 2^n tasks, exponential waste");
        System.out.println("  RIGHT: Use iterative / memoized DP. FJ for INDEPENDENT, non-overlapping work.");
    }

    static void i4_cfMethodTaxonomy() {
        System.out.println("\n╔══ I4: CompletableFuture method taxonomy — full reference ══╗");
        System.out.println("── START ──────────────────────────────────────────────────────────────");
        System.out.println("  supplyAsync(Supplier, [exec])     → CF<T>     async, returns value");
        System.out.println("  runAsync(Runnable, [exec])         → CF<Void>  async, no return");
        System.out.println("  completedFuture(value)             → CF<T>     pre-resolved, no thread");
        System.out.println("  failedFuture(Throwable)            → CF<T>     pre-failed (Java 9)");
        System.out.println();
        System.out.println("── TRANSFORM (sync, inline on completing thread) ───────────────────────");
        System.out.println("  thenApply(T → U)                  → CF<U>     like map");
        System.out.println("  thenAccept(T → void)              → CF<Void>  consume result, side effect");
        System.out.println("  thenRun(Runnable)                  → CF<Void>  act after, no result");
        System.out.println("  thenCompose(T → CF<U>)            → CF<U>     flatMap, next step async");
        System.out.println();
        System.out.println("── TRANSFORM ASYNC (on pool or custom executor) ────────────────────────");
        System.out.println("  thenApplyAsync(fn)                → CF<U>     runs on commonPool");
        System.out.println("  thenApplyAsync(fn, exec)          → CF<U>     runs on exec");
        System.out.println("  (* Async suffix applies to thenAccept/thenRun/thenCompose too)");
        System.out.println();
        System.out.println("── COMBINE (multiple CFs) ──────────────────────────────────────────────");
        System.out.println("  thenCombine(CF<U>, (T,U)→V)       → CF<V>     2 CFs, both results");
        System.out.println("  thenAcceptBoth(CF<U>, (T,U)→void) → CF<Void>  2 CFs, consume both");
        System.out.println("  runAfterBoth(CF, Runnable)         → CF<Void>  wait both, then run");
        System.out.println("  applyToEither(CF<T>, T→U)         → CF<U>     first to complete");
        System.out.println("  acceptEither(CF<T>, Consumer<T>)  → CF<Void>  first to complete");
        System.out.println("  allOf(CF<?>...)                   → CF<Void>  wait ALL (no values!)");
        System.out.println("  anyOf(CF<?>...)                   → CF<Object> first wins (untyped)");
        System.out.println();
        System.out.println("── ERROR HANDLING ──────────────────────────────────────────────────────");
        System.out.println("  exceptionally(Throwable → T)      → CF<T>     error path only, return fallback");
        System.out.println("  handle((T, Throwable) → U)        → CF<U>     both success+error, return new");
        System.out.println("  whenComplete((T, Throwable)→void) → CF<T>     both, observe only (can't change)");
        System.out.println("  exceptionallyCompose(fn → CF<T>)  → CF<T>     async fallback (Java 12)");
        System.out.println();
        System.out.println("── TIMEOUT (Java 9) ────────────────────────────────────────────────────");
        System.out.println("  orTimeout(n, unit)                → CF<T>     TimeoutException if not done");
        System.out.println("  completeOnTimeout(val, n, unit)   → CF<T>     fallback value if not done");
        System.out.println();
        System.out.println("── TERMINAL (may block) ────────────────────────────────────────────────");
        System.out.println(
                "  get()                              blocks, throws checked InterruptedException/ExecutionException");
        System.out.println("  get(timeout, unit)                 blocks with timeout, throws TimeoutException");
        System.out.println("  join()                             blocks, throws unchecked CompletionException");
        System.out.println("  getNow(defaultVal)                 returns immediately: result or default");
        System.out.println("  isDone() / isCompletedExceptionally() — non-blocking status checks");
        System.out.println();
        System.out.println("── KEY DISTINCTIONS ────────────────────────────────────────────────────");
        System.out.println("  handle vs exceptionally:  handle=always runs. exceptionally=error-only.");
        System.out.println("  thenCompose vs thenApply: compose=next-step-is-async(CF). apply=sync-transform.");
        System.out.println(
                "  get() vs join():          get()=checked exception. join()=unchecked. Use join() inside CF chains.");
        System.out.println(
                "  allOf vs anyOf:           allOf=CF<Void>, no values. anyOf=CF<Object>, untyped first result.");
    }

    // ══════════════════════════════════════════════════════
    // MAIN
    // ══════════════════════════════════════════════════════

    public static void main(String[] args) throws Exception {
        System.out.println("═══════════════ FORK / JOIN ═══════════════");
        f1_recursiveTask();
        f2_recursiveAction();
        f3_wrongDirectCall();
        f4_commonPoolVsCustom();
        f5_workStealingPool();
        f6_thresholdMatters();
        f7_recursiveTaskWithList();
        f8_fibonacciWrongUse();
        f9_parallelStreamVsForkJoin();

        System.out.println("\n═══════════════ COMPLETABLE FUTURE ═══════════════");
        cf1_whyFutureFails();
        cf2_supplyAsyncThenApply();
        cf3_thenCompose();
        cf4_thenCombine();
        cf5_allOfAnyOf();
        cf6_errorHandling();
        cf7_customExecutor();
        cf8_parallelApiCalls();
        cf9_thenAcceptThenRun();
        cf10_timeout();
        cf11_preResolvedFutures();

        System.out.println("\n═══════════════ THREAD LOCAL ═══════════════");
        tl1_perThreadVariable();
        tl2_threadPoolMemoryLeak();
        tl3_inheritableThreadLocal();

        System.out.println("\n═══════════════ VIRTUAL THREADS (Java 21) ═══════════════");
        vt1_platformThreadCost();
        vt2_virtualThreadBasics();
        vt3_virtualThreadExecutor();
        vt4_ioVsCpuBound();
        vt5_synchronizedPinning();

        System.out.println("\n═══════════════ INTERVIEW ═══════════════");
        i1_versionTimeline();
        i2_decisionGuide();
        i3_topTraps();
        i4_cfMethodTaxonomy();

        System.out.println("\n╔══ ALL SCENARIOS COMPLETE ══╗");
        System.out.println(
                "  Fork/Join:         F1–F9    (9) ← RecursiveTask, RecursiveAction, commonPool, workStealing, threshold, List-split, FibWrong, parallelStream");
        System.out.println(
                "  CompletableFuture: CF1–CF11 (11) ← Future-fail, supply, compose, combine, allOf, errors, custom-exec, pattern, thenAccept, timeout, preResolved");
        System.out
                .println("  ThreadLocal:       TL1–TL3  (3) ← per-thread variable, pool leak, InheritableThreadLocal");
        System.out.println("  Virtual Threads:   VT1–VT5  (5) ← platform cost, basics, executor, I/O vs CPU, pinning");
        System.out.println(
                "  Interview:         I1–I4    (4) ← version timeline, decision guide, top traps, CF taxonomy");
        System.out.println("  Total: 32 scenarios");
    }
}
