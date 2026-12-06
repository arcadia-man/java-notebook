# java-notebook

A structured notebook for core Java and DSA — one topic per folder, each with runnable examples and notes. Built to deepen understanding of the language from the ground up, covering OOP, multithreading, and common DSA patterns in C++.

## How to run a Java file

No build tool needed. Use `javac` and `java` from your JDK.

```bash
javac topics/oops/Demo.java
java -cp topics/oops Demo
```

Requires JDK 17+ installed.

---

## Java Topics

| Topic | Folder | What it covers |
|---|---|---|
| Arrays | `topics/array/` | Array operations, iteration, common patterns |
| Arrays (extended) | `topics/arrays-java/` | ArrayExample, ArrayMethods, VarArgs |
| Classes | `topics/classes/` | Class structure, constructors, objects |
| Control Flow | `topics/controlflow/` | if/else, loops |
| Exceptions | `topics/exceptions/` | try/catch, custom exceptions |
| Strings | `topics/strings/` | String manipulation |
| OOP | `topics/oops/` | Encapsulation, polymorphism, all inheritance types |
| Multithreading | `topics/multihreading/` | Thread basics, intrinsic/explicit locks, atomics, executor, fork/join |

### OOP — Inheritance types covered

- Single inheritance
- Multilevel inheritance
- Hierarchical inheritance
- Hybrid inheritance (interface-based multiple)
- Multiple inheritance via interfaces
- Polymorphism

### Multithreading — subtopics

- Thread basics and lifecycle
- Intrinsic locks (`synchronized`)
- Explicit locks (`ReentrantLock`)
- Atomics and concurrent collections
- Executor service
- Fork/Join framework

## Roadmap

- Collections (ArrayList, HashMap, LinkedList, TreeMap)
- Streams and functional interfaces
- Generics
- JVM internals
- More DSA patterns (graphs, DP, heaps)
