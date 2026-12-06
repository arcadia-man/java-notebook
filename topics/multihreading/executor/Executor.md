# Executor Framework — Concepts & Mental Models

---

## Why ExecutorService?

**Problem with raw threads:**

| Raw Thread Issue | What Goes Wrong |
|---|---|
| OS thread per task | ~1MB stack each; OS context-switching overhead; thousands → OOM |
| No reuse | Thread creation is expensive; destroyed after one task |
| No backpressure | Producer can create unlimited threads under load |
| No lifecycle | No clean way to wait for all tasks or shut down |
| `run()` returns void | Can't get results or propagate exceptions |

**ExecutorService fixes all of this:** thread pool reuses OS threads, tasks queue up, bounded concurrency, clean shutdown API, `Future<T>` for results.

---

## The Interface Hierarchy

```
Executor                          — just execute(Runnable)
  └── ExecutorService             — submit, shutdown, invokeAll, invokeAny
        ├── ThreadPoolExecutor    — configurable engine (the real class behind factories)
        └── ScheduledExecutorService
              └── ScheduledThreadPoolExecutor
```

---

## Factory Methods — What They Create

| Factory | Core | Max | Queue | Hidden Risk |
|---|---|---|---|---|
| `newFixedThreadPool(n)` | n | n | `LinkedBlockingQueue(MAX_VALUE)` unbounded | OOM if producer is fast |
| `newCachedThreadPool()` | 0 | `MAX_VALUE` | `SynchronousQueue` (no buffer) | Unlimited threads under load → starvation |
| `newSingleThreadExecutor()` | 1 | 1 | `LinkedBlockingQueue(MAX_VALUE)` unbounded | OOM; but survives thread death (restarts) |
| `newScheduledThreadPool(n)` | n | `MAX_VALUE` | `DelayedWorkQueue` | Use only for delayed/periodic tasks |
| `newVirtualThreadPerTaskExecutor()` | — | — | One VT per task, no pool | Java 21+; do not use for CPU-bound work |

**Production rule:** prefer constructing `ThreadPoolExecutor` directly with an `ArrayBlockingQueue(n)` to control both thread count and queue depth.

---

## execute() vs submit()

| | `execute(Runnable)` | `submit(Callable<T>)` |
|---|---|---|
| Returns | void | `Future<T>` |
| Exception | Silently swallowed (or UncaughtExceptionHandler) | Captured inside Future; thrown on `get()` |
| Use when | Fire-and-forget, no result needed | Need result or exception handling |

**The Future contract:** `submit()` returns immediately. The task hasn't run yet. The `Future` is a promise — call `get()` when you're ready to wait for the result.

```java
Future<Integer> f = executor.submit(() -> compute());
// ... do other work ...
Integer result = f.get();   // blocks here until task completes
```

---

## Future — Key Methods

| Method | Behavior |
|---|---|
| `get()` | Blocks indefinitely; throws `ExecutionException` wrapping task's exception |
| `get(n, unit)` | Blocks at most N; throws `TimeoutException` if still running |
| `isDone()` | Non-blocking check: true if complete, cancelled, or failed |
| `cancel(mayInterrupt)` | Attempts cancellation; `true` = may interrupt running thread |

**Unwrap task exception:** `ExecutionException.getCause()` gives you the original.

**Submit-all-then-collect pattern** (critical for parallelism):

```
WRONG:  submit task 1 → get() → submit task 2 → get() → ...  (sequential!)
RIGHT:  submit task 1, 2, 3  →  collect get() after all submitted  (parallel)
```

---

## Shutdown Lifecycle

```
pool.shutdown()                          // stop accepting new tasks; queued tasks finish
if (!pool.awaitTermination(5, SECONDS))
    pool.shutdownNow()                   // interrupt running tasks; returns unstarted list
    pool.awaitTermination(5, SECONDS)    // wait for interrupted tasks to stop
```

| | `shutdown()` | `shutdownNow()` |
|---|---|---|
| New tasks | Rejected | Rejected |
| Queued tasks | Run to completion | Returned as `List<Runnable>` (unstarted) |
| Running tasks | Let finish | Send interrupt signal (cooperative) |

**Missing `awaitTermination`:** `shutdown()` returns immediately. If `main()` exits, JVM may terminate before tasks complete.

**`shutdownNow()` interrupt is cooperative:** the task must check `Thread.isInterrupted()` or respond to `InterruptedException` — it is not a forcible kill.

---

## ThreadPoolExecutor Parameters

```
new ThreadPoolExecutor(
    corePoolSize,       // threads kept alive even when idle
    maxPoolSize,        // max threads when queue is full
    keepAliveTime,      // idle non-core threads die after this
    TimeUnit,
    workQueue,          // where tasks wait
    threadFactory,      // how threads are named/configured
    rejectionHandler    // what to do when both queue and pool are full
)
```

**How the pool decides what to do with a new task:**

```
threads < core?          → create new thread immediately
threads >= core?         → add to queue
queue full AND threads < max?  → create extra thread (above core)
queue full AND threads = max?  → apply rejection policy
```

**Key insight:** extra threads (above core) are only created when the queue is full. `newFixedThreadPool` uses an unbounded queue, so extra threads are never created — maxPoolSize is meaningless.

### Queue Strategy

| Queue | Bounded? | Behavior |
|---|---|---|
| `ArrayBlockingQueue(n)` | Yes | Backpressure; safest for production |
| `LinkedBlockingQueue(n)` | Yes (bounded) | Good alternative |
| `LinkedBlockingQueue()` | No (unbounded) | Used by `newFixedThreadPool`; OOM risk |
| `SynchronousQueue` | No buffer | Direct handoff; forces thread creation; used by `newCachedThreadPool` |

---

## Rejection Policies

Triggered when: queue is full AND threads = maxPoolSize.

| Policy | Behavior | Use When |
|---|---|---|
| `AbortPolicy` (default) | Throws `RejectedExecutionException` | Fail-fast; caller must handle |
| `CallerRunsPolicy` | Caller thread runs the task | Natural backpressure — slows the producer |
| `DiscardPolicy` | Silently drops the new task | OK to lose (telemetry, metrics) |
| `DiscardOldestPolicy` | Drops oldest queued task, retries new | Fresh data matters more than old |

**`CallerRunsPolicy` is clever:** when the pool is saturated, the submitting thread runs the task itself. This slows task submission naturally — no crash, no data loss, just slower.

---

## CompletableFuture — Non-Blocking Pipeline

`Future.get()` always blocks the calling thread. `CompletableFuture` lets you chain steps that run when the previous step completes — no blocking.

| Method | Role | Analogy |
|---|---|---|
| `supplyAsync(Supplier)` | Start async computation | Source |
| `thenApply(fn)` | Transform result | `Stream.map` |
| `thenCompose(fn)` | Chain into another async op | `Stream.flatMap` |
| `thenCombine(other, fn)` | Merge two independent futures | Zip |
| `thenAccept(Consumer)` | Consume result (no return) | Terminal |
| `thenRun(Runnable)` | Run after, no access to result | Side effect |
| `exceptionally(fn)` | Handle exception, return fallback | Error path only |
| `handle(BiFunction)` | Handle both success and failure | Always runs |
| `allOf(futures...)` | Complete when ALL complete | Returns `CF<Void>` |
| `anyOf(futures...)` | Complete when ANY completes | Returns `CF<Object>` |

**`thenApply` vs `thenCompose`:**
- `thenApply(fn)` — fn returns a plain value → use when the next step is synchronous
- `thenCompose(fn)` — fn returns a `CompletableFuture` → use when the next step is itself async; avoids `CF<CF<T>>`

---

## ScheduledExecutorService

| Method | Behavior |
|---|---|
| `schedule(task, delay, unit)` | Run once after delay |
| `scheduleAtFixedRate(task, init, period, unit)` | Timer ticks from start of last run; back-to-back if task overruns |
| `scheduleWithFixedDelay(task, init, delay, unit)` | Delay measured from end of last run; breathing room between runs |

**When to choose:** `AtFixedRate` for heartbeats and metrics (wall-clock regularity). `WithFixedDelay` for polling and retries (cooldown after each run).

---

## Common Traps

| Trap | Why It Fails | Fix |
|---|---|---|
| `execute()` for tasks that can throw | Exception silently lost | Use `submit()`, or set `UncaughtExceptionHandler` |
| `submit()` without `get()` | Exception swallowed inside Future; you never see it | Always call `get()` or handle the future |
| `Future.get()` inside submission loop | Sequential, not parallel — defeats the pool | Submit all first, collect results after |
| `Future.get()` without timeout | Blocks forever if task hangs | Always `get(n, unit)` in production |
| `newCachedThreadPool()` under load | Unbounded thread creation; OOM | Use `ThreadPoolExecutor` with bounded queue |
| `newFixedThreadPool` with fast producer | Unbounded queue fills heap | Use `ArrayBlockingQueue(n)` with `CallerRunsPolicy` |
| `shutdown()` without `awaitTermination` | JVM may exit before tasks finish | Always follow with `awaitTermination` |
| Catching `InterruptedException` without restoring | Shutdown signal lost; tasks ignore interrupt | `Thread.currentThread().interrupt()` in catch |
