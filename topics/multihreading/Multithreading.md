# Chapter 5: Multithreading — Concepts & Mental Models

> This chapter covers the foundations: lifecycle, core problems, thread API, and key patterns.
> Locks → see `locks/`. Executor → see `executor/`. ForkJoin/Virtual → see `forking/`.

---

## Thread Lifecycle

```
            start()
  NEW ──────────────► RUNNABLE ◄────────────────┐
                          │                     │
          ┌───────────────┼───────────────┐     │
          ▼               ▼               ▼     │
       BLOCKED        WAITING      TIMED_WAITING │
    (monitor lock)   (wait/join)  (sleep/wait(ms)│
          │               │               │     │
          └───────────────┴───────────────┘     │
                          │                     │
                          ▼                     │
                      TERMINATED         (resumes when
                                          condition met)
```

| State | Cause | Resumes When |
|---|---|---|
| BLOCKED | Trying to enter `synchronized` another thread holds | Monitor is released |
| WAITING | Called `wait()`, `join()`, or `LockSupport.park()` (no timeout) | `notify()` / `notifyAll()` / thread finishes |
| TIMED_WAITING | Called `sleep(ms)`, `wait(ms)`, `join(ms)` | Timeout expires OR explicit notify |

**Interview trap:** BLOCKED and WAITING both mean the thread is not running — but the cause is different. BLOCKED = JVM parks the thread automatically when it hits a held lock. WAITING = the thread voluntarily surrendered the CPU and needs an explicit wake-up.

---

## The Three Thread Problems

Every concurrency bug is one (or more) of these three.

| Problem | What Happens | Example |
|---|---|---|
| **Race condition** | Two threads read-modify-write shared state with no sync; outcome depends on scheduling | Two threads both read `count=5`, both write `count=6` — one increment lost |
| **Visibility** | CPU caches: one thread's write stays in L1 cache, another thread reads stale value from its cache | Thread A sets `running=false`; Thread B's spin loop never sees it |
| **Atomicity** | A logically single op is multiple CPU instructions; can be interrupted mid-way | `count++` = read + increment + write (3 ops); thread can switch between any two |

### Which fix solves which problem

| Fix | Race Condition | Visibility | Atomicity |
|---|---|---|---|
| `synchronized` / `Lock` | Yes | Yes | Yes |
| `volatile` | No | Yes | No |
| `AtomicInteger` / CAS | Yes (for single var) | Yes | Yes |

**Rule:** `volatile` is NOT a substitute for `synchronized`. It fixes visibility but does nothing for compound operations.

---

## Creating Threads — 4 Ways

| Approach | Returns Value? | Throws Checked Ex? | When to Use |
|---|---|---|---|
| `extends Thread` | No | No | Almost never — couples task to thread |
| `implements Runnable` | No | No | Simple fire-and-forget tasks |
| `implements Callable<T>` + `FutureTask` | Yes | Yes | Need return value or exception propagation |
| Lambda `() -> ...` | Depends on interface | Depends | Modern code — most concise |

```java
// Runnable (no return)
Runnable r = () -> System.out.println("running");
new Thread(r).start();

// Callable + FutureTask (return value)
FutureTask<Integer> ft = new FutureTask<>(() -> 42);
new Thread(ft).start();
int result = ft.get();  // blocks until done
```

---

## Thread Methods — Quick Reference

| Method | What It Does | Key Notes |
|---|---|---|
| `start()` | Creates OS thread, schedules run | Call once; calling again throws `IllegalThreadStateException` |
| `run()` | Runs `Runnable` on **current** thread | NOT a new thread — common mistake |
| `sleep(ms)` | Pauses current thread | Does NOT release any locks held |
| `wait()` | Releases lock, waits for notify | Must be inside `synchronized`; use `while` not `if` |
| `join()` | Caller waits for this thread to finish | `join(ms)` = wait at most N ms |
| `interrupt()` | Sets interrupted flag | If sleeping/waiting, throws `InterruptedException` |
| `isInterrupted()` | Reads flag, does NOT clear it | Instance method |
| `interrupted()` | Reads flag AND clears it | Static method — common trap |
| `yield()` | Hints scheduler to give up CPU | Hint only; JVM may ignore |
| `setDaemon(true)` | Marks thread as daemon | **Must be called before `start()`** |
| `setPriority(n)` | Hint to scheduler (1–10) | OS has final say; not reliable |

### start() vs run() — the classic mistake

```
thread.start()  →  new OS thread created → run() called on it
thread.run()    →  run() called on CURRENT thread → no new thread
```

---

## Daemon vs User Threads

| | User Thread | Daemon Thread |
|---|---|---|
| JVM exit | JVM waits for all to finish | JVM exits without waiting; daemon killed immediately |
| Cleanup | Guaranteed (barring crash) | NOT guaranteed — no finally, no shutdown hooks |
| Use for | Any real work | Background housekeeping, GC-like tasks |
| Example | HTTP request handler, DB writer | Log flusher, cache eviction |

**Rule:** Never use daemon threads for work that requires clean shutdown (file writes, DB commits, message sends). The JVM can kill them mid-operation with zero cleanup.

---

## interrupt() Pattern

`interrupt()` does not forcibly stop a thread. It sets a flag. The thread must cooperate.

```
interrupt() called
       │
       ├── Thread is sleeping/waiting/joining?
       │      └── InterruptedException thrown immediately; flag cleared
       │
       └── Thread is running?
              └── Flag set; thread checks it via isInterrupted()
```

**Always restore the flag in catch:**

```java
try {
    Thread.sleep(1000);
} catch (InterruptedException e) {
    Thread.currentThread().interrupt();  // restore flag
    return;                              // or propagate up
}
```

Swallowing `InterruptedException` without restoring the flag silently discards the shutdown signal. The thread continues as if nothing happened.

---

## volatile — Visibility Only

`volatile` on a field means:
- Writes are flushed to main memory immediately
- Reads always fetch from main memory (bypass CPU cache)
- Establishes **happens-before**: anything written before a `volatile` write is visible to any thread that reads that `volatile` field

**What volatile does NOT do:**

```java
volatile int count = 0;
count++;   // STILL A RACE CONDITION
// count++ = read count (3) + add 1 (4) + write count (4)
// Two threads can both read 3, both compute 4, both write 4 → lost update
```

**Safe use for volatile:** single writer, multiple readers, simple assignment.

```java
volatile boolean running = true;
// One thread writes:  running = false;
// Many threads read:  while (running) { ... }
// This is safe — no read-modify-write
```

---

## ThreadLocal

**What:** Each thread gets its own independent copy of the variable. No sharing, no synchronization needed.

```
Thread A → threadLocal.get() → "alice"
Thread B → threadLocal.get() → "bob"
Thread C → threadLocal.get() → null (or initialValue)
```

**Common uses:** request ID, user session, DB connection per thread, transaction context.

### The thread pool trap

Thread pools **reuse** threads. If thread 1 handles Request A (sets `userId=alice`) and later picks up Request B, it will see `alice` unless the value was removed.

```java
// ALWAYS remove in finally
try {
    context.set(currentUser);
    processRequest();
} finally {
    context.remove();   // without this: stale value leaks into next request
}
```

---

## Virtual Threads (Java 21)

**Why:** Platform threads map 1:1 to OS threads. OS threads are expensive (~1MB stack, thousands max). I/O blocks the OS thread even when the CPU could be doing other work.

**Virtual threads:** JVM-managed. When a virtual thread does I/O, the JVM **parks** it (saves state to heap), and the carrier OS thread picks up another virtual thread. The OS thread is never blocked.

```
Platform:   VT1 → DB call → OS thread BLOCKED (50ms idle) → OS thread picks up VT2
Virtual:    VT1 → DB call → JVM parks VT1 → carrier thread immediately picks up VT2
```

| | Platform Thread | Virtual Thread |
|---|---|---|
| Stack | ~1MB fixed (OS) | ~few KB (heap, grows dynamically) |
| Practical limit | ~thousands | ~millions |
| I/O blocking | Blocks OS thread | JVM parks, carrier freed |
| CPU-bound | Efficient | No benefit (still needs CPU time) |
| Create cost | ~100µs | ~1µs |

**Creating virtual threads:**

```java
Thread.ofVirtual().start(runnable);                     // single VT
Executors.newVirtualThreadPerTaskExecutor();             // one VT per task
```

**Do NOT pool virtual threads.** They are cheap to create. Pooling defeats the purpose.

**Do NOT use `synchronized` in virtual threads.** A `synchronized` block pins the virtual thread to its carrier OS thread — the carrier cannot pick up other VTs during I/O inside the block.

```
synchronized block + I/O → carrier pinned → back to platform-thread behavior
ReentrantLock + I/O      → VT parks → carrier freed → correct behavior
```

---

## Common Traps Table

| Trap | Why It Fails | Fix |
|---|---|---|
| `t.run()` instead of `t.start()` | Runs on current thread, no new thread | Use `t.start()` |
| `if (!cond) wait()` instead of `while` | Spurious wakeups resume thread even when condition still false | Always `while (!cond) { wait(); }` |
| Swallowing `InterruptedException` | Discards shutdown signal silently | Restore: `Thread.currentThread().interrupt()` |
| `volatile` for `count++` | Visibility ≠ atomicity; compound op still races | Use `AtomicInteger` or `synchronized` |
| Double-checked locking without `volatile` | JIT can reorder: publish reference before object init | `volatile` on instance field is mandatory |
| Daemon thread for critical work | JVM exits without cleanup | Use user thread for anything requiring shutdown |
| ThreadLocal without `remove()` in thread pool | Stale value leaks into next request on same thread | Always `remove()` in `finally` |
| `setDaemon()` after `start()` | Throws `IllegalThreadStateException` | Call before `start()` |
