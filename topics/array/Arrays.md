# Chapter 1: Arrays & Strings — Concepts & Mental Models

---

## Arrays

### Memory Layout

```
Stack:          Heap:
[arr ref] ----> [ header | len | 0 | 1 | 2 | 3 ]
                  contiguous block, fixed size
```

- Array object lives on the **heap**. Variable on stack is a **reference** (4-8 bytes).
- `arr.length` is a field stored in the object header — NOT a method call. O(1).
- Passing an array to a method passes the **reference**. The method CAN mutate elements. It CANNOT make the caller's variable point to a different array.

### Multidimensional = Array of References

```
int[][] matrix   →   [ ref0, ref1, ref2 ]
                        |      |      |
                      int[]  int[]  int[]   (each a separate heap object)
```

`int[][]` is NOT a C-style flat 2D block. Each row is an independent heap object. This enables **jagged arrays** (`jagged[0] = new int[2]; jagged[1] = new int[5];`) and also means row 0 and row 1 are NOT cache-adjacent.

### Passing Arrays — What You Can and Cannot Do

```java
void modify(int[] arr) {
    arr[0] = 99;       // MUTATES the original — caller sees the change
    arr = new int[10]; // only changes LOCAL ref — caller's ref unchanged
}
```

### Arrays Utility Methods

| Method | Complexity | Notes |
|---|---|---|
| `Arrays.sort(arr)` | O(n log n) | Dual-Pivot Quicksort for primitives, TimSort for objects |
| `Arrays.sort(arr, from, to)` | O(k log k) | Sorts subrange `[from, to)` |
| `Arrays.sort(arr, comparator)` | O(n log n) | Reference types only |
| `Arrays.binarySearch(arr, key)` | O(log n) | Array MUST be sorted. Returns index or `-(insertionPoint)-1` |
| `Arrays.copyOf(arr, newLen)` | O(n) | Pads with 0/null if longer than original |
| `Arrays.copyOfRange(arr, from, to)` | O(k) | Copies `[from, to)` |
| `System.arraycopy(src, srcPos, dst, dstPos, len)` | O(n) | Fastest for bulk copy; native implementation |
| `Arrays.fill(arr, val)` | O(n) | Sets all elements to val |
| `Arrays.equals(a, b)` | O(n) | Shallow element-wise comparison |
| `Arrays.deepEquals(a, b)` | O(n) | Recursive equality for nested arrays |
| `Arrays.toString(arr)` | O(n) | e.g. `[1, 2, 3]` |
| `Arrays.deepToString(arr)` | O(n) | e.g. `[[1, 2], [3]]` |
| `Arrays.asList(arr)` | O(1) | Fixed-size List backed by array — no add/remove |
| `Arrays.stream(arr)` | O(1) | Returns `Stream` / `IntStream` |

### Array Covariance — Compile-Time Safety vs Runtime Trap

Arrays in Java are **covariant**: `String[]` is a subtype of `Object[]`. This is legal at compile time:

```java
String[] strings = new String[3];
Object[] objects = strings;        // compiles fine
objects[0] = 42;                   // compiles fine — but throws ArrayStoreException at runtime
```

The JVM checks the actual component type on every array write. This is a known design flaw in Java (Generics were introduced partly to fix this for collections).

---

## Strings

### Why String Is Immutable

| Reason | Explanation |
|---|---|
| **String pool safety** | Two variables can share the same pool object. If one could mutate it, the other would see unexpected changes. |
| **Thread safety** | Immutable objects need no locks — safe to share across threads. |
| **Security** | Class loading uses `String` for class names. Mutability would allow post-check substitution attacks. |
| **hashCode caching** | `hashCode()` is computed once and cached. Safe only because the content never changes. |

### String Pool: Literals vs `new` vs `intern()`

```
Literal:          "hello"  →  pool object (shared)
new String("hello")        →  fresh heap object (NOT pool)
c.intern()                 →  returns pool object, adds if absent
```

```java
String a = "hello";
String b = "hello";
String c = new String("hello");

a == b        // true  — same pool reference
a == c        // false — c is a separate heap object
a.equals(c)  // true  — content equal
a == c.intern()  // true
```

**Rule:** Always use `.equals()` for String content comparison. `==` compares references.

### Concatenation Performance

| Approach | Complexity | When to use |
|---|---|---|
| `String +` in loop | O(n²) | Never in loops |
| `StringBuilder.append()` | O(n) | Single-threaded string building |
| `StringBuffer.append()` | O(n) + sync overhead | Only if multiple threads write to same buffer |
| `String.join(delim, parts)` | O(n) | Joining a known collection |

Why `+` in a loop is O(n²): each `+=` creates a new String copying all previous content. For n words of length L, total work = L·(1+2+...+n) = O(n²).

```java
// BAD
String r = "";
for (String w : words) r += w;

// GOOD
StringBuilder sb = new StringBuilder();
for (String w : words) sb.append(w);
String r = sb.toString();
```

### StringBuilder vs StringBuffer

| | StringBuilder | StringBuffer |
|---|---|---|
| Thread-safe | No | Yes (all methods `synchronized`) |
| Speed | Faster | Slower |
| Use | 99% of cases | Legacy — rarely needed |

Prefer `StringBuilder`. The need to share a `StringBuffer` across threads is almost always a design smell.

### Key String Methods

| Method | Notes |
|---|---|
| `charAt(i)` | Returns `char`; throws `StringIndexOutOfBoundsException` if out of range |
| `substring(start)` / `substring(start, end)` | `end` is **exclusive** |
| `indexOf(str)` / `lastIndexOf(str)` | Returns -1 if not found |
| `contains(seq)` | Boolean; uses `indexOf` internally |
| `startsWith(prefix)` / `endsWith(suffix)` | Boolean |
| `replace(old, new)` | Literal replacement; NOT regex |
| `replaceAll(regex, repl)` | Regex-based; `$1` for groups |
| `split(regex)` | Trailing empty strings dropped; use `split(regex, -1)` to keep them |
| `trim()` | Strips ASCII whitespace (`<= ' '`) — does NOT handle Unicode |
| `strip()` / `stripLeading()` / `stripTrailing()` | Unicode-aware (Java 11+) |
| `toUpperCase()` / `toLowerCase()` | Locale-sensitive; prefer `Locale.ROOT` for programmatic use |
| `String.format(fmt, args)` | C-style: `%d`, `%s`, `%f`, `%.2f`, `%n` |
| `String.join(delim, parts)` | Static; returns `""` for empty inputs |
| `repeat(n)` | Java 11+; `"ab".repeat(3)` = `"ababab"` |
| `isEmpty()` | `length() == 0` |
| `isBlank()` | Empty or whitespace only (Java 11+) |
| `compareTo(other)` | Lexicographic; `< 0`, `0`, `> 0` |
| `compareToIgnoreCase(other)` | Case-insensitive lexicographic |
| `equalsIgnoreCase(other)` | Boolean; use for case-insensitive equality |
| `matches(regex)` | Matches the **entire** string — equivalent to `^regex$` |
| `toCharArray()` | Returns new `char[]` copy |
| `intern()` | Returns canonical pool reference |

### Regex Traps in String Methods

```
"hello.world".replaceAll(".", "x")   → "xxxxxxxxxxx"  (. = any char in regex)
"hello.world".replace(".", "x")      → "helloxworld"   (literal dot — safe)
"hello.world".replaceAll("\\.", "x") → "helloxworld"   (escaped dot in regex)
```

`matches(regex)` anchors to the entire string. `"abc123".matches("[a-z]+")` is `false`; `"abc".matches("[a-z]+")` is `true`.

### Char Arrays and Sensitive Data

```java
char[] password = getPassword();
// ... use password ...
Arrays.fill(password, '\0');  // zero out — GC timing is non-deterministic for Strings
```

`String` literals stay in the pool indefinitely and can be read from memory dumps. `char[]` can be explicitly cleared. This is why `JPasswordField.getPassword()` returns `char[]`.

`new String(char[])` converts back to `String` when needed (e.g., for display).

---

## Traps

| Trap | What Happens | Fix |
|---|---|---|
| `==` on Strings | Compares references, not content | Use `.equals()` |
| `split(",")` drops trailing empty strings | `"a,,".split(",")` → `["a"]` | Use `split(",", -1)` |
| `substring(start, end)` — end is exclusive | Off-by-one bugs | Remember: `[start, end)` |
| `replaceAll` takes a regex, not a literal | `"1.2".replaceAll(".", "x")` → `"xxx"` | Use `replace()` for literals |
| `Arrays.asList()` is fixed-size | `add()`/`remove()` throw `UnsupportedOperationException` | Wrap with `new ArrayList<>(Arrays.asList(...))` |
| Array covariance | `Object[] o = new String[3]; o[0] = 1;` → `ArrayStoreException` | Use generics (`List<String>`) instead |
| `int` array passed to method, reassigned inside | Caller's reference unchanged | Can only mutate elements, not replace the array |
| `+` on Strings in a loop | O(n²) — new object every iteration | Use `StringBuilder` |
| `String.length()` vs surrogate pairs | Emoji/high-Unicode chars take 2 `char` units | Use `codePointCount()` for true character count |
