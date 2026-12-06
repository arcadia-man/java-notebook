package topics.multihreading.executor;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ═══════════════════════════════════════════════════════════════════════
 *  EXECUTOR FRAMEWORK — Complete Teaching Demo  (Java 17)
 *
 *  Run main() — 36 scenarios, each teaches ONE concept.
 *  Every scenario follows:
 *    CONCEPT  → what this is and why it matters
 *    PROBLEM  → what goes wrong without this knowledge
 *    WRONG    → naive code + WHY it breaks (run and observe)
 *    RIGHT    → correct code + WHY it works
 *    RULE     → one-line takeaway printed at end
 * ═══════════════════════════════════════════════════════════════════════
 */
public class Demo {

    // shared helper — Java 17 has no AutoCloseable on ExecutorService, must use try-finally
    private static void shutdownAndAwait(ExecutorService exec) throws InterruptedException {
        exec.shutdown();
        if (!exec.awaitTermination(5, TimeUnit.SECONDS)) {
            exec.shutdownNow();
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // S1 — WHY Executor Framework? The raw thread cost problem
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Every new Thread() = OS allocates ~1MB stack + kernel object.
     *          1000 tasks = 1000 OS threads. OS spends 90% time switching, 10% working.
     *          This is called thread thrashing.
     * PROBLEM: Unbounded thread creation at scale → OOM, CPU starvation, app crash.
     */
    static void s1_rawThreadProblem() throws InterruptedException {
        System.out.println("\n╔══ S1: WHY executor? Raw thread cost ══╗");

        // WRONG: new Thread per task — watch how many distinct thread names appear
        System.out.println("[WRONG] 1 OS thread created per task — all different names:");
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            final int id = i;
            Thread t = new Thread(() ->
                System.out.println("  task-" + id + " on: " + Thread.currentThread().getName()
                    + "  ← new OS thread, used ONCE then discarded")
            );
            threads.add(t);
            t.start();
        }
        for (Thread t : threads) t.join();
        System.out.println("  5 tasks = 5 OS threads created & thrown away. At 10000 tasks → 10000 threads → crash.");

        System.out.println("\n[RULE] Never new Thread() in a loop. Raw thread per task = OS resource bomb.");
        System.out.println("[NEXT] Thread POOL solves this. See S2.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S2 — Thread Pool: reuse threads, one concept at a time
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Thread pool creates N threads ONCE, reuses them for all tasks.
     *          Tasks queue up → available thread picks one → runs → returns to pool.
     * OBSERVE: 2-thread pool handles 8 tasks. Only 2 thread names appear. Reuse is visible.
     */
    static void s2_threadPoolReuse() throws InterruptedException {
        System.out.println("\n╔══ S2: Thread pool — 2 threads handle 8 tasks (reuse) ══╗");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 8; i++) {
                final int id = i;
                pool.execute(() -> {
                    System.out.println("  task-" + id + " handled by → " + Thread.currentThread().getName()
                        + "  (only 2 names repeat — thread REUSED, not recreated)");
                    try { Thread.sleep(30); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                });
            }
            // Flow: task → executor.execute() → workQueue → idle thread picks up
            //       → task runs → thread returns to pool → picks next from queue
        } finally {
            shutdownAndAwait(pool);
        }

        System.out.println("[RULE] Pool = create N threads once, reuse for all tasks. Fixed cost, not per-task cost.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S3 — execute() mechanics — what it does, what it returns
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: execute(Runnable) = submit a task, get NOTHING back.
     *          Returns void. Takes a Runnable (no return type, no checked exceptions).
     *          Fire-and-forget. You know you submitted; you don't know if it finished.
     */
    static void s3_execute_mechanics() throws InterruptedException {
        System.out.println("\n╔══ S3: execute() — what it does and what it returns ══╗");

        ExecutorService exec = Executors.newFixedThreadPool(2);
        try {
            System.out.println("[execute] submitting 4 tasks:");
            for (int i = 0; i < 4; i++) {
                final int id = i;
                exec.execute(() ->            // takes Runnable — no return, no checked exception
                    System.out.println("  task-" + id + " ran on " + Thread.currentThread().getName())
                );
                // execute() returns void — no handle on the task
                // you know it was submitted; you do NOT know: did it start? finish? succeed? fail?
            }
            System.out.println("[execute] all 4 submitted — main continues immediately, doesn't wait");
        } finally {
            shutdownAndAwait(exec); // this line is what actually waits
        }

        System.out.println("[RULE] execute() = void, Runnable only, fire-and-forget. Use when result doesn't matter.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S4 — execute() exception: silently lost
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: execute() has no return value → no place to put an exception.
     *          If the task throws → exception has nowhere to go → lost.
     * PROBLEM: task crashes, main thread has NO idea. Bug silently swallowed.
     * OBSERVE: print after execute shows "main continues" even though task crashed.
     */
    static void s4_execute_exceptionLost() throws InterruptedException {
        System.out.println("\n╔══ S4: execute() — exception SILENTLY LOST ══╗");

        ExecutorService exec = Executors.newFixedThreadPool(1);
        try {
            exec.execute(() -> {
                System.out.println("[task] running... about to crash");
                throw new RuntimeException("CRASH — but caller will NEVER know");
                // No Future to land in → goes to System.err OR UncaughtExceptionHandler if set
                // If neither → completely swallowed in some frameworks
            });
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[main] continues normally — zero indication task crashed");
        System.out.println("[RULE] execute() + exception = silent data loss. Fix options:");
        System.out.println("       1. Use submit() → Future captures exception (S6)");
        System.out.println("       2. Set UncaughtExceptionHandler on ThreadFactory (S25)");
        System.out.println("       3. Override afterExecute() hook (S28)");
    }

    // ══════════════════════════════════════════════════════════════════
    // S5 — Future concept: WHY Integer fails, what Future means
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: submit() returns Future<T> — a PROMISE, not the value itself.
     *          Task hasn't run when submit() returns. No value exists yet.
     *          Future = placeholder. Call .get() to exchange it for the real value.
     * PROBLEM: Beginners write: Integer i = exec.submit(() -> 42) — COMPILE ERROR.
     *          submit() returns Future<Integer>, not Integer. Task hasn't run yet.
     */
    static void s5_future_conceptAndWrongAssignment() throws InterruptedException {
        System.out.println("\n╔══ S5: Future — async contract, why Integer assignment fails ══╗");

        // WRONG:
        System.out.println("[WRONG] Integer result = exec.submit(() -> 42)");
        System.out.println("  COMPILE ERROR: incompatible types: Future<Integer> cannot be converted to Integer");
        System.out.println("  WHY: submit() returns IMMEDIATELY — thread hasn't even started yet.");
        System.out.println("       The Integer does not exist. Future is a TICKET for when it will.");
        System.out.println();
        System.out.println("  Think: ordering food at restaurant");
        System.out.println("    submit()     = place order → receive ticket (Future)");
        System.out.println("    future.get() = go to counter, wait → receive food (Integer)");
        System.out.println("    Integer i=   = expecting food the moment you order → impossible");

        ExecutorService exec = Executors.newSingleThreadExecutor();
        try {
            // RIGHT:
            System.out.println("\n[RIGHT] Future<Integer> future = exec.submit(() -> 42)");
            Future<Integer> future = exec.submit(() -> {
                System.out.println("  [task] computing on: " + Thread.currentThread().getName());
                Thread.sleep(100);
                return 42;
            });
            System.out.println("  submit() returned. future.isDone() = " + future.isDone()
                + " ← task still running");
            Integer value = future.get(); // NOW block and wait
            System.out.println("  future.get() = " + value + " | future.isDone() = " + future.isDone());
        } catch (ExecutionException e) {
            e.getCause().printStackTrace();
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] submit() ≠ run now and return value. submit() = schedule + return promise.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S6 — submit() + Future: exception is CAPTURED, not lost
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: submit() returns Future. If task throws, exception is stored in Future.
     *          It's re-thrown wrapped in ExecutionException when you call future.get().
     *          Nothing is lost. Caller decides when to deal with it.
     * CONTRAST with execute(): same crash, totally different outcome.
     */
    static void s6_submit_exceptionCaptured() throws InterruptedException {
        System.out.println("\n╔══ S6: submit() — exception CAPTURED in Future ══╗");

        ExecutorService exec = Executors.newFixedThreadPool(1);
        try {
            Future<Integer> future = exec.submit(() -> {
                System.out.println("[task] running... about to crash");
                throw new RuntimeException("CRASH — but Future will hold me");
            });

            // future holds the exception — thrown only when you call get()
            try {
                future.get();
            } catch (ExecutionException e) {
                // e.getCause() = the original RuntimeException from the task
                System.out.println("[main] caught via future.get(): " + e.getCause().getMessage());
                System.out.println("[main] exception preserved — NOT lost like execute()");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] submit() exception: wrapped in ExecutionException, thrown by future.get().");
        System.out.println("[RULE] e.getCause() = the original exception from your task.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S7 — submit(Runnable) vs submit(Callable): the null trap
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: submit() has 3 overloads. Easy to accidentally call the wrong one.
     *   submit(Runnable)          → Future<?> where get() always returns NULL
     *   submit(Runnable, T value) → Future<T> where get() returns your preset T (not computed!)
     *   submit(Callable<T>)       → Future<T> where get() returns the computed T
     * PROBLEM: use Runnable expecting a computed value → always get null → confusing bug.
     */
    static void s7_submitRunnable_nullTrap() throws InterruptedException {
        System.out.println("\n╔══ S7: submit(Runnable) vs submit(Callable) — null trap ══╗");

        ExecutorService exec = Executors.newSingleThreadExecutor();
        try {
            // submit(Runnable) — get() = null, ALWAYS
            Future<?> f1 = exec.submit(() -> System.out.println("[Runnable] task ran"));
            try {
                System.out.println("submit(Runnable).get()        = " + f1.get()
                    + "  ← always null! Runnable has no return type");
            } catch (ExecutionException e) { e.printStackTrace(); }

            // submit(Runnable, T) — get() returns preset T, task DOESN'T compute it
            Future<String> f2 = exec.submit(
                () -> System.out.println("[Runnable+preset] task ran"),
                "preset-value"
            );
            try {
                System.out.println("submit(Runnable,T).get()      = " + f2.get()
                    + "  ← preset value, task did NOT compute this");
            } catch (ExecutionException e) { e.printStackTrace(); }

            // submit(Callable) — get() returns computed value
            Future<Integer> f3 = exec.submit(() -> 10 * 10);
            try {
                System.out.println("submit(Callable<T>).get()     = " + f3.get()
                    + "  ← actually computed by task");
            } catch (ExecutionException e) { e.printStackTrace(); }

        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] Need a computed return value → ONLY Callable works. Runnable.get() = null.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S8 — future.get() sequential trap: wrong vs right
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: future.get() BLOCKS the calling thread until the task finishes.
     *          This is correct — but only correct if you call it AFTER submitting all tasks.
     * PROBLEM: calling get() immediately after each submit() = sequential execution.
     *          You're using a thread pool but getting zero parallelism.
     *          Timing proves it: WRONG = 1200ms, RIGHT = ~400ms.
     */
    static void s8_futureGet_sequentialTrap() throws InterruptedException {
        System.out.println("\n╔══ S8: future.get() — sequential trap ══╗");

        ExecutorService exec = Executors.newFixedThreadPool(4);
        try {
            // WRONG: submit → get → submit → get → submit → get (loop stalls every iteration)
            System.out.println("[WRONG] submit then immediately get() inside same loop:");
            long start = System.currentTimeMillis();
            for (int i = 0; i < 3; i++) {
                final int id = i;
                Future<Integer> f = exec.submit(() -> { Thread.sleep(400); return id; });
                try {
                    f.get(); // BLOCKS HERE until this task finishes — then loop continues
                    System.out.println("  task-" + id + " done");
                } catch (ExecutionException e) { e.printStackTrace(); }
                // next submit() doesn't happen until this get() returns
            }
            System.out.println("[WRONG] time: ~" + (System.currentTimeMillis() - start)
                + "ms (expected ~1200ms — sequential)");

            // RIGHT: submit ALL first, THEN collect — all 3 run truly in parallel
            System.out.println("\n[RIGHT] submit all first, then collect:");
            start = System.currentTimeMillis();
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                final int id = i;
                futures.add(exec.submit(() -> { Thread.sleep(400); return id; }));
                // all 3 tasks are RUNNING NOW in parallel — loop doesn't block
            }
            for (Future<Integer> f : futures) {
                try { System.out.println("  result = " + f.get()); }
                catch (ExecutionException e) { e.printStackTrace(); }
            }
            System.out.println("[RIGHT] time: ~" + (System.currentTimeMillis() - start)
                + "ms (expected ~400ms — parallel)");
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] Submit all tasks first. Collect results after. Never get() inside submit loop.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S9 — future.get() timeout: never block forever in production
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: get() with no timeout = block forever if task hangs.
     *          In production: one hung task → your request thread hangs → cascading failure.
     * PROBLEM: task calls external API that never responds. get() waits forever.
     *          Your HTTP thread is stuck. New requests queue up. Server dies.
     * RIGHT: always use get(timeout, unit). If task is too slow → cancel it, return error.
     */
    static void s9_futureGet_timeout() throws InterruptedException {
        System.out.println("\n╔══ S9: future.get(timeout) — never block forever ══╗");

        ExecutorService exec = Executors.newSingleThreadExecutor();
        try {
            Future<String> future = exec.submit(() -> {
                System.out.println("[task] started, will take 3 seconds");
                Thread.sleep(3000);
                return "done";
            });

            // WRONG: get() — blocks until task finishes (or forever if it hangs)
            System.out.println("[WRONG] future.get() — blocks indefinitely");
            System.out.println("        In production this hangs your request thread");

            // RIGHT: get(timeout) — only wait N ms, then act
            System.out.println("[RIGHT] future.get(500ms) — bail out if task too slow:");
            try {
                String result = future.get(500, TimeUnit.MILLISECONDS);
                System.out.println("  got: " + result);
            } catch (TimeoutException e) {
                System.out.println("  timeout! task too slow → cancelling");
                future.cancel(true); // true = send interrupt to running thread
                System.out.println("  cancel sent | isCancelled=" + future.isCancelled()
                    + " | isDone=" + future.isDone());
                System.out.println("  return error response to caller instead of hanging");
            } catch (ExecutionException e) {
                System.out.println("  task failed: " + e.getCause().getMessage());
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] Production: always future.get(timeout, unit). Never bare future.get().");
        System.out.println("[RULE] cancel(true) sends interrupt — only works if task handles InterruptedException.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S10 — shutdown(): graceful pool termination
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: shutdown() = "no new tasks, but finish everything already submitted."
     *          Pool threads are non-daemon — JVM will NOT exit until they stop.
     *          Without shutdown(), your JVM hangs after main() finishes.
     */
    static void s10_shutdown_graceful() throws InterruptedException {
        System.out.println("\n╔══ S10: shutdown() — graceful termination ══╗");

        ExecutorService exec = Executors.newFixedThreadPool(2);
        for (int i = 0; i < 4; i++) {
            final int id = i;
            exec.execute(() -> {
                try {
                    Thread.sleep(100);
                    System.out.println("  task-" + id + " completed");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        exec.shutdown(); // no new tasks accepted from this point
        System.out.println("[after shutdown()] isShutdown=" + exec.isShutdown()
            + " isTerminated=" + exec.isTerminated() + " ← tasks still running!");

        // try to submit AFTER shutdown
        try {
            exec.execute(() -> System.out.println("should not run"));
        } catch (RejectedExecutionException e) {
            System.out.println("[after shutdown()] new submit → RejectedExecutionException (expected)");
        }

        exec.awaitTermination(3, TimeUnit.SECONDS); // wait for queued tasks to finish
        System.out.println("[after awaitTermination] isTerminated=" + exec.isTerminated());

        System.out.println("[RULE] shutdown() = graceful. All submitted tasks finish. No new ones accepted.");
        System.out.println("[RULE] Without shutdown() + non-daemon threads → JVM hangs after main() returns.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S11 — shutdownNow(): aggressive + cooperative interrupt
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: shutdownNow() = "interrupt running threads, return unstarted tasks."
     *          Returns List<Runnable> of tasks that were queued but never started.
     * CRITICAL: interrupt is COOPERATIVE. A thread that never checks interrupted status
     *           keeps running even after shutdownNow(). You MUST handle InterruptedException.
     */
    static void s11_shutdownNow_cooperative() throws InterruptedException {
        System.out.println("\n╔══ S11: shutdownNow() — aggressive + cooperative interrupt ══╗");

        ExecutorService exec = Executors.newFixedThreadPool(2);
        for (int i = 0; i < 6; i++) {
            final int id = i;
            exec.execute(() -> {
                try {
                    Thread.sleep(2000); // long task
                    System.out.println("  task-" + id + " done (you won't see this — interrupted first)");
                } catch (InterruptedException e) {
                    // MUST cooperate: catch the interrupt, exit cleanly
                    System.out.println("  task-" + id + " INTERRUPTED — exiting cooperatively");
                    Thread.currentThread().interrupt(); // restore interrupt flag
                }
            });
        }

        Thread.sleep(200); // let 2 tasks start running
        List<Runnable> notStarted = exec.shutdownNow();
        System.out.println("[shutdownNow()] unstarted tasks returned: " + notStarted.size());
        System.out.println("  interrupt SENT to 2 running threads");
        System.out.println("  NOTE: interrupt only works if thread calls sleep/wait/IO");
        System.out.println("  A thread in a CPU loop (no blocking calls) IGNORES the interrupt");
        exec.awaitTermination(3, TimeUnit.SECONDS);

        System.out.println("[RULE] shutdownNow() sends interrupt — only works if tasks catch InterruptedException.");
        System.out.println("[RULE] Always restore interrupt flag: Thread.currentThread().interrupt() in catch.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S12 — Pool lifecycle: isShutdown / isTerminated / awaitTermination
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Pool has 3 observable states:
     *   RUNNING    → accepting tasks, running tasks
     *   SHUTDOWN   → shutdown() called, no new tasks, still running submitted tasks
     *   TERMINATED → all tasks done, all threads stopped
     *
     * isShutdown()     = true after shutdown() called
     * isTerminated()   = true only when all tasks ALSO finished
     * awaitTermination = block until isTerminated OR timeout
     */
    static void s12_poolLifecycleStates() throws InterruptedException {
        System.out.println("\n╔══ S12: Pool lifecycle — RUNNING → SHUTDOWN → TERMINATED ══╗");

        ExecutorService exec = Executors.newFixedThreadPool(1);
        exec.execute(() -> {
            try { Thread.sleep(400); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });

        System.out.println("RUNNING:    isShutdown=" + exec.isShutdown()
            + " isTerminated=" + exec.isTerminated());

        exec.shutdown();
        System.out.println("SHUTDOWN:   isShutdown=" + exec.isShutdown()
            + " isTerminated=" + exec.isTerminated() + " ← task still running!");

        boolean finished = exec.awaitTermination(2, TimeUnit.SECONDS);
        System.out.println("TERMINATED: isShutdown=" + exec.isShutdown()
            + " isTerminated=" + exec.isTerminated() + " | awaitTermination returned: " + finished);

        System.out.println("[RULE] isShutdown=true does NOT mean tasks finished. isTerminated=true means ALL done.");
        System.out.println("[RULE] awaitTermination is the correct way to block until pool is fully done.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S13 — invokeAll(): run ALL tasks, wait for ALL to finish
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: invokeAll(collection) = submit all Callable tasks + BLOCK until every task
     *          completes (success or failure). Returns List<Future<T>>, all are done.
     *          No need to call get() in a loop and worry about some still running.
     * USE CASE: batch processing — process 100 user records, wait for all, then save results.
     */
    static void s13_invokeAll_basics() throws InterruptedException {
        System.out.println("\n╔══ S13: invokeAll() — wait for ALL tasks ══╗");

        ExecutorService exec = Executors.newFixedThreadPool(3);
        try {
            List<Callable<String>> tasks = List.of(
                () -> { Thread.sleep(400); return "task-A done (400ms)"; },
                () -> { Thread.sleep(100); return "task-B done (100ms)"; },
                () -> { Thread.sleep(600); return "task-C done (600ms)"; }
            );

            long start = System.currentTimeMillis();
            List<Future<String>> results = exec.invokeAll(tasks);
            // invokeAll BLOCKS here until ALL tasks complete — fastest is done, waiting for slowest
            long elapsed = System.currentTimeMillis() - start;
            System.out.println("[invokeAll] returned after ~" + elapsed + "ms (waits for SLOWEST = 600ms)");

            // All futures guaranteed done — no blocking in this loop
            for (Future<String> f : results) {
                try {
                    System.out.println("  " + f.get());
                } catch (ExecutionException e) {
                    System.out.println("  task failed: " + e.getCause().getMessage());
                }
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] invokeAll() = submit + wait for all. Returned futures are all done. Safe to call get().");
    }

    // ══════════════════════════════════════════════════════════════════
    // S14 — invokeAll() with partial failures: some tasks fail, others succeed
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: invokeAll() does NOT throw if individual tasks fail.
     *          It returns normally even if half the tasks threw exceptions.
     *          You must inspect each Future individually to find failures.
     * PROBLEM: beginners expect invokeAll() to throw if any task fails — it doesn't.
     *          Silent failures if you don't check each Future.
     */
    static void s14_invokeAll_partialFailure() throws InterruptedException {
        System.out.println("\n╔══ S14: invokeAll() — partial failure (some tasks fail) ══╗");

        ExecutorService exec = Executors.newFixedThreadPool(3);
        try {
            List<Callable<String>> tasks = List.of(
                () -> { Thread.sleep(200); return "task-0 OK"; },
                () -> { Thread.sleep(100); throw new RuntimeException("task-1 FAILED"); },
                () -> { Thread.sleep(300); return "task-2 OK"; },
                () -> { throw new RuntimeException("task-3 FAILED instantly"); }
            );

            // WRONG expectation: "invokeAll throws if any task fails"
            System.out.println("[WRONG assumption] invokeAll throws if any task fails → it does NOT");
            List<Future<String>> results = exec.invokeAll(tasks);
            System.out.println("[invokeAll] returned normally — no exception thrown (even though tasks failed)");

            // RIGHT: inspect each Future individually
            System.out.println("\n[RIGHT] inspect each Future:");
            int ok = 0, failed = 0;
            for (int i = 0; i < results.size(); i++) {
                try {
                    System.out.println("  [" + i + "] " + results.get(i).get());
                    ok++;
                } catch (ExecutionException e) {
                    System.out.println("  [" + i + "] FAILED: " + e.getCause().getMessage());
                    failed++;
                }
            }
            System.out.println("  summary: " + ok + " succeeded, " + failed + " failed");
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] invokeAll() never throws for task failures. ALWAYS inspect each Future with get().");
    }

    // ══════════════════════════════════════════════════════════════════
    // S15 — invokeAny(): return result of FASTEST task, cancel rest
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: invokeAny(collection) = run all tasks in parallel, RETURN the first to succeed.
     *          Remaining tasks are cancelled automatically.
     * USE CASE: redundant servers — call 3 replicas, use whoever responds first.
     *           Circuit breaker pattern — if primary slow, fallback is fastest.
     */
    static void s15_invokeAny_fastest() throws InterruptedException {
        System.out.println("\n╔══ S15: invokeAny() — fastest task wins ══╗");

        ExecutorService exec = Executors.newFixedThreadPool(3);
        try {
            // simulating 3 replica servers
            List<Callable<String>> servers = List.of(
                () -> { Thread.sleep(500); return "Replica-1 response (500ms)"; },
                () -> { Thread.sleep(100); return "Replica-2 response (100ms)"; }, // ← wins
                () -> { Thread.sleep(300); return "Replica-3 response (300ms)"; }
            );

            long start = System.currentTimeMillis();
            try {
                String fastest = exec.invokeAny(servers);
                System.out.println("[invokeAny] got: " + fastest);
                System.out.println("  returned after ~" + (System.currentTimeMillis() - start)
                    + "ms ← other 2 cancelled");
            } catch (ExecutionException e) {
                System.out.println("[invokeAny] all tasks failed: " + e.getCause().getMessage());
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] invokeAny() = fastest-wins pattern. Perfect for redundancy and hedged requests.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S16 — invokeAny() when ALL tasks fail
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: invokeAny() throws ExecutionException if ALL tasks fail.
     *          The exception wraps the LAST failure.
     * CONSTRAINT: this is different from invokeAll — invokeAll never throws on task failure,
     *             but invokeAny DOES if all tasks fail (because there's no "any" to return).
     */
    static void s16_invokeAny_allFail() throws InterruptedException {
        System.out.println("\n╔══ S16: invokeAny() — what happens if ALL tasks fail ══╗");

        ExecutorService exec = Executors.newFixedThreadPool(3);
        try {
            List<Callable<String>> allBroken = List.of(
                () -> { throw new RuntimeException("replica-1 down"); },
                () -> { throw new RuntimeException("replica-2 down"); },
                () -> { throw new RuntimeException("replica-3 down"); }
            );

            try {
                String result = exec.invokeAny(allBroken);
                System.out.println("[invokeAny] result: " + result + " (won't reach here)");
            } catch (ExecutionException e) {
                System.out.println("[invokeAny] ALL tasks failed → ExecutionException thrown");
                System.out.println("  cause: " + e.getCause().getMessage());
                System.out.println("  vs invokeAll: would NOT throw, returns futures with failures");
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] invokeAny all-fail → throws ExecutionException. Handle it.");
        System.out.println("[RULE] invokeAll all-fail → returns normally, each Future holds its exception.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S17 — Factory method dangers: newFixedThreadPool's hidden unbounded queue
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Executors factory methods are convenient but hide dangerous defaults.
     *          The Java maintainers regret these. SonarQube flags them in enterprise code.
     * PROBLEM: newFixedThreadPool uses LinkedBlockingQueue(Integer.MAX_VALUE) — UNBOUNDED.
     *          Under burst: tasks queue infinitely → OOM crash. No rejection, no backpressure.
     *          Also: max threads are NEVER used (queue never fills to trigger them).
     */
    static void s17_factoryMethodDangers() throws InterruptedException {
        System.out.println("\n╔══ S17: Factory methods — hidden unbounded queue danger ══╗");

        // Expose what newFixedThreadPool actually creates
        ThreadPoolExecutor fixed = (ThreadPoolExecutor) Executors.newFixedThreadPool(4);
        try {
            System.out.println("[newFixedThreadPool(4)]");
            System.out.println("  corePoolSize:    " + fixed.getCorePoolSize());
            System.out.println("  maxPoolSize:     " + fixed.getMaximumPoolSize());
            System.out.println("  queue type:      " + fixed.getQueue().getClass().getSimpleName());
            System.out.println("  queue capacity:  " + ((LinkedBlockingQueue<?>) fixed.getQueue()).remainingCapacity());
            System.out.println("  ← UNBOUNDED! Under burst: Integer.MAX_VALUE tasks pile up → OOM!");
            System.out.println("  ← maxPoolSize=4 is USELESS: queue never fills → extra threads never spawn");
        } finally {
            fixed.shutdown();
        }

        ThreadPoolExecutor cached = (ThreadPoolExecutor) Executors.newCachedThreadPool();
        try {
            System.out.println("\n[newCachedThreadPool()]");
            System.out.println("  corePoolSize:    " + cached.getCorePoolSize());
            System.out.println("  maxPoolSize:     " + cached.getMaximumPoolSize());
            System.out.println("  queue type:      " + cached.getQueue().getClass().getSimpleName());
            System.out.println("  ← SynchronousQueue: no buffer, 1 new thread per task if all busy");
            System.out.println("  ← Under burst: Integer.MAX_VALUE threads → memory exhaustion, OS crash");
        } finally {
            cached.shutdown();
        }

        System.out.println("\n[RULE] Never use Executors factory methods in production.");
        System.out.println("[RULE] Always construct ThreadPoolExecutor with ArrayBlockingQueue (bounded).");
        System.out.println("[NEXT] How to build production-safe pool → S18.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S18 — ThreadPoolExecutor: all constructor params explained
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: ThreadPoolExecutor is the engine. All other pools wrap it.
     *          Understanding each constructor param = understanding the engine.
     *
     *   corePoolSize:     threads alive even if idle (pre-warmed workers)
     *   maximumPoolSize:  max threads ever (only reached when queue FULL)
     *   keepAliveTime:    extra threads (above core) die after this idle time
     *   workQueue:        where tasks wait when all core threads busy
     *   threadFactory:    how each thread is created (name, daemon, priority)
     *   rejectedHandler:  what to do when pool + queue are both full
     */
    static void s18_threadPoolExecutor_params() throws InterruptedException {
        System.out.println("\n╔══ S18: ThreadPoolExecutor — all params explained ══╗");

        ThreadPoolExecutor exec = new ThreadPoolExecutor(
            2,                                     // corePoolSize: 2 threads always alive, even if idle
            5,                                     // maxPoolSize: up to 5 when workQueue is FULL
            10L, TimeUnit.SECONDS,                 // keepAliveTime: threads 3-5 die after 10s idle
            new ArrayBlockingQueue<>(4),            // workQueue: bounded! holds max 4 waiting tasks
            Executors.defaultThreadFactory(),       // threadFactory (will customize in S24)
            new ThreadPoolExecutor.AbortPolicy()    // rejection (see S20-S23 for all options)
        );

        System.out.println("[ThreadPoolExecutor params]");
        System.out.println("  corePoolSize:   " + exec.getCorePoolSize()
            + "  ← threads always alive, instantly available");
        System.out.println("  maxPoolSize:    " + exec.getMaximumPoolSize()
            + "  ← reached ONLY when workQueue full");
        System.out.println("  keepAliveTime:  10s   ← extra threads die after 10s idle");
        System.out.println("  workQueue:      ArrayBlockingQueue(4)  ← bounded, max 4 waiting");
        System.out.println("  rejectionHandler: AbortPolicy");
        System.out.println("  total capacity: max(5) + queue(4) = 9 tasks before rejection");

        try {
            exec.execute(() -> { // just to verify it works
                try { Thread.sleep(50); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                System.out.println("  sample task ran on: " + Thread.currentThread().getName());
            });
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] corePoolSize = steady-state capacity. maxPoolSize = burst capacity (needs bounded queue).");
    }

    // ══════════════════════════════════════════════════════════════════
    // S19 — ThreadPoolExecutor: 3-step rule observed live
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: How ThreadPoolExecutor decides what to do with each new task:
     *   STEP 1: threads < core   → spawn new thread immediately
     *   STEP 2: threads >= core  → add to queue
     *   STEP 3: queue full AND threads < max → spawn extra thread (above core)
     *   STEP 4: queue full AND threads = max → rejection policy
     *
     * KEY INSIGHT: step 3 only triggers when queue is FULL.
     *              newFixedThreadPool's unbounded queue → never fills → step 3 never triggers.
     */
    static void s19_threeStepRule_live() throws InterruptedException {
        System.out.println("\n╔══ S19: 3-step rule — observed live in output ══╗");

        System.out.println("Pool: core=2, max=5, queue=3");
        System.out.println("  tasks 1-2: threads < core=2 → spawn thread 1, thread 2");
        System.out.println("  tasks 3-5: threads=core=2, queue has space → enqueue (queue=1,2,3)");
        System.out.println("  tasks 6-8: queue FULL + threads < max=5 → spawn thread 3, 4, 5");
        System.out.println("  task 9+:   queue full + threads=max=5 → REJECT");
        System.out.println("\n[Watch poolSize in output — grows from 2 to 5 when queue fills:]");

        ThreadPoolExecutor exec = new ThreadPoolExecutor(
            2, 5, 5L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(3)
        );
        try {
            for (int i = 0; i < 9; i++) {
                final int id = i;
                try {
                    exec.execute(() -> {
                        System.out.printf("  task-%d | pool=%-2d active=%-2d queued=%-2d | thread=%s%n",
                            id, exec.getPoolSize(), exec.getActiveCount(),
                            exec.getQueue().size(), Thread.currentThread().getName());
                        try { Thread.sleep(300); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    });
                } catch (RejectedExecutionException e) {
                    System.out.println("  task-" + id + " REJECTED (pool=5 full, queue=3 full)");
                }
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] Extra threads above core ONLY spawn when queue is full. Queue type determines this.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S20 — Rejection policy: AbortPolicy (default)
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: when pool hits max threads AND queue is full, new task is REJECTED.
     *          AbortPolicy = throw RejectedExecutionException at the caller immediately.
     *          Default policy. Caller must catch and handle.
     * USE CASE: fail-fast. Caller can retry, circuit-break, or show error to user.
     */
    static void s20_abortPolicy() throws InterruptedException {
        System.out.println("\n╔══ S20: AbortPolicy — throws RejectedExecutionException ══╗");

        ThreadPoolExecutor exec = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(1),            // 1 thread + queue=1 → 3rd task overflows
            Executors.defaultThreadFactory(),
            new ThreadPoolExecutor.AbortPolicy()    // DEFAULT — throws on rejection
        );

        try {
            for (int i = 0; i < 3; i++) {
                final int id = i;
                try {
                    exec.execute(() -> {
                        try { Thread.sleep(300); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                        System.out.println("  task-" + id + " ran");
                    });
                    System.out.println("  task-" + id + " submitted OK");
                } catch (RejectedExecutionException e) {
                    // task-2 lands here (thread busy + queue full)
                    System.out.println("  task-" + id + " REJECTED → RejectedExecutionException thrown at caller");
                    System.out.println("             → caller can retry, circuit-break, or return error");
                }
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] AbortPolicy = fail-fast. Caller decides how to handle rejection.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S21 — Rejection policy: CallerRunsPolicy (backpressure)
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: CallerRunsPolicy = the thread that called execute() runs the task itself.
     *          Typically that's your main thread or HTTP handler thread.
     * EFFECT: submitting a task BLOCKS the caller while it runs the rejected task.
     *         This SLOWS DOWN task submission, giving workers time to catch up.
     *         This is natural BACKPRESSURE — no exception, no data loss, producer slows.
     * OBSERVE: task-2 submit takes ~300ms (main thread ran it, not pool).
     */
    static void s21_callerRunsPolicy_backpressure() throws InterruptedException {
        System.out.println("\n╔══ S21: CallerRunsPolicy — backpressure (submit slows down) ══╗");

        ThreadPoolExecutor exec = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(1),
            Executors.defaultThreadFactory(),
            new ThreadPoolExecutor.CallerRunsPolicy() // caller runs rejected task
        );

        try {
            for (int i = 0; i < 3; i++) {
                final int id = i;
                long before = System.currentTimeMillis();
                exec.execute(() -> {
                    try { Thread.sleep(300); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    System.out.println("  task-" + id + " ran on: " + Thread.currentThread().getName());
                });
                long submitTime = System.currentTimeMillis() - before;
                System.out.println("  submit task-" + id + " took ~" + submitTime + "ms"
                    + (submitTime > 100 ? " ← MAIN THREAD ran this! Pool was full." : ""));
                // task-0: fast submit (thread free)
                // task-1: fast submit (goes to queue)
                // task-2: slow ~300ms (main thread ran it — CallerRunsPolicy!)
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] CallerRunsPolicy = best backpressure. Producer slows naturally. No drops, no exceptions.");
        System.out.println("[RULE] Perfect for: HTTP servers (slows down accepting new requests when processing is slow).");
    }

    // ══════════════════════════════════════════════════════════════════
    // S22 — Rejection policies: DiscardPolicy and DiscardOldestPolicy
    // ══════════════════════════════════════════════════════════════════

    /*
     * DiscardPolicy:        silently drops the NEW task. No exception. No notification.
     *                       Use only when data loss is acceptable (telemetry, metrics sampling).
     * DiscardOldestPolicy:  drops the OLDEST task in the queue, then retries the new one.
     *                       Use when fresh data matters more than stale data (real-time feeds).
     */
    static void s22_discardPolicies() throws InterruptedException {
        System.out.println("\n╔══ S22: DiscardPolicy + DiscardOldestPolicy ══╗");

        // DiscardPolicy — silently drops new task
        System.out.println("[DiscardPolicy] silently drops rejected (new) task:");
        ThreadPoolExecutor discardExec = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(1),
            Executors.defaultThreadFactory(),
            new ThreadPoolExecutor.DiscardPolicy()
        );
        try {
            for (int i = 0; i < 3; i++) {
                final int id = i;
                discardExec.execute(() -> {
                    try { Thread.sleep(300); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    System.out.println("  task-" + id + " ran");
                });
                System.out.println("  submitted task-" + id + " (no exception even if dropped)");
            }
        } finally {
            shutdownAndAwait(discardExec);
        }
        System.out.println("  only task-0 and task-1 ran — task-2 silently dropped");

        // DiscardOldestPolicy — drops oldest queued, accepts new
        System.out.println("\n[DiscardOldestPolicy] drops OLDEST queued task, keeps newest:");
        ThreadPoolExecutor discardOldExec = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(2),
            Executors.defaultThreadFactory(),
            new ThreadPoolExecutor.DiscardOldestPolicy()
        );
        try {
            for (int i = 0; i < 5; i++) {
                final int id = i;
                discardOldExec.execute(() -> {
                    try { Thread.sleep(300); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    System.out.println("  task-" + id + " ran (lower IDs dropped for higher)");
                });
            }
        } finally {
            shutdownAndAwait(discardOldExec);
        }

        System.out.println("[RULE] DiscardPolicy = only for truly disposable tasks (metrics, audit logs).");
        System.out.println("[RULE] DiscardOldestPolicy = real-time feeds (latest price matters, old ones don't).");
    }

    // ══════════════════════════════════════════════════════════════════
    // S23 — Custom RejectedExecutionHandler: build your own
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: 4 built-in policies don't cover every case. Build your own.
     * REAL PATTERN: log the rejection, increment metric, push to dead-letter queue for retry.
     *               This way: no data loss, full observability, retries during off-peak.
     */
    static void s23_customRejectionHandler() throws InterruptedException {
        System.out.println("\n╔══ S23: Custom RejectedExecutionHandler ══╗");

        AtomicInteger rejectedCount = new AtomicInteger(0);
        List<Runnable> deadLetterQueue = new CopyOnWriteArrayList<>();

        ThreadPoolExecutor exec = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(1),
            Executors.defaultThreadFactory(),
            (runnable, executor) -> {
                // This is RejectedExecutionHandler.rejectedExecution(Runnable, ThreadPoolExecutor)
                int total = rejectedCount.incrementAndGet();
                deadLetterQueue.add(runnable);
                System.out.println("  [CustomHandler] task rejected! total=" + total
                    + " → pushed to dead-letter queue");
                // production: push to Redis list, SQS queue, Kafka topic for async retry
            }
        );

        try {
            for (int i = 0; i < 4; i++) {
                final int id = i;
                exec.execute(() -> {
                    try { Thread.sleep(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    System.out.println("  task-" + id + " executed normally");
                });
                System.out.println("  submitted task-" + id);
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("  total rejected: " + rejectedCount.get());
        System.out.println("  dead-letter size: " + deadLetterQueue.size()
            + " ← can replay these tasks during off-peak");

        System.out.println("[RULE] Production: custom handler = log + metric + dead-letter queue. Zero silent drops.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S24 — ThreadFactory: naming threads, daemon flag, priority
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: ThreadFactory controls how each worker thread is created.
     *          Default factory names threads "pool-N-thread-M" — useless in thread dumps.
     * PROBLEM 1: prod incident → thread dump → "pool-1-thread-3" → which service owns this?
     *            Named threads: "payment-worker-3" → immediately know what it's for.
     * DAEMON vs NON-DAEMON:
     *   daemon=false (default) → JVM waits for this thread before exit
     *   daemon=true            → JVM exits even if thread still running (background tasks only)
     */
    static void s24_threadFactory_namingAndDaemon() throws InterruptedException {
        System.out.println("\n╔══ S24: ThreadFactory — naming, daemon, priority ══╗");

        AtomicInteger counter = new AtomicInteger(1);
        ThreadFactory namedFactory = runnable -> {
            Thread t = new Thread(runnable);
            t.setName("payment-worker-" + counter.getAndIncrement());
            t.setDaemon(false);                    // JVM waits for these threads (important for payments!)
            t.setPriority(Thread.NORM_PRIORITY);   // explicit over implicit
            return t;
        };

        ExecutorService exec = Executors.newFixedThreadPool(3, namedFactory);
        try {
            for (int i = 0; i < 3; i++) {
                exec.execute(() ->
                    System.out.println("  running on: " + Thread.currentThread().getName()
                        + "  ← meaningful name visible in thread dump, logs, profiler")
                );
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[daemon=false] if process kills all non-daemon threads, JVM exits. Pool threads");
        System.out.println("  with daemon=false stay alive until shutdown() called.");
        System.out.println("[daemon=true ] background tasks: log flusher, metric reporter. JVM can exit without them.");

        System.out.println("[RULE] Always name threads meaningfully. Saves hours during production incidents.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S25 — UncaughtExceptionHandler: catch execute() exceptions
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: UncaughtExceptionHandler on a thread fires when an exception
     *          escapes the thread's run() method without being caught.
     *          execute() tasks have no Future to catch exceptions → handler fires.
     * PROBLEM: Without handler, execute() exceptions go to System.err at best,
     *          completely swallowed at worst. Production: you never know tasks crashed.
     */
    static void s25_uncaughtExceptionHandler() throws InterruptedException {
        System.out.println("\n╔══ S25: UncaughtExceptionHandler — catch execute() exceptions ══╗");

        // WRONG: no handler — exception silently lost (we saw this in S4)
        System.out.println("[WRONG] Without UncaughtExceptionHandler (see S4 — exception lost)");

        // RIGHT: ThreadFactory sets handler on every thread in the pool
        ThreadFactory factoryWithHandler = runnable -> {
            Thread t = new Thread(runnable);
            t.setName("worker-" + Thread.activeCount());
            t.setUncaughtExceptionHandler((thread, ex) -> {
                System.out.println("  [UncaughtHandler] thread=" + thread.getName()
                    + " | " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
                System.out.println("  [UncaughtHandler] production: log.error, alert PagerDuty, push to error tracker");
            });
            return t;
        };

        ExecutorService exec = Executors.newFixedThreadPool(2, factoryWithHandler);
        try {
            exec.execute(() ->
                System.out.println("  normal task on: " + Thread.currentThread().getName()));

            exec.execute(() -> {
                System.out.println("  crashing task on: " + Thread.currentThread().getName());
                throw new RuntimeException("crash — UncaughtExceptionHandler will catch this!");
            });

            exec.execute(() ->
                System.out.println("  another normal task — pool keeps running after the crash"));
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] UncaughtExceptionHandler = production necessity for execute() tasks.");
        System.out.println("[RULE] Pool KEEPS RUNNING after exception — handler fires, thread returns to pool.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S26 — UncaughtExceptionHandler vs submit(): handler does NOT fire
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONSTRAINT: UncaughtExceptionHandler fires for execute() exceptions.
     *             For submit(), the exception is CAPTURED by Future — handler does NOT fire.
     * PROBLEM: if you rely on handler to log ALL errors, submit() errors are invisible.
     *          You must also handle ExecutionException from future.get().
     */
    static void s26_uncaughtHandler_vsSubmit() throws InterruptedException {
        System.out.println("\n╔══ S26: UncaughtExceptionHandler + submit() — handler does NOT fire ══╗");

        ThreadFactory f = r -> {
            Thread t = new Thread(r, "worker");
            t.setUncaughtExceptionHandler((thread, ex) ->
                System.out.println("  [UncaughtHandler] FIRED for thread=" + thread.getName()
                    + " | " + ex.getMessage())
            );
            return t;
        };

        ExecutorService exec = Executors.newSingleThreadExecutor(f);
        try {
            // execute(): handler fires
            System.out.println("[execute] crashing task:");
            exec.execute(() -> { throw new RuntimeException("execute crash"); });
            Thread.sleep(200); // let it crash

            // submit(): handler does NOT fire — Future holds the exception
            System.out.println("[submit]  crashing task:");
            Future<?> future = exec.submit(() -> { throw new RuntimeException("submit crash"); });
            try {
                future.get();
            } catch (ExecutionException e) {
                System.out.println("  [future.get()] caught: " + e.getCause().getMessage()
                    + " ← handler was NOT fired, Future held it");
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] Handler fires for execute() only. submit() exceptions live in Future — check future.get().");
    }

    // ══════════════════════════════════════════════════════════════════
    // S27 — beforeExecute / afterExecute: hooks for context and timing
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: ThreadPoolExecutor has protected methods you can override:
     *   beforeExecute(Thread t, Runnable r) → called before task starts on thread t
     *   afterExecute(Runnable r, Throwable t) → called after task finishes
     * USE CASE: propagate MDC trace IDs, measure task duration, clean up resources.
     *           Spring Boot uses exactly this to propagate request context to async tasks.
     */
    static void s27_beforeAfterExecuteHooks() throws InterruptedException {
        System.out.println("\n╔══ S27: beforeExecute/afterExecute — context propagation + timing ══╗");

        ThreadPoolExecutor exec = new ThreadPoolExecutor(
            2, 2, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>()
        ) {
            private final ThreadLocal<Long> taskStartMs = new ThreadLocal<>();

            @Override
            protected void beforeExecute(Thread t, Runnable r) {
                super.beforeExecute(t, r);
                taskStartMs.set(System.currentTimeMillis());
                System.out.println("  [before] thread=" + t.getName() + " | task starting");
                // production: MDC.put("traceId", extractTraceId(r))
                //             SecurityContextHolder.setContext(parentContext)
            }

            @Override
            protected void afterExecute(Runnable r, Throwable t) {
                super.afterExecute(r, t);
                long elapsed = System.currentTimeMillis() - taskStartMs.get();
                taskStartMs.remove(); // MUST remove — thread is reused, ThreadLocal persists!
                System.out.println("  [after ] elapsed=" + elapsed + "ms"
                    + (t != null ? " | FAILED: " + t.getMessage() : " | OK"));
                // production: MDC.clear(), metrics.record(elapsed), release DB connection
            }
        };

        try {
            exec.execute(() -> {
                try { Thread.sleep(150); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                System.out.println("  [task] normal task done");
            });
            exec.execute(() -> {
                try { Thread.sleep(80); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                System.out.println("  [task] this will crash next...");
                throw new RuntimeException("intentional crash");
            });
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] beforeExecute/afterExecute = the right place for cross-cutting concerns in pools.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S28 — afterExecute catches execute() exceptions via Throwable param
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: afterExecute(Runnable r, Throwable t) — the Throwable t is:
     *   NON-NULL for execute() that threw (third way to catch execute exceptions)
     *   NULL for submit() — Future captured the exception instead
     *   NULL for tasks that completed normally
     *
     * This is ALTERNATIVE to UncaughtExceptionHandler — both work for execute().
     * Key difference: afterExecute fires on the same thread, before it's returned to pool.
     */
    static void s28_afterExecute_catchesExceptions() throws InterruptedException {
        System.out.println("\n╔══ S28: afterExecute — catching execute() exceptions via Throwable ══╗");

        ThreadPoolExecutor exec = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>()
        ) {
            @Override
            protected void afterExecute(Runnable r, Throwable t) {
                super.afterExecute(r, t);
                if (t != null) {
                    System.out.println("  [afterExecute] execute() exception caught: " + t.getMessage());
                } else {
                    System.out.println("  [afterExecute] completed OK (or submit — Future holds any exception)");
                }
            }
        };

        try {
            // execute() crash → Throwable non-null in afterExecute
            exec.execute(() -> {
                System.out.println("  [execute] about to crash");
                throw new RuntimeException("execute crash — afterExecute sees this");
            });
            Thread.sleep(100);

            // submit() crash → Throwable NULL in afterExecute (Future holds it)
            Future<?> f = exec.submit(() -> {
                System.out.println("  [submit] about to crash");
                throw new RuntimeException("submit crash — afterExecute does NOT see this");
            });
            try {
                f.get();
            } catch (ExecutionException e) {
                System.out.println("  [future.get()] caught submit exception: " + e.getCause().getMessage());
            }
        } finally {
            shutdownAndAwait(exec);
        }

        System.out.println("[RULE] afterExecute catches execute() exceptions. For submit(), always check future.get().");
        System.out.println("[RULE] Three ways to catch execute() errors: UncaughtExceptionHandler, afterExecute, or switch to submit().");
    }

    // ══════════════════════════════════════════════════════════════════
    // S29 — ThreadLocal in pools: what it is, why it's dangerous
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: ThreadLocal<T> = each thread has its own independent copy of T.
     *          Thread A sets value → Thread B gets null (different copy).
     *          Safe in normal thread-per-request model.
     * PROBLEM: in a THREAD POOL, threads are REUSED. Task 1 on thread A sets a value.
     *          Task 2 later runs on the SAME thread A → sees Task 1's leftover value.
     *          Cross-task contamination. This is the leak.
     */
    static void s29_threadLocal_concept() throws InterruptedException {
        System.out.println("\n╔══ S29: ThreadLocal — concept + why it's dangerous in pools ══╗");

        ThreadLocal<String> ctx = new ThreadLocal<>();

        // First: show ThreadLocal isolation between DIFFERENT threads (correct behavior)
        System.out.println("[ThreadLocal isolation between different threads]:");
        ExecutorService exec = Executors.newFixedThreadPool(2);
        try {
            exec.submit(() -> {
                ctx.set("thread-A-value");
                Thread.sleep(100);
                System.out.println("  thread-A sees: " + ctx.get()); // its own value
                ctx.remove();
                return null;
            }).get();

            exec.submit(() -> {
                System.out.println("  thread-B (never set) sees: " + ctx.get() + " ← null, isolated");
                return null;
            }).get();
        } catch (ExecutionException e) { e.printStackTrace(); }
        finally { shutdownAndAwait(exec); }

        System.out.println("[RULE] ThreadLocal = thread-scoped variable. Different threads = different values.");
        System.out.println("[NEXT] In thread pool, same thread runs multiple tasks → contamination risk. See S30.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S30 — ThreadLocal leak: wrong pattern causes cross-task contamination
    // ══════════════════════════════════════════════════════════════════

    /*
     * PROBLEM: 1 thread handles multiple tasks in sequence.
     *          Task-1 sets ThreadLocal. Task-2 runs on same thread later.
     *          Task-2 never set it — but sees Task-1's value. Contamination.
     * IN PROD: user-A's request context leaks into user-B's request. Security breach.
     */
    static void s30_threadLocalLeak_wrong() throws InterruptedException {
        System.out.println("\n╔══ S30: ThreadLocal contamination — WRONG (no cleanup) ══╗");

        ThreadLocal<String> userCtx = new ThreadLocal<>();
        ExecutorService exec = Executors.newFixedThreadPool(1); // 1 thread = guaranteed reuse

        try {
            // Task-1: alice's request — sets context, forgets to remove
            exec.submit(() -> {
                userCtx.set("userId=alice, role=ADMIN");
                System.out.println("[task-1] set: " + userCtx.get());
                // WRONG: no userCtx.remove() — value persists on this thread!
                return null;
            }).get();

            // Task-2: bob's request — runs on same thread, never set ctx
            exec.submit(() -> {
                System.out.println("[task-2] never set context, but sees: " + userCtx.get()
                    + " ← ALICE'S DATA! Security breach!");
                // In production: bob is seeing alice's admin role → privilege escalation
                return null;
            }).get();
        } catch (ExecutionException e) { e.printStackTrace(); }
        finally { shutdownAndAwait(exec); }

        System.out.println("[RULE] NEVER skip ThreadLocal.remove() in a pooled thread. Leads to data leaks.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S31 — ThreadLocal: correct pattern with try-finally cleanup
    // ══════════════════════════════════════════════════════════════════

    /*
     * RIGHT PATTERN: set ThreadLocal in try block, ALWAYS remove in finally.
     *                Finally ensures cleanup even if task throws an exception.
     * VERIFY: task after cleanup sees null — no contamination.
     */
    static void s31_threadLocalLeak_rightPattern() throws InterruptedException {
        System.out.println("\n╔══ S31: ThreadLocal — correct cleanup pattern ══╗");

        ThreadLocal<String> userCtx = new ThreadLocal<>();
        ExecutorService exec = Executors.newFixedThreadPool(1);

        try {
            // RIGHT: set in try, remove in finally
            exec.submit(() -> {
                try {
                    userCtx.set("userId=alice, role=ADMIN");
                    System.out.println("[task-1] context: " + userCtx.get());
                    // do work — even if work throws, finally runs
                } finally {
                    userCtx.remove(); // ALWAYS runs, even on exception
                    System.out.println("[task-1] cleaned up");
                }
                return null;
            }).get();

            // Verify: next task on same thread sees null
            exec.submit(() -> {
                System.out.println("[task-2] context after cleanup: " + userCtx.get()
                    + " ← null! No contamination.");
                return null;
            }).get();

        } catch (ExecutionException e) { e.printStackTrace(); }
        finally { shutdownAndAwait(exec); }

        System.out.println("[RULE] Pattern: try { set() } finally { remove() }. No exceptions. Every pooled task.");
        System.out.println("[RULE] Also: InheritableThreadLocal propagates to child threads — another source of leaks.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S32 — ScheduledExecutorService: one-shot schedule()
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: ScheduledExecutorService extends ExecutorService with time-based methods.
     *          schedule(task, delay, unit) = run ONCE after specified delay.
     * USE CASE: deferred execution — "send reminder email 1 hour after signup".
     */
    static void s32_scheduled_oneShot() throws InterruptedException {
        System.out.println("\n╔══ S32: ScheduledExecutorService — one-shot delay ══╗");

        ScheduledExecutorService sched = Executors.newScheduledThreadPool(1);
        try {
            long start = System.currentTimeMillis();
            System.out.println("[schedule] submitting one-shot task with 300ms delay");

            ScheduledFuture<String> future = sched.schedule(() -> {
                System.out.println("[task] fired after ~" + (System.currentTimeMillis() - start) + "ms");
                return "one-shot result";
            }, 300, TimeUnit.MILLISECONDS);

            System.out.println("[main] returns immediately. Task scheduled, not yet run.");
            System.out.println("[main] future.getDelay() = " + future.getDelay(TimeUnit.MILLISECONDS) + "ms remaining");

            try {
                String result = future.get(); // block until it runs
                System.out.println("[main] got result: " + result);
            } catch (ExecutionException e) { e.printStackTrace(); }

        } finally {
            shutdownAndAwait(sched);
        }

        System.out.println("[RULE] schedule() = one-shot after delay. Returns ScheduledFuture — can get(), cancel().");
    }

    // ══════════════════════════════════════════════════════════════════
    // S33 — scheduleAtFixedRate(): interval from START of task
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: scheduleAtFixedRate(task, initialDelay, period, unit)
     *          Fires task every `period` ms, measured from START of each run.
     * USE CASE: heartbeat every 30s, push metrics every 10s, cron-like wall-clock ticks.
     * BEHAVIOR: tick at t=0, t=period, t=2*period, t=3*period...
     */
    static void s33_scheduleAtFixedRate() throws InterruptedException {
        System.out.println("\n╔══ S33: scheduleAtFixedRate() — interval from START ══╗");

        ScheduledExecutorService sched = Executors.newScheduledThreadPool(1);
        AtomicInteger tickCount = new AtomicInteger(0);
        long start = System.currentTimeMillis();

        ScheduledFuture<?> future = sched.scheduleAtFixedRate(() -> {
            int n = tickCount.incrementAndGet();
            System.out.printf("  [tick-%d] at ~%dms%n", n, System.currentTimeMillis() - start);
        }, 100, 250, TimeUnit.MILLISECONDS);
        // fires at: t=100, t=350, t=600, t=850 ...

        Thread.sleep(1100);
        future.cancel(false); // false = don't interrupt if currently running

        try { shutdownAndAwait(sched); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }

        System.out.println("[RULE] fixedRate: period measured from START. Good for wall-clock schedules.");
        System.out.println("[RULE] If task takes LONGER than period → back-to-back runs (no skip, no overlap per thread).");
    }

    // ══════════════════════════════════════════════════════════════════
    // S34 — scheduleWithFixedDelay(): cooldown from END of task
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: scheduleWithFixedDelay(task, initialDelay, delay, unit)
     *          Waits `delay` ms AFTER task finishes before starting next run.
     * USE CASE: polling external API — wait between runs regardless of how long poll took.
     *           Retry loops — breathing room between attempts.
     * BEHAVIOR: task ends at t=X → next fires at t=X+delay.
     */
    static void s34_scheduleWithFixedDelay() throws InterruptedException {
        System.out.println("\n╔══ S34: scheduleWithFixedDelay() — cooldown from END ══╗");

        ScheduledExecutorService sched = Executors.newScheduledThreadPool(1);
        AtomicInteger tickCount = new AtomicInteger(0);
        long start = System.currentTimeMillis();

        ScheduledFuture<?> future = sched.scheduleWithFixedDelay(() -> {
            int n = tickCount.incrementAndGet();
            long fireTime = System.currentTimeMillis() - start;
            System.out.printf("  [tick-%d] fired at ~%dms, running for 80ms%n", n, fireTime);
            try { Thread.sleep(80); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            System.out.printf("  [tick-%d] done at ~%dms, next fires in 250ms%n",
                n, System.currentTimeMillis() - start);
        }, 100, 250, TimeUnit.MILLISECONDS);
        // fires at: t=100, ends t=180, next t=430, ends t=510, next t=760 ...

        Thread.sleep(1100);
        future.cancel(false);

        try { shutdownAndAwait(sched); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }

        System.out.println("[RULE] fixedDelay: delay measured from END. Good for polling, retries with breathing room.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S35 — fixedRate vs fixedDelay: what happens when task is SLOW
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONSTRAINT: what if your task takes LONGER than the period/delay?
     *   fixedRate: task=500ms, period=250ms → task finishes, next fires IMMEDIATELY (back-to-back)
     *              Does NOT skip, does NOT overlap (same thread). Runs as fast as possible.
     *   fixedDelay: task=500ms, delay=250ms → task finishes, then waits 250ms, then runs again.
     *               Gap is ALWAYS there regardless of how long task takes.
     */
    static void s35_fixedRate_vs_fixedDelay_slowTask() throws InterruptedException {
        System.out.println("\n╔══ S35: fixedRate vs fixedDelay — when task is SLOW ══╗");

        ScheduledExecutorService sched = Executors.newScheduledThreadPool(2);
        long start = System.currentTimeMillis();

        // fixedRate: period=200ms, task takes 400ms → back-to-back after each completes
        System.out.println("[fixedRate] period=200ms, task=400ms → back-to-back (no 200ms gap):");
        ScheduledFuture<?> rate = sched.scheduleAtFixedRate(() -> {
            long t = System.currentTimeMillis() - start;
            System.out.printf("  [rate] fired at %dms, working 400ms...%n", t);
            try { Thread.sleep(400); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, 0, 200, TimeUnit.MILLISECONDS);

        // fixedDelay: delay=200ms, task takes 400ms → 400ms task + 200ms gap = 600ms cycle
        System.out.println("[fixedDelay] delay=200ms, task=400ms → 600ms cycle (400+200):");
        ScheduledFuture<?> delay = sched.scheduleWithFixedDelay(() -> {
            long t = System.currentTimeMillis() - start;
            System.out.printf("  [delay] fired at %dms, working 400ms...%n", t);
            try { Thread.sleep(400); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, 0, 200, TimeUnit.MILLISECONDS);

        Thread.sleep(1400);
        rate.cancel(false);
        delay.cancel(false);
        shutdownAndAwait(sched);

        System.out.println("[RULE] fixedRate slow task: back-to-back (no gap). fixedDelay slow task: gap always honored.");
        System.out.println("[RULE] If task duration matters → fixedDelay. If wall-clock cadence matters → fixedRate.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S36 — Pool monitoring: production health metrics
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: ThreadPoolExecutor exposes runtime metrics.
     *          In production: push to Prometheus gauge, Micrometer, Grafana dashboard.
     * ALERT THRESHOLDS:
     *   queueUtilization > 80%  → queue pressure, tasks piling up, consider more threads
     *   activeCount == maxPool  → thread pressure, all threads busy, rejections imminent
     */
    static void s36_poolMonitoring() throws InterruptedException {
        System.out.println("\n╔══ S36: Pool monitoring — production health metrics ══╗");

        ThreadPoolExecutor exec = new ThreadPoolExecutor(
            2, 4, 30L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(8)
        );

        try {
            for (int i = 0; i < 6; i++) {
                final int id = i;
                exec.execute(() -> {
                    try { Thread.sleep(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    System.out.println("  task-" + id + " done");
                });
            }
            Thread.sleep(80); // let tasks start

            int qSize = exec.getQueue().size();
            int qRemaining = ((ArrayBlockingQueue<?>) exec.getQueue()).remainingCapacity();
            int qTotal = qSize + qRemaining;
            double qPct = 100.0 * qSize / qTotal;

            System.out.println("\n  ── Pool Health Snapshot ──────────────────────");
            System.out.printf ("  poolSize         (current threads):  %d%n",  exec.getPoolSize());
            System.out.printf ("  activeCount      (running tasks):    %d%n",  exec.getActiveCount());
            System.out.printf ("  queueSize        (tasks waiting):    %d%n",  exec.getQueue().size());
            System.out.printf ("  taskCount        (total submitted):  %d%n",  exec.getTaskCount());
            System.out.printf ("  completedCount   (finished so far):  %d%n",  exec.getCompletedTaskCount());
            System.out.printf ("  largestPoolSize  (peak thread count):%d%n",  exec.getLargestPoolSize());
            System.out.printf ("  queueUtilization:                    %.0f%%%n", qPct);

            System.out.println("\n  ── Alerts ────────────────────────────────────");
            System.out.println("  pool saturated (active=max)? " + (exec.getActiveCount() == exec.getMaximumPoolSize()));
            System.out.println("  queue >80%?                  " + (qPct > 80));

        } finally {
            shutdownAndAwait(exec);
        }
        System.out.printf("  completedCount after finish: %d%n", exec.getCompletedTaskCount());

        System.out.println("[RULE] Monitor queueSize% and activeCount==max. Alert before rejections happen.");
        System.out.println("[RULE] largestPoolSize = peak load ever seen — use for right-sizing corePoolSize.");
    }

    // ══════════════════════════════════════════════════════════════════
    // MAIN — runs all 36 scenarios in teaching order
    // ══════════════════════════════════════════════════════════════════
    public static void main(String[] args) throws InterruptedException {
        // Foundation
        s1_rawThreadProblem();
        s2_threadPoolReuse();

        // execute()
        s3_execute_mechanics();
        s4_execute_exceptionLost();

        // submit() + Future
        s5_future_conceptAndWrongAssignment();
        s6_submit_exceptionCaptured();
        s7_submitRunnable_nullTrap();

        // future.get()
        s8_futureGet_sequentialTrap();
        s9_futureGet_timeout();

        // Lifecycle
        s10_shutdown_graceful();
        s11_shutdownNow_cooperative();
        s12_poolLifecycleStates();

        // Batch
        s13_invokeAll_basics();
        s14_invokeAll_partialFailure();
        s15_invokeAny_fastest();
        s16_invokeAny_allFail();

        // Building the pool
        s17_factoryMethodDangers();
        s18_threadPoolExecutor_params();
        s19_threeStepRule_live();

        // Rejection policies
        s20_abortPolicy();
        s21_callerRunsPolicy_backpressure();
        s22_discardPolicies();
        s23_customRejectionHandler();

        // ThreadFactory
        s24_threadFactory_namingAndDaemon();
        s25_uncaughtExceptionHandler();
        s26_uncaughtHandler_vsSubmit();

        // Hooks
        s27_beforeAfterExecuteHooks();
        s28_afterExecute_catchesExceptions();

        // ThreadLocal
        s29_threadLocal_concept();
        s30_threadLocalLeak_wrong();
        s31_threadLocalLeak_rightPattern();

        // Scheduled
        s32_scheduled_oneShot();
        s33_scheduleAtFixedRate();
        s34_scheduleWithFixedDelay();
        s35_fixedRate_vs_fixedDelay_slowTask();

        // Monitoring
        s36_poolMonitoring();

        System.out.println("\n╔══ ALL 36 SCENARIOS COMPLETE ══╗");
    }
}
