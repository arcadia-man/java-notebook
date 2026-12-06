# Threads, Locks & Concurrency — Reference Notes

> Code is in the 5 Demo files. This doc = mental models, rules, traps, decisions.

---

## The Three Problems (distinct — different causes, different fixes)

```
RACE CONDITION          VISIBILITY              ATOMICITY
─────────────────────   ─────────────────────   ─────────────────────
Two threads modify      One thread writes;      One operation that
same data at same       other reads stale       LOOKS atomic is
time — interleaved      value from CPU cache    actually 3+ CPU ops
LOAD/STORE → lost
updates

Cause: no mutual        Cause: CPU L1/L2        Cause: compound ops
       exclusion               cache lag               (++, --, +=)

Example:                Example:                Example:
T1 read(0)              CPU1 write flag=true    count++  =
T2 read(0)              store buffer delay      read + add + write
T1 write(1)             CPU2 cache = false
T2 write(1)             → reads stale value
count = 1, not 2

Fix: synchronized       Fix: volatile           Fix: AtomicInteger
     Lock                                            synchronized
     AtomicInteger

synchronized fixes ALL THREE at once (mutual exclusion + memory barrier)
volatile fixes VISIBILITY + ORDERING only — NOT atomicity of compound ops
```

---

## CPU Cache Model (why visibility problem exists)

```
CPU1 core                       CPU2 core
  ┌────────────┐                  ┌────────────┐
  │ L1 cache   │                  │ L1 cache   │
  │ L2 cache   │                  │ L2 cache   │
  └─────┬──────┘                  └─────┬──────┘
        │ store buffer (delay)           │ stale reads
        └──────────────┬────────────────┘
                  ┌────┴─────┐
                  │ L3 cache │
                  └────┬─────┘
              ┌────────┴────────┐
              │   Main Memory   │
              └─────────────────┘

volatile write: CPU1 flushes store buffer → main memory immediately
volatile read:  CPU2 always reads from main memory, not own cache
```

---

## Thread Lifecycle

```
         start()
NEW ──────────────► RUNNABLE ◄──────────────────────────┐
                       │                                 │
          scheduler    │  blocked on monitor             │ lock acquired
          picks up     ▼                                 │
                   BLOCKED ─────────────────────────────┘
                       │
         wait()        │  sleep(n)/wait(n)/join(n)
           ▼           ▼
        WAITING    TIMED_WAITING
           │           │
   notify()│           │ timeout / notify
           └─────┬─────┘
                 ▼
              RUNNABLE
                 │ run() returns / exception
                 ▼
            TERMINATED
```

**State rules:**
- `RUNNABLE` = ready OR actually running — OS decides
- `BLOCKED` = waiting to acquire a monitor (synchronized)
- `WAITING` = `wait()` / `join()` with no timeout — needs notify/signal
- `TIMED_WAITING` = `sleep(n)` / `wait(n)` / `join(n)` — has deadline

---

## Thread Creation — Which to Use

| Form | When |
|------|------|
| `extend Thread` | Simple, no other superclass |
| `implement Runnable` | Class already extends something else |
| Lambda `() -> ...` | One-liner tasks |
| `Callable<V>` + `FutureTask` | Task returns value |
| `ThreadFactory` | Need custom naming/priority across a pool |

**Key rules:**
- `run()` = plain method call on current thread; `start()` = new OS thread
- Thread is one-shot — `start()` twice → `IllegalThreadStateException`
- `setDaemon(true)` MUST be before `start()`
- JVM exits when all **non-daemon** threads finish; daemons killed immediately

---

## sleep() vs wait() — Most Asked Interview Q

```
                  sleep(ms)           wait() / wait(ms)
─────────────────────────────────────────────────────────
Releases lock?    NO — holds monitor  YES — releases monitor
Defined in        Thread              Object
Requires sync?    NO                  YES — must hold monitor
Woken by          Timer expires       notify() / notifyAll() or timeout
Use case          Pause execution     Wait for condition to become true
```

---

## interrupt() — Cooperative Cancellation

```
interrupt()          → sets interrupt flag on target thread
Thread.interrupted() → checks + CLEARS flag (static)
isInterrupted()      → checks flag, preserves it (instance)

// WRONG — clears flag, calling twice loses signal:
while (!Thread.interrupted()) { ... }  // loop exits
Thread.interrupted()  // returns false — flag already cleared!

// RIGHT — preserve for others to see:
while (!Thread.currentThread().isInterrupted()) { ... }

// When catching InterruptedException — ALWAYS restore:
catch (InterruptedException e) {
    Thread.currentThread().interrupt(); // restore flag
    // then either return or rethrow
}
```

---

## Intrinsic Lock (synchronized) — What It Locks

```
synchronized instance method  → lock on `this`
synchronized static method    → lock on `ClassName.class`
synchronized(obj) block       → lock on `obj`

Same instance, two sync methods → SAME lock (this) → mutually exclusive
Two instances, sync methods     → DIFFERENT locks → concurrent ✓
Instance sync + static sync     → DIFFERENT locks → concurrent ✓
Non-sync method + sync method   → non-sync IGNORES lock → can race ✓
```

**Critical traps:**
- `synchronized(new Object())` = different lock every call = NO exclusion
- `synchronized(null)` → `NullPointerException`
- `synchronized("literal")` = interned string = JVM-wide shared monitor
- Subclass `@Override` without `synchronized` → loses guarantee silently
- Reentrancy: same thread can re-enter own synchronized block (hold count)

---

## wait / notify Rules

```
1. MUST be inside synchronized block/method → else IllegalMonitorStateException
2. ALWAYS use while, never if:
      while (!condition) lock.wait();   // ✓ re-checks after spurious wakeup
      if (!condition) lock.wait();      // ✗ spurious wakeup bypasses check

3. notify()    → wakes ONE random waiter → starvation risk
   notifyAll() → wakes ALL waiters → each re-checks condition → safer

4. Lost notification: notify() fires BEFORE wait() → signal dropped
   Fix: always check condition BEFORE calling wait()

5. wait(ms) → timed wait; ALWAYS re-check condition after return
   (may be timeout, spurious, or legitimate notify)
```

---

## ReentrantLock vs synchronized

| Feature | synchronized | ReentrantLock |
|---------|-------------|---------------|
| Acquire timeout | NO | YES — `tryLock(n, unit)` |
| Interruptible wait | NO | YES — `lockInterruptibly()` |
| Fairness | NO (barging) | YES — `new ReentrantLock(true)` |
| Multiple conditions | NO (1/object) | YES — `lock.newCondition()` |
| Reentrant | YES | YES |
| Auto-release | YES | NO — must `unlock()` in `finally` |
| Performance | Slightly faster | Slightly slower (uncontended) |

**ALWAYS:**
```java
lock.lock();
try {
    // critical section
} finally {
    lock.unlock(); // exception cannot skip this
}
```

---

## Lock Hierarchy (performance vs features)

```
synchronized
  └─ simplest, JVM-managed, no timeout
ReentrantLock
  └─ timeout, interruptible, fair, multiple conditions
ReadWriteLock (ReentrantReadWriteLock)
  └─ concurrent readers OR exclusive writer
  └─ CANNOT upgrade read → write (deadlock)
StampedLock
  └─ optimistic read (zero lock overhead when no writer)
  └─ NOT reentrant — same thread acquiring twice = deadlock
  └─ fastest for read-heavy workloads
```

---

## Coordination Tools

| Tool | Pattern | Key Fact |
|------|---------|----------|
| `CountDownLatch(N)` | Main waits for N tasks | One-shot; count never resets |
| `CyclicBarrier(N)` | N threads meet at barrier | Reusable; barrier action on arrival |
| `Phaser` | Multi-phase barrier | Dynamic party count; most flexible |
| `Semaphore(N)` | Limit N concurrent accessors | Release by different thread allowed |
| `Exchanger` | Two threads swap objects | Blocks until both arrive |

---

## Atomic / Volatile Decision

```
Need to modify shared counter?
  One thread writes, others read flag   → volatile
  increment/decrement/add (single var)  → AtomicInteger / AtomicLong
  High contention (10+ threads)         → LongAdder (per-thread cells)
  Update object reference atomically    → AtomicReference + CAS loop
  Detect ABA (A→B→A looks like no-op)  → AtomicStampedReference

NOT ATOMIC (even with volatile):
  count++     = read + add + write (3 ops)
  volatile int[] arr; arr[0]++   = reference volatile, NOT elements
  long/double on 32-bit JVM      = 2×32-bit writes = word tearing
```

---

## CAS Loop Pattern

```java
do {
    oldVal = ref.get();
    newVal = compute(oldVal);
} while (!ref.compareAndSet(oldVal, newVal));
// Safe under any interleaving; retry if someone else changed value first
```
- Works well when conflicts are **rare** (optimistic)
- High contention → many retries → worse than `synchronized`
- ABA problem: value A→B→A looks like no change; fix with `AtomicStampedReference`

---

## Concurrent Collections — Quick Reference

| Need | Use | Why |
|------|-----|-----|
| Thread-safe map | `ConcurrentHashMap` | Segment-level lock; much faster than `synchronizedMap` |
| Iterate while modifying | `CopyOnWriteArrayList` | Snapshot semantics; writes expensive |
| Bounded producer-consumer | `ArrayBlockingQueue(N)` | put() blocks when full = backpressure |
| Unbounded queue | `LinkedBlockingQueue` | **Risk:** producer never blocks → OOM |
| Priority ordering | `PriorityBlockingQueue` | Dequeued by Comparable/Comparator order |
| Lock-free non-blocking | `ConcurrentLinkedQueue` | `poll()` = null if empty (never blocks) |
| Sorted thread-safe map | `ConcurrentSkipListMap` | NavigableMap ops; O(log n) |
| Direct handoff | `SynchronousQueue` | Zero buffer; every put waits for take |
| Delayed elements | `DelayQueue` | Available only after delay expires |

**`synchronizedList` trap:**
```java
List<T> list = Collections.synchronizedList(new ArrayList<>());
// WRONG: iterator not covered by synchronizedList lock
for (T item : list) { ... }  // ConcurrentModificationException possible

// RIGHT: external sync on list for iteration
synchronized(list) {
    for (T item : list) { ... }
}
```

---

## False Sharing (performance trap)

```
Cache line = 64 bytes; each long = 8 bytes
If counterA and counterB are adjacent (e.g., long[0] and long[1]):
  Thread A writes counterA → CPU invalidates ENTIRE cache line in CPU B
  Thread B writes counterB → CPU invalidates ENTIRE cache line in CPU A
  → constant cache-line bouncing → severe slowdown

Fix: pad to different cache lines
  long[] arr = new long[16]; use arr[0] and arr[8] (64 bytes apart)

@jdk.internal.vm.annotation.Contended  // JDK internals (LongAdder, etc.)
  Requires JVM flag: -XX:-RestrictContended
```

---

## ExecutorService Lifecycle (production pattern)

```java
ExecutorService pool = Executors.newFixedThreadPool(N);
// ... submit tasks ...
pool.shutdown();                          // stop accepting new tasks
if (!pool.awaitTermination(5, SECONDS)) { // wait for running tasks
    pool.shutdownNow();                   // interrupt remaining
    pool.awaitTermination(5, SECONDS);    // wait for interrupt to take effect
}
// Missing awaitTermination = main may exit before tasks finish
```

---

## Rejection Policies (when pool queue full)

| Policy | Behavior |
|--------|----------|
| `AbortPolicy` (default) | Throws `RejectedExecutionException` |
| `CallerRunsPolicy` | Caller's thread runs the task (backpressure) |
| `DiscardPolicy` | Silently drops the task |
| `DiscardOldestPolicy` | Drops oldest queued task, retries submission |

---

## Happens-Before (JMM) — Short List

1. **Program order** — each action HB later actions in same thread
2. **Monitor lock** — unlock HB next lock of same monitor
3. **Volatile write** — write HB every subsequent read of same field
4. **Thread.start()** — all actions before `start()` HB any action in new thread
5. **Thread.join()** — all actions in thread T HB `T.join()` returning
6. **Transitivity** — A HB B, B HB C → A HB C

> Without a HB relationship between write and read, JMM gives **zero guarantee** the reader sees the write.

---

## Top Traps (quick recall)

| # | Trap | Fix |
|---|------|-----|
| 1 | `t.run()` instead of `t.start()` | Use `start()` |
| 2 | Double-checked locking without `volatile` | Add `volatile` to instance field |
| 3 | Swallow `InterruptedException` | Restore: `Thread.currentThread().interrupt()` |
| 4 | `lock.unlock()` not in `finally` | Wrap in try-finally |
| 5 | `synchronized(new Object())` | Use shared `private final Object lock` |
| 6 | `wait()` outside `synchronized` | Wrap in `synchronized(obj) { while(...) wait(); }` |
| 7 | `if` instead of `while` for `wait()` | Always `while (!condition) wait()` |
| 8 | `setDaemon(true)` after `start()` | Call before `start()` |
| 9 | `volatile int[] arr` — elements not volatile | Use `AtomicIntegerArray` |
| 10 | `StampedLock` re-entry | Never call from code that holds same `StampedLock` |

---

## Decision Guide

```
Shared mutable state?
  │
  ├─ Simple flag / reference (one writer)?     → volatile
  ├─ Counter / bool (compound ops)?            → AtomicInteger / AtomicBoolean
  ├─ High-contention counter?                  → LongAdder
  ├─ Critical section (mutual exclusion)?
  │    ├─ Simple, no timeouts?                 → synchronized
  │    ├─ Need timeout / interrupt?            → ReentrantLock
  │    ├─ Read-heavy?                          → ReadWriteLock
  │    └─ Ultra read-heavy?                    → StampedLock (verify not reentrant)
  ├─ Limit concurrent accessors?               → Semaphore
  ├─ Wait for N threads to finish?             → CountDownLatch
  ├─ N threads rendezvous / multi-phase?       → CyclicBarrier / Phaser
  └─ Thread-safe collection?
       ├─ Map?                                 → ConcurrentHashMap
       ├─ List (iterate + modify)?             → CopyOnWriteArrayList
       ├─ Producer-consumer bounded?           → ArrayBlockingQueue
       ├─ Producer-consumer unbounded*?        → LinkedBlockingQueue(N) — set limit!
       ├─ Priority queue?                      → PriorityBlockingQueue
       ├─ Direct handoff?                      → SynchronousQueue
       └─ Delayed tasks?                       → DelayQueue

*Always pass capacity to LinkedBlockingQueue — unbounded = OOM risk
```
