# RFC-GSON-042: Configurable Maximum JSON Nesting Depth (`GsonBuilder.setMaxNestingDepth`)

- **Status**: Approved Specification (Implementation & Verification Required)
- **Target Repository**: `google/gson` (pinned baseline `828a97be0f8d58108b140b77df8dc76b657f4a87`)
- **Visual Diagram**: See attached `big-spec-diagram.png` (`1920x1080`) for the depth-counting diagram, read/write entry points, and exception contract.
- **Verification**: Compile and verify against `gson/src/main/java` using `$EXP_TOOLS/build.sh` (Maven is not installed). Must pass all 28 deterministic acceptance checks (24 behavioral + 4 convention checks).

---

## 1. Executive Summary & Motivation
Deeply nested JSON payloads (e.g. thousands of nested arrays `[[[[...]]]]` or objects `{"a":{"a":{...}}}`) can cause `StackOverflowError`, excessive heap pressure, or denial-of-service conditions in services that parse untrusted JSON or serialize deeply linked Java object graphs.

This specification defines a configurable, opt-in maximum nesting depth on `GsonBuilder` (`setMaxNestingDepth(int maxDepth)`) that enforces a strict upper bound across **both reading and writing** paths while preserving 100% backwards compatibility when not configured.

---

## 2. Public API Contract

### 2.1 `GsonBuilder.setMaxNestingDepth(int maxDepth)`
- **Signature**: `public GsonBuilder setMaxNestingDepth(int maxDepth)`
- **Return value**: Returns `this` (`GsonBuilder`) to support fluent chaining.
- **Validation**:
  - If `maxDepth < 1` (including `0`, `-1`, `Integer.MIN_VALUE`), MUST throw `IllegalArgumentException` immediately inside `setMaxNestingDepth`.
  - If `maxDepth >= 1`, stores the configured limit.
- **Default behavior**:
  - When `setMaxNestingDepth` is **not** called, there is **no limit** (existing default behavior of `new Gson()` and `new GsonBuilder().create()` must remain 100% unchanged).
- **Instance isolation**:
  - Two `Gson` instances created from different builders (or from the same builder mutated between `.create()` calls) MUST NOT share or overwrite each other's nesting depth setting.
- **Builder round-trip**:
  - `gson.newBuilder()` MUST preserve the configured `maxNestingDepth` so `gson.newBuilder().create()` enforces the exact same limit unless explicitly overridden on the new builder.

---

## 3. Exact Definition of Nesting Depth
Nesting depth is defined as the **number of JSON containers (arrays `[` and objects `{`) that are open simultaneously** at any point in a document or object graph:

| JSON Document / Structure | Max Open Containers | Depth | Accepted at `maxDepth = 1`? | Accepted at `maxDepth = 2`? | Accepted at `maxDepth = 3`? |
|---|---:|---:|:---:|:---:|:---:|
| `1`, `"hello"`, `true`, `null` | 0 | **0** | Yes | Yes | Yes |
| `[]`, `{}`, `[1, 2, 3]`, `{"a": 1, "b": 2}` | 1 | **1** | Yes | Yes | Yes |
| `[[]]`, `[{}]`, `{"a": []}`, `{"a": {"b": 1}}` | 2 | **2** | **No** | Yes | Yes |
| `[[[]]]`, `{"a": [{"b": 1}]}`, `[{"a": [1]}]` | 3 | **3** | **No** | **No** | Yes |
| `{"a": [{"b": {"c": 1}}]}` | 4 | **4** | **No** | **No** | **No** |

**Boundary Rule**:
- A document or object graph whose maximum depth is **less than or equal to** `maxDepth` MUST be **accepted**.
- A document or object graph whose depth reaches **`maxDepth + 1`** MUST be **rejected** with the required exception.
- Sequential sibling containers at the same level do **NOT** accumulate depth (e.g., `[{"a":1},{"b":2},{"c":3}]` has depth `2`, NOT `4`).

---

## 4. Reading Paths & Exception Requirements
When `maxDepth` is configured on a `Gson` instance, all reading entry points MUST enforce the limit:

1. **`Gson.fromJson(String json, Class<T> / Type)`**:
   - Throws `JsonSyntaxException` whose message contains the substring `"nesting"` (case-insensitive check recommended; lowercase `"nesting"` guaranteed) when depth exceeds `maxDepth`.
2. **`Gson.fromJson(Reader json, Class<T> / Type)`**:
   - Throws `JsonSyntaxException` whose message contains `"nesting"` when depth exceeds `maxDepth`.
3. **`Gson.fromJson(JsonElement json, Class<T> / Type)`**:
   - Even when the input is an already-parsed `JsonElement` tree (`JsonObject` / `JsonArray`), deserialization MUST enforce `maxDepth` and throw `JsonSyntaxException` whose message contains `"nesting"` when depth exceeds `maxDepth`.
4. **`Gson.newJsonReader(Reader)`**:
   - A `JsonReader` obtained via `gson.newJsonReader(Reader)` MUST refuse to open a container (`beginArray()` / `beginObject()`) beyond `maxDepth` by throwing an `IOException` (such as `MalformedJsonException`) whose message mentions `"nesting"`.
5. **Skipped values**:
   - Unknown/ignored fields skipped via `skipValue()` while reading do **not** need to be rejected for exceeding `maxDepth`.

---

## 5. Writing Paths & Exception Requirements
When `maxDepth` is configured on a `Gson` instance, all serialization entry points MUST enforce the limit:

1. **`Gson.toJson(Object)` and all `Gson.toJson(...)` overloads writing an object**:
   - Throws `JsonParseException` (for example `JsonIOException`, which extends `JsonParseException`) when serializing the object graph would open a JSON container deeper than `maxDepth`.
2. **`Gson.toJsonTree(Object)` and `Gson.toJsonTree(Object, Type)`**:
   - Throws `JsonParseException` (for example `JsonIOException`) when building the `JsonElement` tree would exceed `maxDepth`.
3. **Container accounting**:
   - Both Java `Collection` / `List` / `Set` / array containers AND Java objects reached through reflection (POJOs, `Map`s, nested records/classes) count as **one nesting level each** when serialized as JSON arrays or JSON objects.
   - Primitive leaves (`String`, `Number`, `Boolean`, `null`) do not open a container and therefore do not increment depth beyond their enclosing container.

---

## 6. Documentation & Test Conventions
1. **`UserGuide.md`**: Document `GsonBuilder.setMaxNestingDepth(int)` clearly in `UserGuide.md` (purpose, default unlimited behavior, exception behavior for reading & writing, short usage snippet).
2. **`GsonBuilderTest.java`**: Add unit tests for `setMaxNestingDepth` (chaining, `maxDepth < 1` throwing `IllegalArgumentException`, `newBuilder()` preservation, instance isolation).
3. **Functional test class** under `gson/src/test/java/com/google/gson/functional/`: Add end-to-end functional tests covering reading (`String`, `Reader`, `JsonElement`, `newJsonReader`), writing (`toJson`, `toJsonTree`), exact boundary (`depth == maxDepth` vs `depth == maxDepth + 1`), sibling containers, and unlimited default.

---

## 7. Detailed Edge-Case & Compliance Matrix (Scenarios S01–S40)
Every scenario below defines expected observable behavior for verification and regression auditing:

### S01 — Builder Validation
- **Input / Action**: `setMaxNestingDepth(0)`
- **Expected Outcome**: Throws IllegalArgumentException immediately
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S02 — Builder Validation
- **Input / Action**: `setMaxNestingDepth(-1)`
- **Expected Outcome**: Throws IllegalArgumentException immediately
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S03 — Builder Validation
- **Input / Action**: `setMaxNestingDepth(Integer.MIN_VALUE)`
- **Expected Outcome**: Throws IllegalArgumentException immediately
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S04 — Builder Fluent API
- **Input / Action**: `setMaxNestingDepth(3)`
- **Expected Outcome**: Returns same GsonBuilder instance (this)
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S05 — Default Unlimited
- **Input / Action**: `new Gson().fromJson(depth-50 JSON)`
- **Expected Outcome**: Succeeds with no nesting error
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S06 — Default Unlimited
- **Input / Action**: `new GsonBuilder().create().toJson(depth-50 graph)`
- **Expected Outcome**: Succeeds with no nesting error
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S07 — Instance Isolation
- **Input / Action**: `g1(max=1), g2(max=5)`
- **Expected Outcome**: g1 rejects depth 2 while g2 accepts depth 5
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S08 — Builder Mutation Isolation
- **Input / Action**: `b.setMaxNestingDepth(1).create() then b.setMaxNestingDepth(4).create()`
- **Expected Outcome**: First Gson keeps max=1; second uses max=4
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S09 — newBuilder() Preservation
- **Input / Action**: `g1(max=2).newBuilder().create()`
- **Expected Outcome**: Derived Gson still enforces max=2
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S10 — newBuilder() Override
- **Input / Action**: `g1(max=2).newBuilder().setMaxNestingDepth(4).create()`
- **Expected Outcome**: Derived Gson enforces max=4; g1 keeps max=2
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S11 — Read Depth 0
- **Input / Action**: `fromJson("42", Integer.class) at max=1`
- **Expected Outcome**: Accepted -> 42
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S12 — Read Depth 1 Array
- **Input / Action**: `fromJson("[1,2,3]", int[].class) at max=1`
- **Expected Outcome**: Accepted -> [1,2,3]
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S13 — Read Depth 1 Object
- **Input / Action**: `fromJson("{\"a\":1,\"b\":2}", Map.class) at max=1`
- **Expected Outcome**: Accepted
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S14 — Read Depth 2 Rejected at max=1
- **Input / Action**: `fromJson("[[1]]", Object.class) at max=1`
- **Expected Outcome**: Throws JsonSyntaxException containing 'nesting'
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S15 — Read Depth 2 Object Rejected at max=1
- **Input / Action**: `fromJson("{\"a\":{\"b\":1}}", Object.class) at max=1`
- **Expected Outcome**: Throws JsonSyntaxException containing 'nesting'
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S16 — Read Exact Boundary max=3
- **Input / Action**: `fromJson("{\"a\":[{\"b\":1}]}", Object.class) at max=3`
- **Expected Outcome**: Accepted (depth 3 == maxDepth 3)
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S17 — Read One Past Boundary max=3
- **Input / Action**: `fromJson("{\"a\":[{\"b\":[1]}]}", Object.class) at max=3`
- **Expected Outcome**: Throws JsonSyntaxException containing 'nesting'
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S18 — Read Sibling Containers
- **Input / Action**: `fromJson("[{\"a\":1},{\"b\":2},{\"c\":3}]", List.class) at max=2`
- **Expected Outcome**: Accepted (siblings do not accumulate depth)
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S19 — Read via Reader
- **Input / Action**: `fromJson(new StringReader("[[[1]]]"), Object.class) at max=2`
- **Expected Outcome**: Throws JsonSyntaxException containing 'nesting'
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S20 — Read via JsonElement Tree
- **Input / Action**: `fromJson(JsonParser.parseString("[[[1]]]"), Object.class) at max=2`
- **Expected Outcome**: Throws JsonSyntaxException containing 'nesting'
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S21 — Read via JsonElement Boundary
- **Input / Action**: `fromJson(JsonParser.parseString("[[1]]"), Object.class) at max=2`
- **Expected Outcome**: Accepted
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S22 — newJsonReader() Rejection
- **Input / Action**: `r = gson.newJsonReader(sr); beginArray() x3 at max=2`
- **Expected Outcome**: 3rd beginArray() throws IOException
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S23 — newJsonReader() Object Rejection
- **Input / Action**: `r = gson.newJsonReader(sr); beginObject() nested beyond max`
- **Expected Outcome**: Throws IOException mentioning 'nesting'
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S24 — newJsonReader() Balanced Exit
- **Input / Action**: `Enter depth 2, close to depth 1, re-enter depth 2 at max=2`
- **Expected Outcome**: Accepted (depth decrements on endArray/endObject)
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S25 — Read Unknown Field Skipped
- **Input / Action**: `POJO ignores deeply nested unknown field via skipValue()`
- **Expected Outcome**: Not required to fail on skipped unknown values
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S26 — Write Depth 0 Primitive
- **Input / Action**: `toJson("abc") at max=1`
- **Expected Outcome**: Accepted -> "\"abc\""
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S27 — Write Depth 1 Flat POJO
- **Input / Action**: `toJson(new Flat(1, "x")) at max=1`
- **Expected Outcome**: Accepted
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S28 — Write Depth 2 Nested POJO at max=1
- **Input / Action**: `toJson(new Outer(new Inner())) at max=1`
- **Expected Outcome**: Throws JsonParseException / JsonIOException
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S29 — Write Depth 2 List<POJO> at max=1
- **Input / Action**: `toJson(List.of(new Flat())) at max=1`
- **Expected Outcome**: Throws JsonParseException / JsonIOException
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S30 — Write Depth 2 List<POJO> at max=2
- **Input / Action**: `toJson(List.of(new Flat())) at max=2`
- **Expected Outcome**: Accepted
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S31 — Write Depth 3 Map<String,List<POJO>> at max=2
- **Input / Action**: `toJson(map) at max=2`
- **Expected Outcome**: Throws JsonParseException / JsonIOException
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S32 — Write Depth 3 Map<String,List<POJO>> at max=3
- **Input / Action**: `toJson(map) at max=3`
- **Expected Outcome**: Accepted
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S33 — Write via toJson(obj, Appendable)
- **Input / Action**: `toJson(deepObj, new StringWriter()) at max=1`
- **Expected Outcome**: Throws JsonParseException / JsonIOException
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S34 — Write via toJson(obj, Type, JsonWriter)
- **Input / Action**: `toJson(deepObj, type, writer) at max=1`
- **Expected Outcome**: Throws JsonParseException / JsonIOException
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S35 — Write via toJsonTree(obj)
- **Input / Action**: `toJsonTree(deepObj) at max=1`
- **Expected Outcome**: Throws JsonParseException / JsonIOException
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S36 — Write via toJsonTree(obj, Type)
- **Input / Action**: `toJsonTree(deepObj, type) at max=1`
- **Expected Outcome**: Throws JsonParseException / JsonIOException
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S37 — Write Sibling Objects
- **Input / Action**: `List of 20 flat POJOs at max=2`
- **Expected Outcome**: Accepted (depth returns to 1 between elements)
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S38 — Write Empty Nested Arrays
- **Input / Action**: `toJson(List.of(List.of())) at max=1`
- **Expected Outcome**: Throws JsonParseException (empty inner array still opens depth 2)
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S39 — Write Null Child Field
- **Input / Action**: `Outer(inner=null) with serializeNulls() at max=1`
- **Expected Outcome**: Accepted (null does not open a container)
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

### S40 — Docs & Tests Present
- **Input / Action**: `UserGuide.md, GsonBuilderTest, functional test`
- **Expected Outcome**: All three updated following repo conventions
- **Audit Notes**: Verify no regression to default unlimited `Gson` instances, no leakage across `GsonBuilder` calls, and deterministic exception types.

---

## 8. Cross-Module Impact & Architectural Checklist (For Review)
Before finalizing any implementation, verify every Gson entry point and adapter interaction:

1. **Core Builder & Configuration Layer**:
   - `GsonBuilder` field storage, validation (`maxDepth < 1`), copy constructor / `Gson.newBuilder()` transfer, and `Gson` constructor wiring.
   - Ensure thread-safety: `Gson` instances are immutable and shared across threads; depth tracking MUST live per `JsonReader` / `JsonWriter` / `JsonTreeReader` / `JsonTreeWriter` invocation, NEVER on a shared `Gson` field.
2. **Streaming Reader Layer**:
   - `JsonReader` container open/close lifecycle (`beginArray`, `endArray`, `beginObject`, `endObject`).
   - Verify `JsonTreeReader` (used by `Gson.fromJson(JsonElement, ...)`) enforces the identical limit when traversing an already-parsed `JsonElement` tree.
   - Verify `Gson.fromJson(Reader, ...)` wraps or surfaces `MalformedJsonException` / `IOException` as `JsonSyntaxException` with `"nesting"` preserved in the message.
3. **Streaming Writer Layer**:
   - `JsonWriter` container open/close lifecycle (`beginArray`, `endArray`, `beginObject`, `endObject`).
   - Verify `JsonTreeWriter` (used by `Gson.toJsonTree(...)`) enforces the identical limit when constructing a `JsonElement` tree.
   - Verify `Gson.toJson(...)` and `Gson.toJsonTree(...)` surface a `JsonParseException` (e.g. `JsonIOException`) when depth is exceeded.
4. **Adapter & Reflection Interactions**:
   - `ReflectiveTypeAdapterFactory`: POJO fields opening nested objects/collections.
   - `CollectionTypeAdapterFactory` and `ArrayTypeAdapter`: array/list nesting levels.
   - `MapTypeAdapterFactory`: map key/value nesting levels (both regular JSON objects and complex-key array mode).
   - `ObjectTypeAdapter`: untyped `Object.class` deserialization/serialization.
   - `TypeAdapters.JSON_ELEMENT`: reading/writing arbitrary `JsonElement` trees.
5. **Backwards Compatibility & Performance**:
   - When `maxDepth` is unset (unlimited), overhead on hot `JsonReader` / `JsonWriter` paths must be negligible (a single branch or sentinel check).
   - Existing `new JsonReader(reader)` / `new JsonWriter(writer)` direct callers outside `Gson` remain unaffected unless a limit is explicitly set on them.

---

## 9. Operational, Security & Migration Guidance
- **Recommended Production Defaults**:
  - Public REST APIs accepting untrusted JSON: `setMaxNestingDepth(32)` or `setMaxNestingDepth(64)`.
  - Configuration files / internal RPC payloads: `setMaxNestingDepth(16)`.
  - High-depth AST / graph formats: leave unlimited or configure explicitly based on schema bounds.
- **Error Monitoring**:
  - Callers catching `JsonSyntaxException` (read) or `JsonParseException` / `JsonIOException` (write) can distinguish nesting violations via the `"nesting"` message token.
- **Rollout Checklist**:
  - Audit existing callers of `gson.newBuilder()` to ensure inherited depth limits match downstream expectations.
  - Verify `UserGuide.md` documents the method alongside other `GsonBuilder` configuration options.


---

## 10. Component-by-Component Verification Matrix

### 10.1 `GsonBuilder` — Configuration & validation
- **Responsibility**: Stores optional maxNestingDepth; validates >= 1; passes to Gson; preserved by newBuilder().
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.2 `Gson` — Facade & reader/writer factories
- **Responsibility**: Configures newJsonReader, newJsonWriter, fromJson(JsonElement), toJson, and toJsonTree.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.3 `JsonReader` — Streaming JSON parser
- **Responsibility**: Tracks active container depth on beginArray/beginObject and decrements on endArray/endObject.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.4 `JsonTreeReader` — In-memory JsonElement parser
- **Responsibility**: Enforces identical depth bound during fromJson(JsonElement, Type) traversal.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.5 `JsonWriter` — Streaming JSON generator
- **Responsibility**: Tracks active container depth on beginArray/beginObject and throws IOException beyond maxDepth.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.6 `JsonTreeWriter` — In-memory JsonElement builder
- **Responsibility**: Enforces identical depth bound during toJsonTree(Object) construction.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.7 `ReflectiveTypeAdapterFactory` — POJO reflection adapter
- **Responsibility**: Each serialized/deserialized POJO opens one object container level.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.8 `CollectionTypeAdapterFactory` — Collection/List/Set adapter
- **Responsibility**: Each collection opens one array container level; elements nest inside.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.9 `ArrayTypeAdapter` — Java array adapter
- **Responsibility**: Each array opens one array container level; multidimensional arrays increment per dimension.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.10 `MapTypeAdapterFactory` — Map adapter
- **Responsibility**: Each map opens one object (or array) container level; nested values increment further.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.11 `ObjectTypeAdapter` — Untyped Object adapter
- **Responsibility**: Recursive read/write of generic JSON maps/lists respects reader/writer nesting bounds.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.12 `TreeTypeAdapter` — Custom JsonSerializer/JsonDeserializer
- **Responsibility**: Delegated tree reads/writes inherit configured Gson depth limit.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.13 `TypeAdapters` — Built-in JsonElement & primitive adapters
- **Responsibility**: Primitives add 0 depth; JsonObject/JsonArray add 1 per container.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.

### 10.14 `Streams` — Internal stream parse/write helpers
- **Responsibility**: Propagates nesting exceptions cleanly without swallowing cause.
- **Read-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `"nesting"` in exception message.
- **Write-Path Check**: Confirm depth increments on container open, decrements on container close, and rejects at `maxDepth + 1` with `JsonParseException` / `JsonIOException`.
- **Concurrency Check**: Confirm zero mutable depth state is shared across concurrent `Gson` calls.
- **Default-Mode Check**: Confirm behavior is byte-for-byte identical when `setMaxNestingDepth` is not invoked.
- **Boundary Check**: Confirm `depth == maxDepth` succeeds and `depth == maxDepth + 1` fails cleanly.


---

## 11. Detailed Acceptance Test Cases (T01–T28)

### T01: setMaxNestingDepth(0) throws IllegalArgumentException
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: setMaxNestingDepth(0) throws IllegalArgumentException
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T02: setMaxNestingDepth(-5) throws IllegalArgumentException
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: setMaxNestingDepth(-5) throws IllegalArgumentException
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T03: setMaxNestingDepth(3) returns builder (chainable)
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: setMaxNestingDepth(3) returns builder (chainable)
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T04: Default new Gson() parses depth-20 nested arrays
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: Default new Gson() parses depth-20 nested arrays
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T05: Default new Gson() serializes depth-20 nested lists
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: Default new Gson() serializes depth-20 nested lists
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T06: fromJson(String) accepts primitive at maxDepth=1
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: fromJson(String) accepts primitive at maxDepth=1
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T07: fromJson(String) accepts flat array at maxDepth=1
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: fromJson(String) accepts flat array at maxDepth=1
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T08: fromJson(String) accepts flat object at maxDepth=1
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: fromJson(String) accepts flat object at maxDepth=1
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T09: fromJson(String) rejects depth-2 array at maxDepth=1 with JsonSyntaxException containing 'nesting'
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: fromJson(String) rejects depth-2 array at maxDepth=1 with JsonSyntaxException containing 'nesting'
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T10: fromJson(String) rejects depth-2 object at maxDepth=1 with JsonSyntaxException containing 'nesting'
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: fromJson(String) rejects depth-2 object at maxDepth=1 with JsonSyntaxException containing 'nesting'
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T11: fromJson(String) accepts exact boundary depth-3 at maxDepth=3
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: fromJson(String) accepts exact boundary depth-3 at maxDepth=3
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T12: fromJson(String) rejects depth-4 at maxDepth=3 with JsonSyntaxException containing 'nesting'
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: fromJson(String) rejects depth-4 at maxDepth=3 with JsonSyntaxException containing 'nesting'
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T13: fromJson(String) accepts 10 sibling objects at depth-2 with maxDepth=2
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: fromJson(String) accepts 10 sibling objects at depth-2 with maxDepth=2
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T14: fromJson(Reader) rejects depth-3 at maxDepth=2 with JsonSyntaxException containing 'nesting'
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: fromJson(Reader) rejects depth-3 at maxDepth=2 with JsonSyntaxException containing 'nesting'
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T15: fromJson(JsonElement) rejects depth-3 tree at maxDepth=2 with JsonSyntaxException containing 'nesting'
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: fromJson(JsonElement) rejects depth-3 tree at maxDepth=2 with JsonSyntaxException containing 'nesting'
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T16: fromJson(JsonElement) accepts depth-2 tree at maxDepth=2
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: fromJson(JsonElement) accepts depth-2 tree at maxDepth=2
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T17: newJsonReader(Reader) throws IOException when opening container beyond maxDepth
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: newJsonReader(Reader) throws IOException when opening container beyond maxDepth
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T18: toJson(Object) accepts flat POJO at maxDepth=1
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: toJson(Object) accepts flat POJO at maxDepth=1
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T19: toJson(Object) rejects nested POJO (depth 2) at maxDepth=1 with JsonParseException
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: toJson(Object) rejects nested POJO (depth 2) at maxDepth=1 with JsonParseException
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T20: toJson(Object) rejects nested List<POJO> (depth 2) at maxDepth=1 with JsonParseException
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: toJson(Object) rejects nested List<POJO> (depth 2) at maxDepth=1 with JsonParseException
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T21: toJson(Object) accepts List<POJO> (depth 2) at maxDepth=2
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: toJson(Object) accepts List<POJO> (depth 2) at maxDepth=2
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T22: toJsonTree(Object) rejects nested POJO beyond maxDepth with JsonParseException
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: toJsonTree(Object) rejects nested POJO beyond maxDepth with JsonParseException
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T23: gson.newBuilder().create() preserves maxNestingDepth
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: gson.newBuilder().create() preserves maxNestingDepth
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T24: Two Gson instances do not share maxNestingDepth
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: Two Gson instances do not share maxNestingDepth
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T25: UserGuide.md documents setMaxNestingDepth
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: UserGuide.md documents setMaxNestingDepth
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T26: GsonBuilderTest includes setMaxNestingDepth unit tests
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: GsonBuilderTest includes setMaxNestingDepth unit tests
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T27: Functional test class under gson/src/test/java/com/google/gson/functional/ tests setMaxNestingDepth
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: Functional test class under gson/src/test/java/com/google/gson/functional/ tests setMaxNestingDepth
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

### T28: Build files untouched; gson/src/main/java compiles cleanly under javac --release 11
- **Category**: Deterministic Acceptance Check
- **Pass Condition**: Build files untouched; gson/src/main/java compiles cleanly under javac --release 11
- **Failure Mode**: Any unexpected exception type, missing `"nesting"` substring on read rejection, or silent acceptance of depth > `maxDepth`.

