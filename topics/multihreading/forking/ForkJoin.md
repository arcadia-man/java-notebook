# ForkJoin · CompletableFuture · Virtual Threads — Concepts & Mental Models

---

## ForkJoin Framework

### The Problem It Solves

`ExecutorService` works well for independent tasks. It fails when a large problem must be **split recursively, solved in parallel, and merged back** — because tasks create subtasks dynamically.

```
sum(arr[0..N])
  ├── sum(arr[0..N/2])
  │      ├── sum(arr[0..N/4])    ← subtask creates more subtasks
  │      └── sum(arr[N/4..N/2])
  └── sum(arr[N/2..N])
         ├── sum(arr[N/2..3N/4])
         └── sum(arr[3N/4..N])
```

ForkJoin is designed for exactly this: **CPU-bound divide-and-conquer**.

### Work-Stealing

Idle threads steal tasks from the **back** of busy threads' deques. All workers stay busy even when task sizes are uneven. This is what makes ForkJoin efficient — no central bottleneck, no idle threads waiting for the slow task.

```
Thread 1 deque:  [task-A] [task-B] [task-C]  ← Thread 1 takes from front
Thread 2 deque:  (empty)                      ← Thread 2 steals task-C from back of Thread 1
```

### RecursiveTask vs RecursiveAction

| | `RecursiveTask<V>` | `RecursiveAction` |
|---|---|---|
| Returns | V (value) | void |
| Override | `V compute()` | `void compute()` |
| Use for | sum, count, find, reduce | in-place sort, fill, transform |

### The fork/join Pattern

```java
if (size <= THRESHOLD) {
    return computeDirectly();   // base case — solve sequentially
}
LeftTask left = new LeftTask(...);
left.fork();                    // async: submit left to pool
long right = new RightTask(...).compute();  // run right on THIS thread
return right + left.join();     // wait for left, merge
```

**Why fork left, compute right (not fork both)?**
Forking both means the calling thread goes idle waiting for two queued tasks. Fork left + compute right means the calling thread does useful work while left runs in parallel. Better throughput.

### Threshold Tuning

| Threshold | Effect |
|---|---|
| Too small (e.g. 1) | Huge number of tiny tasks; fork/join overhead dominates |
| Too large (e.g. full array) | No split, no parallelism — single task does everything |
| Typical starting point | 1,000–10,000 elements; benchmark for your workload |

### commonPool vs Custom Pool

| | `ForkJoinPool.commonPool()` | Custom `ForkJoinPool` |
|---|---|---|
| Scope | JVM-wide, shared with `parallelStream()` | Isolated; you own lifecycle |
| `shutdown()` | No-op — silently ignored | Safe to shut down |
| Blocking tasks | Starves parallel streams and CF | Use custom pool to isolate |
| Parallelism | `CPU cores - 1` | You configure |

**Rule:** Never block inside a `commonPool` task. Blocking a worker thread starves every other user of the pool (parallel streams, `CompletableFuture.supplyAsync()`).

### When to Use ForkJoin

| Situation | Use ForkJoin? | Why |
|---|---|---|
| CPU-bound divide-and-conquer (sum, sort, search) | Yes | Work-stealing keeps all cores busy |
| I/O-bound tasks (DB, HTTP) | No | Blocking wastes worker threads; use VirtualThreads |
| Tiny arrays (< 1000 elements) | No | Fork overhead exceeds parallel gain |
| Overlapping subproblems (naive Fibonacci) | No | 2^n tasks created; exponential overhead |
| `parallelStream()` | Uses ForkJoin internally | Feeds `commonPool`; don't mix with custom FJ tasks |

---

## CompletableFuture — Pipeline Model

### The Problem with Future

`Future.get()` always blocks the calling thread. You can't chain steps without blocking between each one. Two futures can't be combined without blocking on both. No inline error recovery.

`CompletableFuture` solves this with a **non-blocking pipeline**: each step runs a callback when the previous step completes. No thread blocks waiting.

### Stage Methods — Taxonomy

**Start:**

| Method | Use |
|---|---|
| `supplyAsync(Supplier)` | Async computation with return value; uses `commonPool` |
| `supplyAsync(Supplier, executor)` | Same, on your executor |
| `runAsync(Runnable)` | Async, no return value |
| `completedFuture(value)` | Pre-resolved; useful for cache hits, stubs |

**Transform:**

| Method | Analogy | Notes |
|---|---|---|
| `thenApply(fn)` | `map` | fn is sync; returns plain value |
| `thenCompose(fn)` | `flatMap` | fn returns `CF<U>`; avoids `CF<CF<T>>` |
| `thenAccept(Consumer)` | consume result | Returns `CF<Void>` |
| `thenRun(Runnable)` | side effect | No access to result |

**Combine:**

| Method | Use |
|---|---|
| `thenCombine(other, BiFunction)` | Two futures run in parallel; merge both results |
| `allOf(futures...)` | Wait for ALL to complete; returns `CF<Void>` |
| `anyOf(futures...)` | Complete when ANY completes; returns `CF<Object>` (untyped) |

**Error Handling:**

| Method | When It Runs | Can Change Result? |
|---|---|---|
| `exceptionally(fn)` | Error path only; return fallback | Yes |
| `handle(BiFunction<T, Throwable, R>)` | Always (success or failure) | Yes |
| `whenComplete(BiConsumer)` | Always; observe only | No |

**Timeout (Java 9):**

| Method | Behavior |
|---|---|
| `orTimeout(n, unit)` | `TimeoutException` if not done in time |
| `completeOnTimeout(val, n, unit)` | Use fallback value if not done in time |

### thenApply vs thenCompose — The Key Distinction

```
thenApply:   fn returns T       →  result is CF<T>          (use for sync transform)
thenCompose: fn returns CF<T>   →  result is CF<T> (flat)   (use for async step)

Wrong:  thenApply(id -> fetchAsync(id))   →  CF<CF<String>>  (nested, broken)
Right:  thenCompose(id -> fetchAsync(id)) →  CF<String>      (flat, correct)
```

### CompletableFuture vs Future

| | `Future<T>` | `CompletableFuture<T>` |
|---|---|---|
| Getting result | `get()` blocks | Non-blocking pipeline with callbacks |
| Chaining | No | `thenApply`, `thenCompose`, etc. |
| Exception handling | Catch `ExecutionException` at `get()` | `exceptionally` / `handle` inline |
| Combining futures | No | `thenCombine`, `allOf`, `anyOf` |
| Manual completion | No | `complete(value)`, `completeExceptionally(ex)` |
| Timeout per stage | No | `orTimeout`, `completeOnTimeout` |

### allOf — Collect Results Pattern

`allOf` returns `CF<Void>` — no values inside it. To collect results, join inside `thenApply`:

```java
CF.allOf(a, b, c)
  .thenApply(v -> a.join() + b.join() + c.join())
  .get();
// Total time = max(a, b, c) — not a+b+c
```

---

## Virtual Threads (Java 21)

### Platform Thread Problem

Every platform thread maps 1:1 to an OS thread. OS threads are expensive: ~1MB fixed stack, limited to thousands. When a platform thread does I/O, it blocks the OS thread for the entire wait duration — the CPU sits idle.

```
Platform thread model:
  VT1 → DB call → OS thread BLOCKED for 50ms (idle, wasting resource)
  VT2 → HTTP call → OS thread BLOCKED for 100ms

  1000 concurrent I/O requests → 1000 OS threads → OOM or throttling
```

### Virtual Thread Solution

Virtual threads are JVM-managed. The JVM runs many virtual threads on a small set of OS **carrier threads**.

```
Virtual thread model:
  VT1 → DB call → JVM PARKS VT1 (state saved to heap)
                → carrier thread picks up VT2
                → DB responds → JVM UNPARKS VT1 → carrier runs it

  1000 concurrent I/O requests → 1000 VTs → only ~handful of carrier threads needed
```

**Parking vs blocking:** a parked virtual thread frees its carrier thread. A blocked platform thread holds the OS thread idle for the full duration.

### Platform vs Virtual Thread Comparison

| | Platform Thread | Virtual Thread |
|---|---|---|
| Maps to | 1 OS thread (1:1) | Many VTs to few OS carriers (M:N) |
| Stack | ~1MB fixed (OS allocation) | ~few KB on heap (grows dynamically) |
| Practical limit | Thousands | Millions |
| I/O | Blocks OS thread | JVM parks; carrier freed |
| CPU-bound | Full benefit | Same — still needs actual CPU time |
| Create cost | ~100µs | ~1µs |
| Is daemon | No (default) | Always yes |
| `synchronized` | Normal | Pins carrier — defeats parking |

### Pinning — The Virtual Thread Trap

`synchronized` blocks pin the virtual thread to its carrier OS thread. While pinned, the carrier cannot pick up other virtual threads — you get platform-thread behavior.

```
synchronized block + I/O inside:
  carrier thread pinned for full I/O duration → ~1000 concurrent = ~1000 carriers needed
  (defeats the entire point of virtual threads)

ReentrantLock + I/O inside:
  VT parks while waiting for lock → carrier freed
  VT parks during I/O → carrier freed
  (correct; carrier threads stay productive)
```

Use `ReentrantLock` instead of `synchronized` in code that runs on virtual threads.

Other pinning causes: JNI/native method calls. Detect with JVM flag `-Djdk.tracePinnedThreads=full`.

### When to Use What

| Workload | Best Tool | Why |
|---|---|---|
| I/O-bound (DB, HTTP, files, queues) | `newVirtualThreadPerTaskExecutor()` | VTs park during I/O; massive concurrency with few OS threads |
| CPU-bound divide-and-conquer | `ForkJoinPool + RecursiveTask` | Work-stealing keeps all CPU cores busy |
| General async pipeline | `CompletableFuture` with custom executor | Non-blocking chains; composable |
| Simple bounded parallel work | `newFixedThreadPool(n)` | Explicit control; easy to reason about |

---

## Common Traps

| Trap | Why It Fails | Fix |
|---|---|---|
| Blocking inside `commonPool` | Starves parallel streams and CF tasks sharing same pool | Use custom `ForkJoinPool` or dedicate executor for I/O |
| CPU-bound work with virtual threads | VTs don't add CPU; same throughput as platform threads | Use `ForkJoinPool` for CPU work |
| Pooling virtual threads | Defeats purpose; VTs are cheap — create one per task | Use `newVirtualThreadPerTaskExecutor()` |
| `synchronized` block with I/O in VT | Pins carrier; back to platform-thread behavior | Use `ReentrantLock` |
| `allOf` + exception: others still run | `allOf` does not cancel sibling futures on one failure | Handle exceptions per-future with `exceptionally` |
| `thenApply` wrapping async fn | Produces `CF<CF<T>>`; need `.get().get()` to unwrap | Use `thenCompose` for async next steps |
| Unhandled `CompletableFuture` exception | No one calls `get()`; exception silently disappears | Always attach `exceptionally` or `handle` |
| `task.compute()` directly (ForkJoin) | Calling thread is not a pool worker; can't steal tasks | Use `pool.invoke(task)` |
| `ForkJoinPool.commonPool().shutdown()` | Silently ignored; no-op | Avoid; use custom pool if you need lifecycle control |
| ForkJoin for Fibonacci (naive) | Overlapping subproblems → 2^n tasks → exponential overhead | Use DP or iteration |
