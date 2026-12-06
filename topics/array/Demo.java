package topics.array;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * ═══════════════════════════════════════════════════════════════
 *  ARRAYS & STRINGS — Complete Teaching Demo
 *  Run main() — scenarios build on each other top to bottom.
 *
 *  Every scenario:
 *    CONCEPT  → what this is, why it matters
 *    PROBLEM  → what breaks without this knowledge
 *    WRONG    → naive code + why it fails
 *    RIGHT    → correct code + why it works
 *    RULE     → one-line takeaway
 * ═══════════════════════════════════════════════════════════════
 */
public class Demo {

    // ══════════════════════════════════════════════════════════════════
    // ── ARRAYS ────────────────────────────────────────────────────────
    // ══════════════════════════════════════════════════════════════════

    // ══════════════════════════════════════════════════════════════════
    // A1 — Array declaration styles: int[] vs int arr[]
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Two legal declaration styles. Behave identically.
     * PROBLEM: C-style confuses type ownership — is [] part of type or name?
     */
    static void a1_declarationStyles() {
        System.out.println("\n╔══ A1: Array declaration styles ══╗");

        int[] a = new int[3];   // Java style — [] is part of TYPE int[]
        int b[] = new int[3];   // C style — [] trails variable name (legal, avoid)

        a[0] = 10;
        b[0] = 10;

        System.out.println("Java style: int[] a — [] is part of type (preferred)");
        System.out.println("C style:    int b[] — [] trails variable name (legal, avoid)");
        System.out.println("[RULE] Always use int[] arr form. Cleaner, type-first, idiomatic Java.");
    }

    // ══════════════════════════════════════════════════════════════════
    // A2 — Initialization: 3 ways + when each is used
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: 3 initialization forms, each for different situations.
     *   1. Literal: int[] a = {1,2,3}          — size inferred, values known now
     *   2. new: int[] a = new int[5]            — size known, values filled later
     *   3. new+values: int[] a = new int[]{...} — anonymous array, used in method args
     *
     * WHY form 3 exists:
     *   {5,6,7} alone is an "array initializer expression" — only valid COMBINED
     *   with a declaration: int[] x = {5,6,7};
     *   Passed as method arg, compiler sees {5,6,7} with NO type context → compile error.
     *   new int[]{5,6,7} gives the compiler the type → works anywhere.
     */
    static void a2_initializationForms() {
        System.out.println("\n╔══ A2: Initialization — 3 forms ══╗");

        // Form 1: literal — most concise, values must be known at declaration
        int[] literal = {10, 20, 30};
        System.out.println("[Form 1 literal]  " + Arrays.toString(literal));

        // Form 2: new with size — all elements get DEFAULT values
        int[]     sized  = new int[5];      // all 0
        String[]  strArr = new String[3];   // all null
        boolean[] bools  = new boolean[4];  // all false
        System.out.println("[Form 2 new]      int[5]:     " + Arrays.toString(sized));
        System.out.println("[Form 2 new]      String[3]:  " + Arrays.toString(strArr));
        System.out.println("[Form 2 new]      boolean[4]: " + Arrays.toString(bools));

        // Form 3: anonymous array — needed when passing inline to a method
        printArray(new int[]{5, 6, 7}); // RIGHT: compiler knows type = int[]

        // WRONG: literal form in method arg → COMPILE ERROR
        // printArray({5, 6, 7});
        // Compiler says: "array initializer not allowed here"
        // WHY: {5,6,7} has no type. It needs a declaration context (int[] x = ...) to get type.
        //      new int[]{5,6,7} explicitly supplies the type → works as standalone expression.
        System.out.println("[WRONG] printArray({5,6,7}) → COMPILE ERROR: no type context for initializer");
        System.out.println("[RIGHT] printArray(new int[]{5,6,7}) → explicit type, works anywhere");

        System.out.println("[RULE] Literal → values known now. new[n] → fill later. new[]{...} → anonymous array in method arg.");
    }

    static void printArray(int[] arr) {
        System.out.println("[Form 3 anon]     " + Arrays.toString(arr));
    }

    // ══════════════════════════════════════════════════════════════════
    // A3 — Default values by type
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: JVM sets defaults when array is created with new. No garbage.
     * PROBLEM: assuming new Object[n] is empty but non-null → NullPointerException.
     */
    static void a3_defaultValues() {
        System.out.println("\n╔══ A3: Default values per type ══╗");

        int[]     ints    = new int[1];
        long[]    longs   = new long[1];
        double[]  doubles = new double[1];
        boolean[] boolArr = new boolean[1];
        char[]    chars   = new char[1];
        String[]  strs    = new String[1];

        System.out.println("int     default: " + ints[0]);
        System.out.println("long    default: " + longs[0]);
        System.out.println("double  default: " + doubles[0]);
        System.out.println("boolean default: " + boolArr[0]);
        System.out.println("char    default: '" + chars[0] + "' (char 0, not '0')");
        System.out.println("String  default: " + strs[0] + " ← null, NOT empty string!");

        // WRONG: treating Object array elements as non-null
        try {
            strs[0].length(); // NullPointerException — strs[0] is null, not ""
        } catch (NullPointerException e) {
            System.out.println("[TRAP] strs[0].length() → NullPointerException (default is null, not \"\")");
        }

        System.out.println("[RULE] Object arrays default to null. Always initialize before calling methods on elements.");
    }

    // ══════════════════════════════════════════════════════════════════
    // A4 — Array is a reference type: assignment copies reference
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: array variable = reference to heap object.
     *          arr2 = arr1 → both point to SAME array. Change via arr2 = change in arr1.
     * PROBLEM: thinking assignment copies data → unexpected shared-state bugs.
     */
    static void a4_referenceSemantics() {
        System.out.println("\n╔══ A4: Reference semantics — assignment copies reference, not data ══╗");

        int[] original = {1, 2, 3};

        // WRONG: assuming this copies data
        int[] wrongCopy = original;
        wrongCopy[0] = 999;
        System.out.println("[WRONG assignment]  original[0] = " + original[0]
            + " ← changed! Both variables point to same array");

        // RIGHT: Arrays.copyOf creates a new independent array
        int[] trueCopy = Arrays.copyOf(original, original.length);
        trueCopy[0] = 777;
        System.out.println("[RIGHT Arrays.copyOf] original[0] = " + original[0]
            + " ← unchanged, independent copy");

        // Also: .clone()
        int[] cloned = original.clone();
        cloned[0] = 555;
        System.out.println("[RIGHT .clone()]      original[0] = " + original[0] + " ← unchanged");

        System.out.println("[RULE] arr2 = arr1 → shared reference. Independent copy: Arrays.copyOf() or .clone().");
    }

    // ══════════════════════════════════════════════════════════════════
    // A5 — Arrays.copyOf vs System.arraycopy vs clone
    // ══════════════════════════════════════════════════════════════════

    /*
     * Arrays.copyOf(src, newLength)          — new array, can resize, pads defaults
     * Arrays.copyOfRange(src, from, to)      — new array from sub-range
     * System.arraycopy(src,si,dst,di,len)    — copies INTO existing array (fastest)
     * .clone()                               — shallow copy, same length
     */
    static void a5_copyMethods() {
        System.out.println("\n╔══ A5: Copy methods — copyOf vs arraycopy vs clone ══╗");

        int[] src = {10, 20, 30, 40, 50};

        // Arrays.copyOf — new array, can change size
        int[] grown  = Arrays.copyOf(src, 8);  // pads with 0s
        int[] shrunk = Arrays.copyOf(src, 3);  // truncates
        System.out.println("copyOf(src, 8) = " + Arrays.toString(grown)  + " ← padded with 0");
        System.out.println("copyOf(src, 3) = " + Arrays.toString(shrunk) + " ← truncated");

        // Arrays.copyOfRange — sub-range [from, to)
        int[] mid = Arrays.copyOfRange(src, 1, 4); // [20, 30, 40]
        System.out.println("copyOfRange(1,4) = " + Arrays.toString(mid));

        // System.arraycopy — copies INTO existing array, no new allocation (fastest)
        int[] dst = new int[5];
        System.arraycopy(src, 1, dst, 0, 3); // src[1..3] → dst[0..2]
        System.out.println("arraycopy(src,1,dst,0,3) = " + Arrays.toString(dst));

        // .clone() — always same length, shallow copy
        System.out.println("clone() = " + Arrays.toString(src.clone()));

        System.out.println("[RULE] copyOf → new resizable array. arraycopy → into existing (performance). clone → same size.");
    }

    // ══════════════════════════════════════════════════════════════════
    // A6 — ArrayIndexOutOfBoundsException: causes and guard patterns
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: valid indices 0 to length-1. Access at length or negative → AIOOBE.
     * PROBLEM: off-by-one is the #1 array bug. <= instead of < in loop condition.
     */
    static void a6_boundsAndAIOBE() {
        System.out.println("\n╔══ A6: ArrayIndexOutOfBoundsException — causes + guard ══╗");

        int[] arr = {10, 20, 30}; // indices: 0, 1, 2 (length = 3)

        // WRONG: classic off-by-one
        System.out.println("[WRONG] i <= arr.length:");
        try {
            for (int i = 0; i <= arr.length; i++) { // should be < not <=
                System.out.print(arr[i] + " "); // crashes at i=3
            }
        } catch (ArrayIndexOutOfBoundsException e) {
            System.out.println("\n  AIOOBE at index 3 (valid: 0–2)");
        }

        // RIGHT
        System.out.print("[RIGHT] i < arr.length:  ");
        for (int i = 0; i < arr.length; i++) System.out.print(arr[i] + " ");

        // WRONG: last element using arr[arr.length]
        System.out.println("\n[WRONG] arr[arr.length] for last element:");
        try {
            int ignored = arr[arr.length]; // should be arr[arr.length - 1]
            System.out.println(ignored); // won't reach — AIOOBE thrown above
        } catch (ArrayIndexOutOfBoundsException e) {
            System.out.println("  AIOOBE — last element is arr[length-1] = " + arr[arr.length - 1]);
        }

        // Guard pattern for unknown index
        int idx = 5;
        if (idx >= 0 && idx < arr.length) {
            System.out.println("arr[" + idx + "] = " + arr[idx]);
        } else {
            System.out.println("[GUARD] index " + idx + " out of bounds — skipped safely");
        }

        System.out.println("[RULE] Loop: i < length (not <=). Last element: arr[length-1]. Guard unknown indices.");
    }

    // ══════════════════════════════════════════════════════════════════
    // A7 — Iterating: index loop vs enhanced for vs stream
    // ══════════════════════════════════════════════════════════════════

    /*
     * Index loop    — need index, can modify arr[i], can go backwards
     * Enhanced for  — clean read-only, CANNOT modify array elements via loop variable
     * Stream        — functional style, no index
     * PROBLEM: enhanced for variable is a LOCAL COPY for primitives — modifying it does nothing.
     */
    static void a7_iterationStyles() {
        System.out.println("\n╔══ A7: Iteration styles ══╗");

        int[] arr = {1, 2, 3, 4, 5};

        System.out.print("[index forward]   ");
        for (int i = 0; i < arr.length; i++) System.out.print(arr[i] + " ");

        System.out.print("\n[index backward]  ");
        for (int i = arr.length - 1; i >= 0; i--) System.out.print(arr[i] + " ");

        System.out.print("\n[enhanced-for]    ");
        for (int n : arr) System.out.print(n + " ");

        // WRONG: modifying primitive via enhanced-for — NO effect on array
        for (int n : arr) n = n * 10; // n is local copy — arr unchanged
        System.out.println("\n[WRONG modify via enhanced-for] arr = " + Arrays.toString(arr) + " ← unchanged!");

        // RIGHT: use index to modify
        int[] arr2 = {1, 2, 3, 4, 5};
        for (int i = 0; i < arr2.length; i++) arr2[i] *= 10;
        System.out.println("[RIGHT index modify] arr2 = " + Arrays.toString(arr2));

        System.out.print("[stream sum] ");
        System.out.println(Arrays.stream(arr).sum());

        System.out.println("[RULE] Enhanced-for = read-only for primitives. n=n*10 modifies local copy, not array[i].");
    }

    // ══════════════════════════════════════════════════════════════════
    // A8 — Arrays.sort: natural, custom comparator, partial range
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: sort() is in-place. Comparator only works on Object[] (not int[]).
     * PROBLEM: sorting int[] in reverse order — can't pass Comparator to int[] sort.
     *          Must box to Integer[].
     */
    static void a8_sorting() {
        System.out.println("\n╔══ A8: Arrays.sort — natural, partial range, reverse ══╗");

        int[] nums = {5, 3, 8, 1, 9, 2};

        // Natural ascending
        int[] sorted = nums.clone();
        Arrays.sort(sorted);
        System.out.println("sort() ascending:    " + Arrays.toString(sorted));

        // Partial range — sort only [1,4)
        int[] partial = {5, 3, 8, 1, 9, 2};
        Arrays.sort(partial, 1, 4);
        System.out.println("sort(arr, 1, 4):     " + Arrays.toString(partial));

        // WRONG: Comparator on int[] — compile error
        // Arrays.sort(nums, (a, b) -> b - a); // ERROR: no overload for int[] + Comparator

        // RIGHT: box to Integer[] for comparator
        Integer[] boxed = {5, 3, 8, 1, 9, 2};
        Arrays.sort(boxed, (a, b) -> b - a); // descending
        System.out.println("Integer[] descending:" + Arrays.toString(boxed));

        // String sort — lexicographic default, custom by length
        String[] names = {"banana", "apple", "cherry", "apricot"};
        Arrays.sort(names);
        System.out.println("String natural:      " + Arrays.toString(names));
        Arrays.sort(names, (a, b) -> a.length() - b.length());
        System.out.println("String by length:    " + Arrays.toString(names));

        System.out.println("[RULE] int[] sort: no comparator allowed. Integer[] sort: comparator works. Reverse: (a,b)->b-a.");
    }

    // ══════════════════════════════════════════════════════════════════
    // A9 — Arrays.binarySearch: ONLY on sorted arrays
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: binarySearch returns index if found, or -(insertionPoint)-1 if not.
     * PROBLEM: calling binarySearch on unsorted array → undefined behavior.
     *          Return value when not found is negative and encodes insertion point.
     */
    static void a9_binarySearch() {
        System.out.println("\n╔══ A9: Arrays.binarySearch — MUST be sorted ══╗");

        int[] sorted = {1, 3, 5, 7, 9, 11};

        int found = Arrays.binarySearch(sorted, 7);
        System.out.println("search(7): index=" + found + " value=" + sorted[found]);

        // Not found: returns -(insertionPoint) - 1
        int miss = Arrays.binarySearch(sorted, 6);
        System.out.println("search(6): " + miss
            + " → insertion point = " + (-miss - 1) + " (6 would insert at this index)");

        // WRONG: unsorted array → undefined behavior
        int[] unsorted = {5, 1, 9, 3, 7};
        System.out.println("[WRONG] binarySearch on unsorted: " + Arrays.binarySearch(unsorted, 3)
            + " ← result is undefined!");

        System.out.println("[RULE] Sort FIRST. Negative return = -(insertionPoint)-1, not an exception.");
    }

    // ══════════════════════════════════════════════════════════════════
    // A10 — Arrays.fill, Arrays.equals, Arrays.toString
    // ══════════════════════════════════════════════════════════════════

    /*
     * PROBLEM: arr1 == arr2 compares references not content.
     *          System.out.println(arr) prints memory address like [I@251a69d7.
     */
    static void a10_utilityMethods() {
        System.out.println("\n╔══ A10: fill, equals, toString ══╗");

        // fill
        int[] arr = new int[5];
        Arrays.fill(arr, 7);
        System.out.println("fill(7):         " + Arrays.toString(arr));
        Arrays.fill(arr, 1, 4, 99); // fill arr[1..3]
        System.out.println("fill(1,4,99):    " + Arrays.toString(arr));

        // == vs Arrays.equals
        int[] a = {1, 2, 3};
        int[] b = {1, 2, 3};
        System.out.println("[WRONG] a == b:             " + (a == b) + " ← reference check, not content!");
        System.out.println("[RIGHT] Arrays.equals(a,b): " + Arrays.equals(a, b));

        // println vs Arrays.toString
        System.out.println("[WRONG] println(arr): " + arr + " ← memory address!");
        System.out.println("[RIGHT] Arrays.toString: " + Arrays.toString(arr));

        // Deep for 2D
        int[][] matrix = {{1, 2}, {3, 4}};
        System.out.println("[2D WRONG] toString:     " + Arrays.toString(matrix));
        System.out.println("[2D RIGHT] deepToString: " + Arrays.deepToString(matrix));

        System.out.println("[RULE] == checks references. Arrays.equals checks content. Use deepToString for 2D.");
    }

    // ══════════════════════════════════════════════════════════════════
    // A11 — 2D arrays: rectangular vs jagged
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: 2D array = array of references to row arrays.
     *          int[3][4] = all rows size 4 (rectangular).
     *          int[3][]  = rows uninitialized (null) — assign each row separately.
     * PROBLEM: jagged row accessed before assigned → NullPointerException.
     */
    static void a11_twoDimensional() {
        System.out.println("\n╔══ A11: 2D arrays — rectangular vs jagged ══╗");

        // Rectangular
        int[][] rect = new int[3][4];
        System.out.println("rect[3][4] row lengths: "
            + rect[0].length + " " + rect[1].length + " " + rect[2].length);

        // Jagged — different row sizes
        int[][] jagged = new int[3][];
        jagged[0] = new int[]{1, 2};
        jagged[1] = new int[]{3, 4, 5};
        jagged[2] = new int[]{6, 7, 8, 9};
        System.out.println("jagged: " + Arrays.deepToString(jagged));

        // WRONG: access jagged row before assigning
        int[][] unset = new int[3][];
        try {
            unset[0][0] = 5; // NullPointerException — unset[0] is null!
        } catch (NullPointerException e) {
            System.out.println("[TRAP] jagged unset[0][0] → NullPointerException (row not assigned)");
        }

        // Traversal — must use jagged[i].length, NOT jagged[0].length for jagged
        System.out.println("[Traversal]:");
        for (int i = 0; i < jagged.length; i++) {
            for (int j = 0; j < jagged[i].length; j++) { // jagged[i].length, not jagged[0].length!
                System.out.print(jagged[i][j] + " ");
            }
            System.out.println();
        }

        System.out.println("[RULE] Jagged rows are null until assigned. Use jagged[i].length in traversal.");
    }

    // ══════════════════════════════════════════════════════════════════
    // A12 — Passing array to method: by reference value
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Java passes everything by value. Array variable's value IS a reference.
     *          Method gets copy of reference → can modify array CONTENTS.
     *          Cannot make caller's variable point to a different array.
     */
    static void a12_passingToMethod() {
        System.out.println("\n╔══ A12: Array passed to method — by reference value ══╗");

        int[] arr = {1, 2, 3};
        System.out.println("before:              " + Arrays.toString(arr));

        modifyContents(arr);
        System.out.println("after modifyContents: " + Arrays.toString(arr) + " ← contents changed!");

        int[] arr2 = {1, 2, 3};
        tryToReplace(arr2);
        System.out.println("after tryToReplace:   " + Arrays.toString(arr2) + " ← caller's arr2 unchanged!");

        System.out.println("[RULE] Method CAN change array contents. CANNOT make caller's variable point to new array.");
    }

    static void modifyContents(int[] arr) {
        arr[0] = 999; // modifies actual array — caller sees this
    }

    static void tryToReplace(int[] arr) {
        arr = new int[]{100, 200, 300}; // reassigns local reference copy — caller unaffected
    }

    // ══════════════════════════════════════════════════════════════════
    // A13 — Arrays.asList: FIXED SIZE trap
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Arrays.asList() wraps the array as a FIXED-SIZE list view.
     *          set() works (modifies backing array). add()/remove() → UnsupportedOperationException.
     * PROBLEM 2: Arrays.asList(int[]) = List<int[]> (one element), not List<Integer>!
     */
    static void a13_arraysAsList_fixedSizeTrap() {
        System.out.println("\n╔══ A13: Arrays.asList — fixed size trap ══╗");

        String[] names = {"Alice", "Bob", "Charlie"};
        List<String> listView = Arrays.asList(names); // FIXED-SIZE view backed by array

        listView.set(0, "Alicia"); // set() OK — modifies backing array
        System.out.println("after set(0): list=" + listView + " | names[0]=" + names[0] + " ← array also changed!");

        // WRONG: add or remove
        try {
            listView.add("Dave");
        } catch (UnsupportedOperationException e) {
            System.out.println("[WRONG] add() → UnsupportedOperationException — fixed-size list!");
        }

        // RIGHT: wrap in ArrayList to get resizable
        List<String> resizable = new ArrayList<>(Arrays.asList(names));
        resizable.add("Dave");
        System.out.println("[RIGHT] new ArrayList(asList): " + resizable);

        // TRAP with int[]: asList(int[]) = List<int[]> — whole array is ONE element
        int[] primitiveArr = {1, 2, 3};
        var wrongList = Arrays.asList(primitiveArr);
        System.out.println("[TRAP] asList(int[]): size=" + wrongList.size() + " ← 1, not 3! int[] treated as single object");

        Integer[] boxedArr = {1, 2, 3};
        List<Integer> rightList = Arrays.asList(boxedArr);
        System.out.println("[RIGHT] asList(Integer[]): size=" + rightList.size() + " = " + rightList);

        System.out.println("[RULE] asList = fixed-size view. Wrap in ArrayList for resizable. Use Integer[] not int[].");
    }

    // ══════════════════════════════════════════════════════════════════
    // A14 — Varargs: int... args is an array
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: int... args in method signature = caller passes any number of ints.
     *          Inside method, args is a plain int[]. Must be LAST parameter.
     */
    static void a14_varargs() {
        System.out.println("\n╔══ A14: Varargs — int... is an array ══╗");

        System.out.println("sum()        = " + sum());
        System.out.println("sum(1)       = " + sum(1));
        System.out.println("sum(1,2,3)   = " + sum(1, 2, 3));
        System.out.println("sum(array)   = " + sum(new int[]{4, 5, 6})); // array is valid too

        System.out.println("[RULE] varargs must be last param. Becomes int[] inside method. Can pass array or individual args.");
    }

    static int sum(int... nums) {
        int total = 0;
        for (int n : nums) total += n;
        return total;
    }

    // ══════════════════════════════════════════════════════════════════
    // A15 — Shallow clone trap on 2D arrays
    // ══════════════════════════════════════════════════════════════════

    /*
     * PROBLEM: cloning a 2D array clones the outer array only.
     *          Inner row arrays are still SHARED. Changing clone's row = changing original.
     */
    static void a15_shallowClone2D() {
        System.out.println("\n╔══ A15: 2D clone is SHALLOW ══╗");

        int[][] original = {{1, 2, 3}, {4, 5, 6}};
        int[][] shallow  = original.clone();

        shallow[0][0] = 999; // modifies original[0][0] too!
        System.out.println("[WRONG] shallow clone + modify → original: " + Arrays.deepToString(original)
            + " ← changed!");

        // RIGHT: deep copy — clone each row
        int[][] deep = new int[original.length][];
        for (int i = 0; i < original.length; i++) deep[i] = original[i].clone();
        deep[0][0] = 111;
        System.out.println("[RIGHT] deep copy + modify   → original: " + Arrays.deepToString(original)
            + " ← unchanged");

        System.out.println("[RULE] 2D clone() is shallow. Deep copy = row-by-row clone.");
    }

    // ══════════════════════════════════════════════════════════════════
    // A16 — Array carries its own length: always accessible
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: In C, array decays to a pointer when passed to function — size is LOST.
     *          In Java, array object STORES its length. .length always available everywhere.
     *          Even C-style declaration (int a[]) creates a proper Java array with length.
     * PROBLEM: Thinking you need to pass size as separate parameter (like C idiom).
     */
    static void a16_arraySelfKnowledge() {
        System.out.println("\n╔══ A16: Array always knows its own size — no need to pass length ══╗");

        // C-style declaration — still a full Java array with .length
        int a[] = new int[5];
        System.out.println("int a[] = new int[5] → a.length = " + a.length);

        // Length stored WITH the object — not the variable
        int[] b = new int[]{10, 20, 30};
        int[] ref = b;
        System.out.println("b.length = " + b.length + ", ref.length = " + ref.length
            + " ← same object, same length");

        // 2D: outer array has length, each row has its own length
        int[][] matrix = new int[3][4];
        System.out.println("matrix.length    = " + matrix.length   + " (number of rows)");
        System.out.println("matrix[0].length = " + matrix[0].length + " (columns in row 0)");

        // Proof: passes to method and length still accessible inside
        printAndShowLength(a);
        printAndShowLength(new int[]{1, 2, 3, 4, 5, 6, 7});

        // WRONG C-style pattern (don't do this in Java):
        // processArray(arr, arr.length);  // passing length separately is unnecessary
        // RIGHT: just pass the array
        System.out.println("[RIGHT] processArray(arr) ← method uses arr.length directly");

        System.out.println("[RULE] Java arrays carry their length. No need to pass size. length is final — can't change.");
    }

    static void printAndShowLength(int[] arr) {
        System.out.println("  inside method: arr.length = " + arr.length + " ← size travels with the array");
    }

    // ══════════════════════════════════════════════════════════════════
    // ── STRINGS ───────────────────────────────────────────────────────
    // ══════════════════════════════════════════════════════════════════

    // ══════════════════════════════════════════════════════════════════
    // S1 — String literal vs new String(): String Pool trap
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: String literals → String Pool (interned). Same literal = same object.
     *          new String("abc") → always new heap object, never from pool.
     * PROBLEM: == works by accident for literals, fails for new String() or method output.
     */
    static void s1_literalVsNew() {
        System.out.println("\n╔══ S1: String literal vs new String() — pool trap ══╗");

        String a = "hello";
        String b = "hello";              // same pool object as a
        String c = new String("hello");  // new heap object

        System.out.println("a == b:          " + (a == b) + " ← same pool object (by accident)");
        System.out.println("a == c:          " + (a == c) + " ← different objects");
        System.out.println("a.equals(c):     " + a.equals(c) + " ← content same");

        // intern() puts into pool, returns pool reference
        String d = c.intern();
        System.out.println("c.intern() == a: " + (d == a) + " ← now same pool object");

        System.out.println("[RULE] NEVER use == for String comparison. Always .equals(). == works by accident for literals.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S2 — String immutability: every "modification" = new object
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: String is immutable. Methods return NEW String. Original never changes.
     * PROBLEM: calling toUpperCase() without capturing return → original unchanged.
     */
    static void s2_immutability() {
        System.out.println("\n╔══ S2: String immutability — every operation = new object ══╗");

        String s = "hello";

        // WRONG: ignoring return value
        s.toUpperCase();
        s.replace('l', 'r');
        System.out.println("[WRONG] s after toUpperCase() ignored: " + s + " ← unchanged!");

        // RIGHT: capture the result
        String upper    = s.toUpperCase();
        String replaced = s.replace('l', 'r');
        System.out.println("[RIGHT] upper:    " + upper);
        System.out.println("[RIGHT] replaced: " + replaced);
        System.out.println("[RIGHT] s:        " + s + " ← still unchanged");

        // Chaining — each step returns new String, chain works fine
        String result = "  Hello World  ".trim().toLowerCase().replace("world", "java");
        System.out.println("[chain] " + result);

        System.out.println("[RULE] All String methods return NEW String. ALWAYS capture the return value.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S3 — == vs .equals() vs .equalsIgnoreCase()
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: == = reference equality. .equals() = content equality.
     * PROBLEM: == passes with literals (pool), fails with method output or new String().
     *          NPE when calling .equals() on null.
     */
    static void s3_equalsVsDoubleEquals() {
        System.out.println("\n╔══ S3: == vs equals() — reference vs content ══╗");

        String s1 = "Java";
        String s2 = "Java";                 // same pool object
        String s3 = new String("Java");     // different heap object
        String s4 = "Ja" + "va";            // compile-time constant → pool (same as s1)
        String prefix = "Ja";
        String s5 = prefix + "va";          // runtime concat → new heap object

        System.out.println("s1 == s2:              " + (s1 == s2) + " (literals, same pool)");
        System.out.println("s1 == s3:              " + (s1 == s3) + " (new String, different)");
        System.out.println("s1 == s4:              " + (s1 == s4) + " (compile-time constant, pool)");
        System.out.println("s1 == s5:              " + (s1 == s5) + " (runtime concat, new object)");
        System.out.println("s1.equals(s3):         " + s1.equals(s3));
        System.out.println("equalsIgnoreCase(\"JAVA\"): " + s1.equalsIgnoreCase("JAVA"));

        // NPE trap: calling equals on null
        String nullStr = null;
        try {
            nullStr.equals("Java"); // NPE
        } catch (NullPointerException e) {
            System.out.println("[TRAP] null.equals() → NullPointerException");
        }

        // RIGHT: literal on left (Yoda condition) or Objects.equals
        System.out.println("[RIGHT] \"Java\".equals(nullStr):     " + "Java".equals(nullStr));
        System.out.println("[RIGHT] Objects.equals(s1,null):    " + Objects.equals(s1, null));

        System.out.println("[RULE] Always .equals(). Put literal on LEFT to avoid NPE. Never == for Strings.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S4 — String concat in loop: O(n²) trap
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: str + str2 creates new String every time.
     * WHY O(n²):
     *   Each + copies ALL previous characters into a new String.
     *   Iteration 1: "" + "0"            → copy 1 char
     *   Iteration 2: "0" + "1"           → copy 2 chars
     *   Iteration 3: "01" + "2"          → copy 3 chars
     *   ...
     *   Iteration n: "01..n-1" + n       → copy n chars
     *   Total = 1+2+3+...+n = n(n+1)/2 = O(n²) char copies.
     *
     * StringBuilder keeps ONE internal buffer — each append adds to the end.
     * No copying of previous content. O(1) amortized per append = O(n) total.
     */
    static void s4_concatLoopTrap() {
        System.out.println("\n╔══ S4: String concat in loop — O(n²) trap ══╗");
        System.out.println("WHY O(n²): each + creates new String copying ALL previous chars");
        System.out.println("  iter 1: copy 1 char, iter 2: copy 2 chars, ... iter n: copy n chars");
        System.out.println("  Total copies = 1+2+...+n = n(n+1)/2 = O(n²)");

        int n = 2000;

        long start = System.nanoTime();
        String wrong = "";
        for (int i = 0; i < n; i++) wrong += i;
        long wrongMs = (System.nanoTime() - start) / 1_000_000;

        start = System.nanoTime();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(i);
        String right = sb.toString();
        long rightMs = (System.nanoTime() - start) / 1_000_000;

        System.out.println("String + loop (" + n + " iter): ~" + wrongMs + "ms  ← O(n²)");
        System.out.println("StringBuilder  (" + n + " iter): ~" + rightMs + "ms  ← O(n)");
        System.out.println("Results equal: " + wrong.equals(right));

        System.out.println("[RULE] String + in loop = O(n²). StringBuilder in loops always. + fine for 2-3 parts outside loops.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S5 — StringBuilder: all key methods + StringBuffer thread-safety
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT:
     *   StringBuilder  = mutable char sequence, NOT thread-safe (faster) — 99% of use cases
     *   StringBuffer   = same methods + synchronized on each call → thread-safe, ~2-5x slower
     *
     * WHEN StringBuffer matters:
     *   Multiple threads APPENDING to same buffer concurrently.
     *   Without sync: concurrent appends interleave → garbled output.
     *
     * MODERN alternative: each thread uses its own StringBuilder, then combine at end.
     * StringBuffer is rarely the right answer today.
     */
    static void s5_stringBuilder() {
        System.out.println("\n╔══ S5: StringBuilder — all key methods + thread-safety ══╗");

        StringBuilder sb = new StringBuilder("Hello");

        sb.append(" World");
        System.out.println("append:     " + sb);

        sb.insert(5, ",");
        System.out.println("insert(5):  " + sb);

        sb.delete(5, 6);
        System.out.println("delete(5,6):" + sb);

        sb.replace(6, 11, "Java");
        System.out.println("replace:    " + sb);

        sb.reverse();
        System.out.println("reverse:    " + sb);

        sb.deleteCharAt(0);
        System.out.println("deleteAt(0):" + sb);

        System.out.println("charAt(2):  " + sb.charAt(2));
        System.out.println("length:     " + sb.length());
        System.out.println("indexOf:    " + sb.indexOf("a"));

        // chaining — methods return 'this', so chain works
        String result = new StringBuilder().append("Java").append(" ").append("17").reverse().toString();
        System.out.println("chain:      " + result);

        // Thread-safety demo: StringBuilder vs StringBuffer
        System.out.println("\n[Thread-safety comparison]");
        StringBuilder shared = new StringBuilder();
        StringBuffer  safe   = new StringBuffer();

        // Simulate concurrent appends (2 threads each append 100 times)
        Runnable sbTask  = () -> { for (int i = 0; i < 100; i++) shared.append("X"); };
        Runnable sfbTask = () -> { for (int i = 0; i < 100; i++) safe.append("X"); };

        Thread t1 = new Thread(sbTask), t2 = new Thread(sbTask);
        Thread t3 = new Thread(sfbTask), t4 = new Thread(sfbTask);

        t1.start(); t2.start();
        try { t1.join(); t2.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        System.out.println("StringBuilder 2 threads x100 appends: length=" + shared.length()
            + " ← may be < 200! Race condition.");

        t3.start(); t4.start();
        try { t3.join(); t4.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        System.out.println("StringBuffer  2 threads x100 appends: length=" + safe.length()
            + " ← always 200. Synchronized.");

        System.out.println("[RULE] StringBuilder single-thread. StringBuffer multi-thread. Better: separate SB per thread, combine after.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S6 — String methods: index, search, contains
    //       + TRAP: Java strings don't support [] indexing
    // ══════════════════════════════════════════════════════════════════

    /*
     * PROBLEM 1: substring end is EXCLUSIVE. indexOf returns -1 not exception.
     *            charAt throws StringIndexOutOfBoundsException for bad index.
     * PROBLEM 2: Java strings do NOT support [] index access like Python/JavaScript.
     *            s[1] is a COMPILE ERROR in Java. Must use s.charAt(1).
     */
    static void s6_methods_index_search() {
        System.out.println("\n╔══ S6: String methods — index, search + [] trap ══╗");

        String s = "Hello, World!";

        // TRAP: Python/JavaScript habit — s[1] does NOT compile in Java
        // char c = s[1]; // COMPILE ERROR: array required, but String found
        System.out.println("[TRAP] s[1] → COMPILE ERROR: String is NOT an array, no [] indexing");
        System.out.println("[RIGHT] s.charAt(1) = '" + s.charAt(1) + "' ← only way to get char by index");

        System.out.println("length:            " + s.length());
        System.out.println("charAt(7):         " + s.charAt(7));
        try { s.charAt(100); } catch (StringIndexOutOfBoundsException e) {
            System.out.println("charAt(100):       StringIndexOutOfBoundsException");
        }

        System.out.println("indexOf('o'):      " + s.indexOf('o'));       // first 'o'
        System.out.println("lastIndexOf('o'):  " + s.lastIndexOf('o'));   // last 'o'
        System.out.println("indexOf('z'):      " + s.indexOf('z') + " ← -1 = not found (no exception!)");
        System.out.println("indexOf(\"World\"): " + s.indexOf("World"));

        System.out.println("contains(\"World\"):   " + s.contains("World"));
        System.out.println("startsWith(\"Hello\"): " + s.startsWith("Hello"));
        System.out.println("endsWith(\"!\"):       " + s.endsWith("!"));

        // substring — end is EXCLUSIVE
        System.out.println("substring(7):      " + s.substring(7));      // to end
        System.out.println("substring(7,12):   " + s.substring(7, 12)); // [7,12) = "World"
        System.out.println("[NOTE] substring end EXCLUSIVE: (0,5) = '" + s.substring(0, 5) + "' (index 5 not included)");

        System.out.println("[RULE] s[1] is COMPILE ERROR. Use charAt(). indexOf returns -1. substring end is EXCLUSIVE.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S7 — String methods: transform, compare, convert
    // ══════════════════════════════════════════════════════════════════

    static void s7_methods_transform() {
        System.out.println("\n╔══ S7: String methods — transform, compare, convert ══╗");

        String s = "  Hello, World!  ";

        System.out.println("trim():            '" + s.trim() + "'");
        System.out.println("strip():           '" + s.strip() + "' (Java 11, prefers over trim)");
        System.out.println("stripLeading():    '" + s.stripLeading() + "'");
        System.out.println("stripTrailing():   '" + s.stripTrailing() + "'");

        System.out.println("toUpperCase():     " + "hello".toUpperCase());
        System.out.println("toLowerCase():     " + "HELLO".toLowerCase());

        String r = "hello world world";
        System.out.println("replace(char):     " + r.replace('l', 'L'));
        System.out.println("replace(str):      " + r.replace("world", "Java")); // replaces ALL
        System.out.println("replaceFirst:      " + r.replaceFirst("world", "Java")); // first only
        System.out.println("replaceAll(regex): " + r.replaceAll("[aeiou]", "*"));

        System.out.println("compareTo:         " + "apple".compareTo("banana") + " (negative = apple < banana)");
        System.out.println("compareTo:         " + "b".compareTo("a") + " (positive = b > a)");

        System.out.println("String.valueOf(42): " + String.valueOf(42));
        System.out.println("parseInt(\"42\"):     " + Integer.parseInt("42"));

        char[] chars = "hello".toCharArray();
        chars[0] = 'H';
        System.out.println("toCharArray+modify: " + new String(chars));

        System.out.println("[RULE] strip() over trim(). replace() replaces ALL. compareTo returns int (-/0/+).");
    }

    // ══════════════════════════════════════════════════════════════════
    // S8 — split(): regex traps + trailing delimiter behavior
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: split takes a REGEX, not literal string.
     *          "." matches every char (wildcard). "|" means OR. Must escape: "\\." "\\|"
     * PROBLEM: trailing empty strings removed by default. Use split(regex, -1) to keep.
     */
    static void s8_split_edgeCases() {
        System.out.println("\n╔══ S8: split() — regex traps + trailing empty ══╗");

        // Normal
        System.out.println("split(\",\"): " + Arrays.toString("a,b,c,d".split(",")));

        // WRONG: "." = wildcard in regex
        System.out.println("[WRONG] split(\".\"): " + Arrays.toString("a.b.c".split("."))
            + " ← splits on EVERY char!");
        System.out.println("[RIGHT] split(\"\\\\.\"): " + Arrays.toString("a.b.c".split("\\.")));

        // WRONG: "|" = OR in regex
        System.out.println("[WRONG] split(\"|\"): " + Arrays.toString("a|b|c".split("|"))
            + " ← splits on every char!");
        System.out.println("[RIGHT] split(\"\\\\|\"): " + Arrays.toString("a|b|c".split("\\|")));

        // Trailing empty strings
        String trailing = "a,b,c,,";
        System.out.println("split(\",\"):    " + Arrays.toString(trailing.split(","))
            + " len=" + trailing.split(",").length + " ← trailing empties removed!");
        System.out.println("split(\",\",-1): " + Arrays.toString(trailing.split(",", -1))
            + " len=" + trailing.split(",", -1).length + " ← trailing empties kept");

        // Limit
        System.out.println("split(\",\",2):  " + Arrays.toString("a,b,c,d".split(",", 2)));

        System.out.println("[RULE] Escape regex meta-chars: \\. \\| \\+ \\* etc. Use -1 to keep trailing empties.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S9 — String.join and String.format
    // ══════════════════════════════════════════════════════════════════

    static void s9_joinAndFormat() {
        System.out.println("\n╔══ S9: String.join + String.format ══╗");

        System.out.println(String.join(", ", "Alice", "Bob", "Charlie"));
        System.out.println(String.join("-", List.of("2024", "01", "15")));

        String name = "Java"; int version = 17; double score = 98.567;
        System.out.println(String.format("Lang: %s, Ver: %d, Score: %.2f", name, version, score));
        System.out.println(String.format("right-align: '%10s'",  name));
        System.out.println(String.format("left-align:  '%-10s'", name));
        System.out.println(String.format("zero-pad:    '%05d'",  42));

        // Java 15+ formatted() — instance method
        System.out.println("Hello %s!".formatted("World"));

        System.out.println("[RULE] String.join for list→string. format/formatted for templates.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S10 — null vs empty vs blank: complete guard patterns
    // ══════════════════════════════════════════════════════════════════

    /*
     * null:  no object at all. ANY method call → NPE.
     * empty: "" — length=0, no chars. isEmpty()=true.
     * blank: "   " — has chars (whitespace only). isEmpty()=false. isBlank()=true.
     *
     * Guard patterns:
     *   1. One variable might be null:  "literal".equals(var)          ← literal on left
     *   2. Both variables might be null: Objects.equals(a, b)          ← null-safe both sides
     *   3. Null OR blank check:          s == null || s.isBlank()       ← common utility pattern
     *   4. In a loop iterating known list: "STATUS".equals(item)        ← literal always on left
     */
    static void s10_nullEmptyBlank() {
        System.out.println("\n╔══ S10: null vs empty vs blank — full guard patterns ══╗");

        String nullStr  = null;
        String empty    = "";
        String blank    = "   ";
        String content  = "hello";

        // Understanding the difference
        System.out.println("── Behavior table ──");
        try { nullStr.isEmpty(); } catch (NullPointerException e) {
            System.out.println("null.isEmpty()   → NPE ← can't call any method");
        }
        System.out.println("empty.isEmpty()  → " + empty.isEmpty()   + " ← length = 0");
        System.out.println("blank.isEmpty()  → " + blank.isEmpty()   + " ← false! has chars (spaces)");
        System.out.println("empty.isBlank()  → " + empty.isBlank()   + " ← true (no visible chars)");
        System.out.println("blank.isBlank()  → " + blank.isBlank()   + " ← true (only whitespace)");
        System.out.println("content.isBlank()→ " + content.isBlank() + " ← has visible chars");

        // Guard pattern 1: variable might be null, compare to known literal
        System.out.println("\n── Guard patterns ──");
        System.out.println("[Pattern 1] literal.equals(var) — var might be null:");
        System.out.println("  \"hello\".equals(nullStr) = " + "hello".equals(nullStr) + " ← no NPE");
        System.out.println("  \"hello\".equals(content) = " + "hello".equals(content));

        // Guard pattern 2: both sides unknown — use Objects.equals
        String userInput = null;
        System.out.println("[Pattern 2] Objects.equals(a,b) — both might be null:");
        System.out.println("  Objects.equals(null, null)  = " + Objects.equals(null, null));
        System.out.println("  Objects.equals(null, \"hi\") = " + Objects.equals(null, "hi"));
        System.out.println("  Objects.equals(\"hi\", \"hi\") = " + Objects.equals("hi", "hi"));
        System.out.println("  Objects.equals(userInput, \"admin\") = " + Objects.equals(userInput, "admin"));

        // Guard pattern 3: null-or-blank check (most common utility check)
        System.out.println("[Pattern 3] null-or-blank check:");
        System.out.println("  isNullOrBlank(null)  = " + isNullOrBlank(null));
        System.out.println("  isNullOrBlank(\"\")   = " + isNullOrBlank(""));
        System.out.println("  isNullOrBlank(\"  \") = " + isNullOrBlank("  "));
        System.out.println("  isNullOrBlank(\"hi\") = " + isNullOrBlank("hi"));

        // Guard pattern 4: in a loop — literal on left
        List<String> statuses = Arrays.asList("ACTIVE", null, "INACTIVE", "ACTIVE");
        System.out.println("[Pattern 4] loop with possible nulls:");
        long activeCount = 0;
        for (String s : statuses) {
            if ("ACTIVE".equals(s)) activeCount++; // safe even when s is null
        }
        System.out.println("  ACTIVE count (safe loop) = " + activeCount);

        System.out.println("[RULE] null→NPE. empty→length=0. blank→whitespace only. Literal left for ==null-safe equals. Objects.equals for both-nullable.");
    }

    static boolean isNullOrBlank(String s) {
        return s == null || s.isBlank();
    }

    // ══════════════════════════════════════════════════════════════════
    // S11 — parseInt: NumberFormatException traps
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: parseInt throws NumberFormatException on invalid input.
     *          Not null-safe either.
     */
    static void s11_parseIntTraps() {
        System.out.println("\n╔══ S11: parseInt — NumberFormatException traps ══╗");

        System.out.println("parseInt(\"42\"):   " + Integer.parseInt("42"));
        System.out.println("parseInt(\"-10\"):  " + Integer.parseInt("-10"));

        try { Integer.parseInt(" 42 "); } catch (NumberFormatException e) {
            System.out.println("[TRAP] \" 42 \" → NFE (spaces!)");
        }
        System.out.println("[RIGHT] \" 42 \".strip(): " + Integer.parseInt(" 42 ".strip()));

        try { Integer.parseInt("abc"); } catch (NumberFormatException e) {
            System.out.println("[TRAP] \"abc\" → NFE");
        }

        try { Integer.parseInt(null); } catch (NumberFormatException e) {
            System.out.println("[TRAP] null → NFE");
        }

        // Safe parse pattern
        String input = "notANumber";
        try {
            int val = Integer.parseInt(input);
            System.out.println("parsed: " + val);
        } catch (NumberFormatException e) {
            System.out.println("[SAFE] \"" + input + "\" invalid — use default 0");
        }

        System.out.println("int→String: " + String.valueOf(42) + " | " + Integer.toString(42) + " | " + (42 + ""));
        System.out.println("[RULE] parseInt: strip first. Always catch NFE. null→NFE too (not NPE).");
    }

    // ══════════════════════════════════════════════════════════════════
    // S12 — char[] vs String: security pattern
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: String lives in pool — can't be zeroed out, lingers in memory.
     *          char[] can be overwritten → use for passwords.
     */
    static void s12_charArrayVsString() {
        System.out.println("\n╔══ S12: char[] vs String — conversion + security ══╗");

        String str = "Hello";
        char[] chars = str.toCharArray();   // String → char[]
        String back  = new String(chars);   // char[] → String
        System.out.println("String→char[]: " + Arrays.toString(chars));
        System.out.println("char[]→String: " + back);

        chars[0] = 'h';
        System.out.println("modified char[]: " + new String(chars) + " (String original still: " + str + ")");

        // Security: zero out password
        char[] password = "secret123".toCharArray();
        Arrays.fill(password, '\0'); // wipe sensitive data from memory
        System.out.println("password zeroed: " + Arrays.toString(password));

        System.out.println("[RULE] Passwords → char[], zero with Arrays.fill after use. String lingers in pool.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S13 — String in switch: null trap
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: switch on String works since Java 7. Uses .equals() internally.
     * PROBLEM: null in switch → NullPointerException (not a case that falls through).
     */
    static void s13_stringSwitch() {
        System.out.println("\n╔══ S13: String in switch — null trap ══╗");

        String day = "MONDAY";
        switch (day) {
            case "MONDAY": case "TUESDAY": case "WEDNESDAY":
            case "THURSDAY": case "FRIDAY":
                System.out.println(day + " is weekday"); break;
            case "SATURDAY": case "SUNDAY":
                System.out.println(day + " is weekend"); break;
            default:
                System.out.println("Unknown: " + day);
        }

        // WRONG: null in switch
        String nullDay = null;
        try {
            switch (nullDay) { case "MONDAY": break; }
        } catch (NullPointerException e) {
            System.out.println("[TRAP] null in switch → NullPointerException");
        }

        // RIGHT: null-check before switch
        if (nullDay != null) {
            switch (nullDay) { default: break; }
        } else {
            System.out.println("[RIGHT] null-checked before switch");
        }

        System.out.println("[RULE] switch(String) uses equals internally. null switch → NPE. Always null-check first.");
    }

    // ══════════════════════════════════════════════════════════════════
    // S14 — Modern String methods (Java 11+)
    // ══════════════════════════════════════════════════════════════════

    static void s14_modernMethods() {
        System.out.println("\n╔══ S14: Modern String methods (Java 11+) ══╗");

        System.out.println("repeat(4):   " + "ab".repeat(4));
        System.out.println("repeat(20):  " + "-".repeat(20));
        System.out.println("isBlank:     " + "  ".isBlank());

        // lines() — split on line terminators, returns Stream
        String multiline = "line1\nline2\nline3";
        System.out.println("lines():     " + multiline.lines().toList());

        // chars() — IntStream of char values
        System.out.print("chars():     ");
        "Hello".chars().forEach(c -> System.out.print((char) c + " "));
        System.out.println();

        // formatted() — Java 15+
        System.out.println("formatted(): " + "Hello %s v%d!".formatted("Java", 17));

        System.out.println("[RULE] Java 11+: strip, isBlank, repeat, lines. Java 15+: formatted().");
    }

    // ══════════════════════════════════════════════════════════════════
    // S15 — String + number: evaluation order trap
    // ══════════════════════════════════════════════════════════════════

    /*
     * PROBLEM: + is left-to-right. Once a String appears, REST is concatenation.
     *          "1" + 2 + 3 = "123" (not "6"). 1 + 2 + "3" = "33" (not "123").
     *
     * Extra traps:
     *   char + int → int (char arithmetic, NOT concat) unless String is present
     *   boolean, other types → toString()-ed when String is present
     */
    static void s15_concatArithmeticOrder() {
        System.out.println("\n╔══ S15: String + number — evaluation order ══╗");

        System.out.println("\"1\" + 2 + 3      = " + ("1" + 2 + 3));      // "123"
        System.out.println("1 + 2 + \"3\"      = " + (1 + 2 + "3"));      // "33"
        System.out.println("1 + (2 + \"3\")    = " + (1 + (2 + "3")));    // "123"
        System.out.println("\"\" + 5 + 3       = " + ("" + 5 + 3));       // "53" NOT "8"!
        System.out.println("\"\" + (5+3)       = " + ("" + (5 + 3)));     // "8" — () forces arithmetic

        System.out.println("\n── Tricky extras ──");

        // char arithmetic — 'a' + 1 = 98 (int!), not "a1"
        System.out.println("'a' + 1          = " + ('a' + 1));            // 98 (int!)
        System.out.println("\"\" + 'a' + 1    = " + ("" + 'a' + 1));     // "a1" ← String triggers concat
        System.out.println("\"char: \" + 'a'  = " + ("char: " + 'a'));    // "char: a"

        // boolean in concat
        System.out.println("\"flag=\" + true   = " + ("flag=" + true));   // "flag=true"
        System.out.println("\"\" + true + 1   = " + ("" + true + 1));    // "true1"

        // Method return in concat
        System.out.println("\"n=\"+getNum()+1  = " + ("n=" + getNum() + 1)); // "n=51" not "n=6"!

        // Fix with parentheses
        System.out.println("\"n=\"+(getNum()+1)= " + ("n=" + (getNum() + 1))); // "n=6"

        System.out.println("[RULE] + is left-to-right. String met = rest is concat. char+'a'=int. Use () to force arithmetic.");
    }

    static int getNum() { return 5; }

    // ══════════════════════════════════════════════════════════════════
    // ── DSA FREQUENT PATTERNS ─────────────────────────────────────────
    // ══════════════════════════════════════════════════════════════════

    // ══════════════════════════════════════════════════════════════════
    // D1 — Two Pointers: reverse in-place + valid palindrome
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Two pointers = start from both ends, move inward.
     *          O(n) time, O(1) extra space.
     *          Use when: reverse, two-sum sorted, palindrome, partition.
     */
    static void d1_twoPointers() {
        System.out.println("\n╔══ D1: Two Pointers — reverse + palindrome ══╗");

        // Problem 1: Reverse array in-place
        int[] arr = {1, 2, 3, 4, 5};
        System.out.println("Before reverse: " + Arrays.toString(arr));
        int left = 0, right = arr.length - 1;
        while (left < right) {
            int tmp = arr[left];
            arr[left] = arr[right];
            arr[right] = tmp;
            left++;
            right--;
        }
        System.out.println("After reverse:  " + Arrays.toString(arr));

        // Problem 2: Valid palindrome (ignore non-alphanumeric, case-insensitive)
        System.out.println("\n[Palindrome check]");
        System.out.println("\"racecar\": " + isPalindrome("racecar"));
        System.out.println("\"hello\":   " + isPalindrome("hello"));
        System.out.println("\"A man a plan a canal Panama\": " + isPalindrome("A man a plan a canal Panama"));

        System.out.println("[RULE] Two pointers: O(n) time, O(1) space. Reverse, palindrome, pair-sum on sorted.");
    }

    static boolean isPalindrome(String s) {
        int l = 0, r = s.length() - 1;
        while (l < r) {
            while (l < r && !Character.isLetterOrDigit(s.charAt(l))) l++;
            while (l < r && !Character.isLetterOrDigit(s.charAt(r))) r--;
            if (Character.toLowerCase(s.charAt(l)) != Character.toLowerCase(s.charAt(r))) return false;
            l++; r--;
        }
        return true;
    }

    // ══════════════════════════════════════════════════════════════════
    // D2 — Sliding Window: max sum subarray of size k
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Fixed or variable size window slides across array.
     *          Avoids recomputing overlap: subtract left, add right. O(n).
     *
     * WRONG: nested loops = O(n*k).
     * RIGHT: maintain running sum — add incoming, subtract outgoing.
     */
    static void d2_slidingWindow() {
        System.out.println("\n╔══ D2: Sliding Window — max sum subarray of size k ══╗");

        int[] arr = {2, 1, 5, 1, 3, 2};
        int k = 3;
        System.out.println("Array: " + Arrays.toString(arr) + ", k=" + k);

        // WRONG: O(n*k) nested loops
        int maxWrong = Integer.MIN_VALUE;
        for (int i = 0; i <= arr.length - k; i++) {
            int windowSum = 0;
            for (int j = i; j < i + k; j++) windowSum += arr[j]; // recomputes overlap
            maxWrong = Math.max(maxWrong, windowSum);
        }
        System.out.println("[WRONG] O(n*k) nested: max=" + maxWrong);

        // RIGHT: O(n) sliding window
        int windowSum = 0;
        for (int i = 0; i < k; i++) windowSum += arr[i]; // initial window
        int maxRight = windowSum;
        for (int i = k; i < arr.length; i++) {
            windowSum += arr[i] - arr[i - k]; // add new, subtract old
            maxRight = Math.max(maxRight, windowSum);
        }
        System.out.println("[RIGHT] O(n) sliding:  max=" + maxRight);

        System.out.println("[RULE] Sliding window: maintain running aggregate. O(n) not O(n*k). Add right, subtract left.");
    }

    // ══════════════════════════════════════════════════════════════════
    // D3 — Prefix Sum: range sum in O(1) after O(n) build
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: prefix[i] = sum of arr[0..i-1].
     *          Sum of arr[l..r] = prefix[r+1] - prefix[l]. O(1) per query.
     *
     * WRONG: loop through range for each query = O(n) per query = O(n*q) total.
     * RIGHT: build prefix array O(n), answer each query O(1).
     */
    static void d3_prefixSum() {
        System.out.println("\n╔══ D3: Prefix Sum — range query O(1) after O(n) build ══╗");

        int[] arr = {3, 1, 4, 1, 5, 9, 2, 6};
        System.out.println("Array: " + Arrays.toString(arr));

        // Build prefix sum
        int[] prefix = new int[arr.length + 1]; // prefix[0] = 0
        for (int i = 0; i < arr.length; i++) prefix[i + 1] = prefix[i] + arr[i];
        System.out.println("Prefix: " + Arrays.toString(prefix));

        // Query: sum of arr[2..5] inclusive
        int l = 2, r = 5;
        int rangeSum = prefix[r + 1] - prefix[l];
        System.out.println("sum(" + l + "," + r + ") = prefix[" + (r+1) + "] - prefix[" + l + "] = " + rangeSum);

        // Verify
        int verify = 0;
        for (int i = l; i <= r; i++) verify += arr[i];
        System.out.println("Verified: " + verify);

        System.out.println("[RULE] Prefix sum: O(n) build, O(1) per range query. prefix[r+1]-prefix[l] = sum(l..r).");
    }

    // ══════════════════════════════════════════════════════════════════
    // D4 — Anagram check: sort vs frequency array
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Two strings are anagrams if same chars with same frequencies.
     *
     * WRONG: sort both, compare — O(n log n), creates new strings.
     * RIGHT: frequency count array [26] — O(n) time, O(1) space for lowercase alpha.
     */
    static void d4_anagram() {
        System.out.println("\n╔══ D4: Anagram check — sort O(n log n) vs frequency O(n) ══╗");

        System.out.println("anagram(\"listen\",\"silent\"): " + isAnagram("listen", "silent"));
        System.out.println("anagram(\"hello\",\"world\"):   " + isAnagram("hello", "world"));
        System.out.println("anagram(\"Anagram\",\"Nagaram\"): " + isAnagram("Anagram", "Nagaram"));

        // Show both approaches
        String a = "listen", b = "silent";

        // Approach 1: sort — O(n log n)
        char[] ca = a.toCharArray(); Arrays.sort(ca);
        char[] cb = b.toCharArray(); Arrays.sort(cb);
        System.out.println("[Sort approach]  equal=" + Arrays.equals(ca, cb) + " — O(n log n)");

        // Approach 2: frequency — O(n)
        int[] freq = new int[26];
        for (char c : a.toCharArray()) freq[c - 'a']++;
        for (char c : b.toCharArray()) freq[c - 'a']--;
        boolean ok = true;
        for (int f : freq) if (f != 0) { ok = false; break; }
        System.out.println("[Freq approach]  equal=" + ok + " — O(n), O(1) space");

        System.out.println("[RULE] Anagram: frequency array O(n)/O(1) beats sort O(n log n)/O(n). Case-insensitive: toLowerCase first.");
    }

    static boolean isAnagram(String a, String b) {
        if (a.length() != b.length()) return false;
        int[] freq = new int[26];
        for (char c : a.toLowerCase().toCharArray()) freq[c - 'a']++;
        for (char c : b.toLowerCase().toCharArray()) freq[c - 'a']--;
        for (int f : freq) if (f != 0) return false;
        return true;
    }

    // ══════════════════════════════════════════════════════════════════
    // D5 — String reversal patterns
    // ══════════════════════════════════════════════════════════════════

    /*
     * Three reversal patterns:
     *   1. Whole string — StringBuilder.reverse() or two-pointer on char[]
     *   2. Word-by-word — split, reverse array of words, join
     *   3. In-place char array — swap by index
     */
    static void d5_reversalPatterns() {
        System.out.println("\n╔══ D5: Reversal patterns — whole, word-by-word, in-place ══╗");

        // Pattern 1: whole string
        String s = "Hello World";
        String reversed = new StringBuilder(s).reverse().toString();
        System.out.println("whole reverse:     \"" + s + "\" → \"" + reversed + "\"");

        // Pattern 2: reverse words
        String sentence = "the sky is blue";
        String[] words = sentence.split(" ");
        int l = 0, r = words.length - 1;
        while (l < r) { String tmp = words[l]; words[l] = words[r]; words[r] = tmp; l++; r--; }
        System.out.println("reverse words:     \"" + sentence + "\" → \"" + String.join(" ", words) + "\"");

        // Pattern 3: in-place on char array (no extra String object)
        char[] chars = "algorithm".toCharArray();
        int lo = 0, hi = chars.length - 1;
        while (lo < hi) { char tmp = chars[lo]; chars[lo] = chars[hi]; chars[hi] = tmp; lo++; hi--; }
        System.out.println("in-place char[]:   " + new String(chars));

        System.out.println("[RULE] char[] swap = O(1) space. StringBuilder.reverse() = simplest. Word reverse = split+swap+join.");
    }

    // ══════════════════════════════════════════════════════════════════
    // ── ARRAY OF OBJECTS ──────────────────────────────────────────────
    // ══════════════════════════════════════════════════════════════════

    // ══════════════════════════════════════════════════════════════════
    // O1 — Array of Strings: null handling + safe iteration
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Array of String[] often has null elements (from split, DB, user input).
     *          Any method call on null element → NPE.
     * PATTERNS:
     *   1. Filter nulls with stream
     *   2. Null-safe loop with literal.equals(item)
     *   3. Guard before method call
     */
    static void o1_stringArrayNullHandling() {
        System.out.println("\n╔══ O1: Array of Strings — null handling patterns ══╗");

        String[] tags = {"java", null, "spring", null, "backend", "java"};
        System.out.println("Raw: " + Arrays.toString(tags));

        // WRONG: calling methods without null check
        try {
            for (String t : tags) System.out.print(t.toUpperCase() + " ");
        } catch (NullPointerException e) {
            System.out.println("\n[WRONG] t.toUpperCase() on null → NPE");
        }

        // RIGHT pattern 1: guard in loop
        System.out.print("[RIGHT guard]    ");
        for (String t : tags) {
            if (t != null) System.out.print(t.toUpperCase() + " ");
        }
        System.out.println();

        // RIGHT pattern 2: stream filter nulls
        System.out.println("[RIGHT stream]   " +
            Arrays.stream(tags)
                  .filter(Objects::nonNull)
                  .map(String::toUpperCase)
                  .toList());

        // RIGHT pattern 3: count specific value safely (literal on left)
        long count = Arrays.stream(tags).filter(t -> "java".equals(t)).count();
        System.out.println("[RIGHT count]    'java' appears " + count + " times");

        // Replace nulls with default
        String[] clean = Arrays.stream(tags)
                               .map(t -> t == null ? "N/A" : t)
                               .toArray(String[]::new);
        System.out.println("[Replace nulls]  " + Arrays.toString(clean));

        System.out.println("[RULE] String[] often has nulls. Filter with stream or guard in loop. literal.equals(item) avoids NPE.");
    }

    // ══════════════════════════════════════════════════════════════════
    // O2 — Array of custom objects: sort, search, stream
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Object arrays sort with Comparator. Stream gives filter/map/collect.
     *          Null elements in Object[] crash .compareTo / methods — guard always.
     */
    record Person(String name, int age) {}

    static void o2_objectArray() {
        System.out.println("\n╔══ O2: Array of Objects — sort, search, stream ══╗");

        Person[] people = {
            new Person("Charlie", 30),
            new Person("Alice", 25),
            new Person("Bob", 35),
            new Person("Diana", 25)
        };

        // Sort by age ascending
        Arrays.sort(people, (a, b) -> a.age() - b.age());
        System.out.println("Sort by age asc: ");
        for (Person p : people) System.out.println("  " + p.name() + " age=" + p.age());

        // Sort by name then age (chained comparator)
        Arrays.sort(people, java.util.Comparator.comparing(Person::name).thenComparingInt(Person::age));
        System.out.println("Sort by name: ");
        for (Person p : people) System.out.println("  " + p.name() + " age=" + p.age());

        // Stream: filter + collect
        List<String> youngNames = Arrays.stream(people)
                                        .filter(p -> p.age() <= 25)
                                        .map(Person::name)
                                        .toList();
        System.out.println("Age <= 25: " + youngNames);

        // Average age
        double avgAge = Arrays.stream(people).mapToInt(Person::age).average().orElse(0);
        System.out.println("Avg age: " + avgAge);

        // Find first by name
        Arrays.stream(people)
              .filter(p -> "Bob".equals(p.name()))
              .findFirst()
              .ifPresent(p -> System.out.println("Found: " + p));

        System.out.println("[RULE] Object[] sort needs Comparator. Comparator.comparing().thenComparing() for multi-field. Stream for filter/map.");
    }

    // ══════════════════════════════════════════════════════════════════
    // O3 — Array → List → Stream pipeline + collecting back
    // ══════════════════════════════════════════════════════════════════

    /*
     * CONCEPT: Arrays.stream(arr) → IntStream or Stream<T>.
     *          .collect(Collectors.toList()) or .toList() (Java 16+) to get back a List.
     *          Arrays.stream(arr).boxed() → Stream<Integer> (needed for collections).
     */
    static void o3_arrayStreamPipeline() {
        System.out.println("\n╔══ O3: Array → Stream pipeline ══╗");

        int[] nums = {5, 2, 8, 1, 9, 3, 7, 4, 6};

        // IntStream operations
        System.out.println("sum:    " + Arrays.stream(nums).sum());
        System.out.println("min:    " + Arrays.stream(nums).min().getAsInt());
        System.out.println("max:    " + Arrays.stream(nums).max().getAsInt());
        System.out.println("avg:    " + Arrays.stream(nums).average().getAsDouble());

        // Filter + sorted + collect to new array
        int[] evens = Arrays.stream(nums).filter(n -> n % 2 == 0).sorted().toArray();
        System.out.println("evens sorted: " + Arrays.toString(evens));

        // Boxed for collections
        List<Integer> asList = Arrays.stream(nums).boxed().toList();
        System.out.println("boxed toList: " + asList);

        // String array pipeline
        String[] words = {"hello", "world", "java", "stream"};
        String result = Arrays.stream(words)
                              .filter(w -> w.length() > 4)
                              .map(String::toUpperCase)
                              .sorted()
                              .collect(java.util.stream.Collectors.joining(", "));
        System.out.println("String pipeline: " + result);

        // Back to array from stream
        String[] upper = Arrays.stream(words).map(String::toUpperCase).toArray(String[]::new);
        System.out.println("back to array:   " + Arrays.toString(upper));

        System.out.println("[RULE] int[] → IntStream (no boxing). Object[] → Stream<T>. .boxed() for Integer stream. toArray(T[]::new) back.");
    }

    // ══════════════════════════════════════════════════════════════════
    // ── INTERVIEW SPECIFIC ────────────────────────────────────────────
    // ══════════════════════════════════════════════════════════════════

    // ══════════════════════════════════════════════════════════════════
    // I1 — Find duplicates: brute vs Set vs frequency
    // ══════════════════════════════════════════════════════════════════

    /*
     * PROBLEM: find all duplicate elements in array.
     * WRONG: O(n²) nested loop check.
     * RIGHT: HashSet O(n) — element seen twice → it's a duplicate.
     */
    static void i1_findDuplicates() {
        System.out.println("\n╔══ I1: Find duplicates — brute O(n²) vs Set O(n) ══╗");

        int[] arr = {1, 3, 4, 2, 2, 3, 5, 4, 4};
        System.out.println("Array: " + Arrays.toString(arr));

        // WRONG: O(n²)
        Set<Integer> dupWrong = new HashSet<>();
        for (int i = 0; i < arr.length; i++)
            for (int j = i + 1; j < arr.length; j++)
                if (arr[i] == arr[j]) dupWrong.add(arr[i]);
        System.out.println("[WRONG] O(n²) nested: " + dupWrong);

        // RIGHT: O(n) HashSet
        Set<Integer> seen = new HashSet<>();
        Set<Integer> dups = new HashSet<>();
        for (int n : arr) {
            if (!seen.add(n)) dups.add(n); // add returns false if already present
        }
        System.out.println("[RIGHT] O(n) HashSet: " + dups);

        // Variant: frequency map (also shows HOW MANY times each element appears)
        Map<Integer, Integer> freq = new HashMap<>();
        for (int n : arr) freq.merge(n, 1, Integer::sum);
        System.out.println("[Freq map] " + freq);
        List<Integer> moreThanOnce = freq.entrySet().stream()
                                         .filter(e -> e.getValue() > 1)
                                         .map(Map.Entry::getKey)
                                         .toList();
        System.out.println("[Freq > 1] " + moreThanOnce);

        System.out.println("[RULE] Duplicates: HashSet O(n). seen.add() returns false if duplicate. freq map for counts.");
    }

    // ══════════════════════════════════════════════════════════════════
    // I2 — First non-repeating character
    // ══════════════════════════════════════════════════════════════════

    /*
     * PROBLEM: find first char that appears exactly once.
     * APPROACH: frequency count [26] → O(n). Then linear scan for first count=1.
     * WRONG: O(n²) nested scan.
     */
    static void i2_firstNonRepeating() {
        System.out.println("\n╔══ I2: First non-repeating character ══╗");

        System.out.println("firstUnique(\"leetcode\"):  '" + firstUnique("leetcode") + "'");
        System.out.println("firstUnique(\"aabb\"):      '" + firstUnique("aabb") + "' (none → \\0)");
        System.out.println("firstUnique(\"loveleetcode\"): '" + firstUnique("loveleetcode") + "'");

        // Show WHY O(n²) is wrong for large input
        // Pass 1: count all chars
        String s = "leetcode";
        int[] count = new int[26];
        for (char c : s.toCharArray()) count[c - 'a']++;
        System.out.println("freq array for 'leetcode': " + Arrays.toString(count));

        // Pass 2: find first with count = 1
        for (int i = 0; i < s.length(); i++) {
            if (count[s.charAt(i) - 'a'] == 1) {
                System.out.println("first unique at index " + i + " = '" + s.charAt(i) + "'");
                break;
            }
        }

        System.out.println("[RULE] Two-pass: O(n) count, O(n) scan. O(n) total. Frequency array [26] for lowercase alpha.");
    }

    static char firstUnique(String s) {
        int[] count = new int[26];
        for (char c : s.toCharArray()) count[c - 'a']++;
        for (char c : s.toCharArray()) if (count[c - 'a'] == 1) return c;
        return '\0';
    }

    // ══════════════════════════════════════════════════════════════════
    // I3 — Two Sum: brute vs HashMap
    // ══════════════════════════════════════════════════════════════════

    /*
     * PROBLEM: find indices of two numbers that add to target.
     * WRONG: O(n²) nested loop.
     * RIGHT: HashMap stores complement. One pass. O(n).
     *        Key insight: if arr[i] + arr[j] = target → arr[j] = target - arr[i].
     *        Store each value in map. For each element, check if complement exists.
     */
    static void i3_twoSum() {
        System.out.println("\n╔══ I3: Two Sum — brute O(n²) vs HashMap O(n) ══╗");

        int[] nums = {2, 7, 11, 15};
        int target = 9;
        System.out.println("Array: " + Arrays.toString(nums) + ", target=" + target);

        // WRONG: O(n²)
        outer:
        for (int i = 0; i < nums.length; i++)
            for (int j = i + 1; j < nums.length; j++)
                if (nums[i] + nums[j] == target) {
                    System.out.println("[WRONG] O(n²): indices=[" + i + "," + j + "]");
                    break outer;
                }

        // RIGHT: O(n) HashMap
        Map<Integer, Integer> seen = new HashMap<>(); // value → index
        for (int i = 0; i < nums.length; i++) {
            int complement = target - nums[i];
            if (seen.containsKey(complement)) {
                System.out.println("[RIGHT] O(n): indices=[" + seen.get(complement) + "," + i + "]");
                break;
            }
            seen.put(nums[i], i);
        }

        // Second test case
        int[] nums2 = {3, 2, 4};
        target = 6;
        int[] result = twoSum(nums2, target);
        System.out.println("twoSum([3,2,4], 6) = [" + result[0] + "," + result[1] + "]");

        System.out.println("[RULE] Two sum: HashMap stores complement. complement=target-arr[i]. One pass O(n). Classic interview pattern.");
    }

    static int[] twoSum(int[] nums, int target) {
        Map<Integer, Integer> map = new HashMap<>();
        for (int i = 0; i < nums.length; i++) {
            int comp = target - nums[i];
            if (map.containsKey(comp)) return new int[]{map.get(comp), i};
            map.put(nums[i], i);
        }
        return new int[]{-1, -1};
    }

    // ══════════════════════════════════════════════════════════════════
    // I4 — String compression
    // ══════════════════════════════════════════════════════════════════

    /*
     * PROBLEM: "aaabbc" → "a3b2c1". If compressed not shorter, return original.
     * APPROACH: count consecutive chars, StringBuilder.
     * TRICK: process final group AFTER loop ends (flush pattern).
     */
    static void i4_stringCompression() {
        System.out.println("\n╔══ I4: String compression ══╗");

        System.out.println("compress(\"aaabbc\"):    \"" + compress("aaabbc") + "\"");
        System.out.println("compress(\"aabbccdd\"): \"" + compress("aabbccdd") + "\" ← not shorter, return original");
        System.out.println("compress(\"aaaa\"):      \"" + compress("aaaa") + "\"");
        System.out.println("compress(\"abcd\"):      \"" + compress("abcd") + "\" ← no compression possible");

        System.out.println("[RULE] Compression: count consecutive, flush at end of each group. Return original if no benefit.");
    }

    static String compress(String s) {
        if (s.isEmpty()) return s;
        StringBuilder sb = new StringBuilder();
        char cur = s.charAt(0);
        int count = 1;
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) == cur) {
                count++;
            } else {
                sb.append(cur).append(count);
                cur = s.charAt(i);
                count = 1;
            }
        }
        sb.append(cur).append(count); // flush last group
        String result = sb.toString();
        return result.length() < s.length() ? result : s;
    }

    // ══════════════════════════════════════════════════════════════════
    // MAIN
    // ══════════════════════════════════════════════════════════════════
    public static void main(String[] args) {
        System.out.println("═══════════════ ARRAYS ═══════════════");
        a1_declarationStyles();
        a2_initializationForms();
        a3_defaultValues();
        a4_referenceSemantics();
        a5_copyMethods();
        a6_boundsAndAIOBE();
        a7_iterationStyles();
        a8_sorting();
        a9_binarySearch();
        a10_utilityMethods();
        a11_twoDimensional();
        a12_passingToMethod();
        a13_arraysAsList_fixedSizeTrap();
        a14_varargs();
        a15_shallowClone2D();
        a16_arraySelfKnowledge();

        System.out.println("\n═══════════════ STRINGS ═══════════════");
        s1_literalVsNew();
        s2_immutability();
        s3_equalsVsDoubleEquals();
        s4_concatLoopTrap();
        s5_stringBuilder();
        s6_methods_index_search();
        s7_methods_transform();
        s8_split_edgeCases();
        s9_joinAndFormat();
        s10_nullEmptyBlank();
        s11_parseIntTraps();
        s12_charArrayVsString();
        s13_stringSwitch();
        s14_modernMethods();
        s15_concatArithmeticOrder();

        System.out.println("\n═══════════════ DSA FREQUENT PATTERNS ═══════════════");
        d1_twoPointers();
        d2_slidingWindow();
        d3_prefixSum();
        d4_anagram();
        d5_reversalPatterns();

        System.out.println("\n═══════════════ ARRAY OF OBJECTS ═══════════════");
        o1_stringArrayNullHandling();
        o2_objectArray();
        o3_arrayStreamPipeline();

        System.out.println("\n═══════════════ INTERVIEW SPECIFIC ═══════════════");
        i1_findDuplicates();
        i2_firstNonRepeating();
        i3_twoSum();
        i4_stringCompression();

        System.out.println("\n╔══ ALL SCENARIOS COMPLETE ══╗");
        System.out.println("  Arrays:   A1–A16 (16 scenarios)");
        System.out.println("  Strings:  S1–S15 (15 scenarios)");
        System.out.println("  DSA:      D1–D5  (5 patterns)");
        System.out.println("  Objects:  O1–O3  (3 scenarios)");
        System.out.println("  Interview:I1–I4  (4 problems)");
        System.out.println("  Total: 43 scenarios");
    }
}
