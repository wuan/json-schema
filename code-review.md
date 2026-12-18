# Code Review: json-schema

Date: 2026-12-18
Scope: all main sources (~1,800 lines), build/CI config, tests.
Method: full read-through plus runtime verification of top findings (temporary tests, since removed; existing suite passes).

Findings ordered by priority. "Verified" = reproduced at runtime.

## Critical — silent wrong output

### 1. Schemas depend on call history (shared caches corrupt later calls)
`BasicPropertyBuilder.knownDescriptors` (BasicPropertyBuilder.kt:36) persists across `generateSchema` calls on the same `SchemaGenerator`, but descriptors are built relative to the first caller's `nestedTypes` context. `ReferencedPropertyMapper.knownRootElements` and `UnwrappedPropertyMapper.unwrappedProperties`/`unwrappedPropertyDescriptors` similarly cache subtrees across calls, keyed only by type/name and ignoring `SchemaContext`.
Verified: generating schema for `A` then `B` (where `A { B b }`, `B { A a; String x }`) yields `B = {"a":{"type":"object"}}` — nested properties silently dropped — vs. the correct `{"a":{"type":"object","properties":{"b":{"$ref":"#"}}}}` from a fresh generator. Under concurrency the outcome is first-writer-wins, i.e. nondeterministic.
Fix: scope caches to a single `from()` call, or key them by full context.

### 2. Long defaults are silently truncated to 32 bits
`IntegerJsonPropertyMapper.kt:14` casts to `ObjectContext<Int>` and builds `IntNode`, while `PropertyTypeMapper` maps `Long`/`BigInteger` → INTEGER.
Verified: default `9999999999L` → `"default":1410065407`. No error — just wrong schema. Worse than a crash.

### 3. Maps generate garbage schemas
`PropertyTypeMapper` has no `Map` handling, so a `Map<String,String>` property is treated as an object and its "properties" become `java.util.Map`'s own methods.
Verified: a `getMap()` getter produced `properties: {empty, entrySet, hashCode, keySet, size, values}`. Should be `{"type":"object","additionalProperties":{...}}`. Related: a raw (non-parameterized) `List` field yields `{"type":"object","properties":{}}` because `GenericClass.isIterable` only checks `isArray` (GenericClass.kt:22) — verified.

## High — crashes on reasonable input

### 4. defaultValue/allowedValues crash for common mapped types
- UUID/Instant → STRING, but `StringJsonPropertyMapper.kt:20` does `value as String` — verified `ClassCastException`.
- BigDecimal → NUMBER, but `NumberJsonPropertyMapper.createNode` only handles Float/Double — verified `IllegalStateException`.

### 5. Cyclic meta-annotations cause infinite loop → OOM
`AnnotationCollector.collect` (AnnotationCollector.kt:14) traverses meta-annotations with no visited set. Cyclic `@A`↔`@B` meta-annotations are legal Java (javac accepts them).
Verified: `OutOfMemoryError: Java heap space` inside `AnnotationCollector.collect`.

### 6. Polymorphic types crash when a default value propagates
`BasicPropertyBuilder.createPolymorphicProperty` installs a valueAccessor that throws `IllegalStateException("should not happen!")`; `ObjectContext.createInner` invokes it for any non-null default.
Verified: `generateSchema(PolyHolder, instance)` → crash. Additionally, `PolymorphicObjectMapper.augmentSchema` calls `.apply` on `subtypeSchema.get("properties")`, which is null for `$ref`/primitive subtypes → NPE risk.

## Medium

### 7. MethodCollector includes private methods
No visibility filter. Verified: private `secret()` appears in the schema, and value access throws `IllegalAccessException` when a defaultValue is present. Also `getPropertyName` (MethodCollector.kt:44) throws `StringIndexOutOfBoundsException` for methods named exactly `get`/`is` — verified.

### 8. Generics gaps
`GenericType.of` throws on `WildcardType` (verified with `List<out Number>`); unresolved type variables silently degrade to empty object schemas (verified: `T value` → `{"type":"object","properties":{}}`); `GenericParameterizedType.containedType` throws for >1 type argument; `GenericClass.containedType` throws `IllegalAccessError` — an `Error`, wrong exception type.

### 9. CodeQL workflow is misconfigured
`.github/workflows/codeql-analysis.yml` uses `languages: ['kotlin']`, which is not a valid CodeQL identifier (Kotlin analysis requires `java-kotlin`); the job fails at init. The Sonar step in `ci.yml` also runs on fork PRs where `SONAR_TOKEN` is unavailable.

### 10. Duplicate property names silently collapse
Combining `FieldCollector` + `MethodCollector` produces two children named `foo`; `ObjectNode.set` makes it last-wins with no warning (verified), and `required` arrays can contain duplicates.

## Low — code quality

- `SchemaGenerator.kt:59`: dead statement — `PropertyBuilderWrapper(propertyBuilder)` result discarded.
- `GenericTypeAbstract.hashCode()`: `Objects.hash(type, type)` — duplicated argument, ignores `rawType`.
- `Method.overridesObject` (MethodCollector.kt:95): never reaches `Object` for interface methods (superclass is null) — this is why `hashCode` leaked into the Map schema; also an O(n²) hierarchy scan.
- `UnwrappedPropertyMapper.kt:16`: duplicate updaters for the same annotation silently dropped (`mapValues { it.value.first() }`).
- Version defined twice: `gradle.properties` (0.1.1-SNAPSHOT, dead) vs `build.gradle.kts` (0.1.13-SNAPSHOT).
- README example is broken: `FieldCollector()` defaults to `includePrivateFields=false`, so the package-private fields in the example would yield an empty schema.
- No `$schema` declared; uses draft-04 `id` — consumers expecting draft 2019-09+ (`$id`) won't resolve refs.
- Test coverage gaps: no tests for Maps, raw types, wildcards, Long/BigDecimal/UUID defaults, private methods, cyclic annotations, generator reuse across calls, or concurrency.

## Suggested order of attack

1 → 2/3 (silent wrong output), then 4–6 (crashes), then 7–10.

---

## Remediation status (2026-12-18)

All findings 1–10 plus most low-priority items are fixed. Full suite: 128 tests, 0 failures
(110 pre-existing + 18 new regression tests in `RegressionTest.kt`). `./gradlew build` green.

| # | Finding | Status | Fix |
|---|---------|--------|-----|
| 1 | Call-history-dependent schemas | Fixed | Removed context-dependent cross-call caches (`BasicPropertyBuilder.knownDescriptors`, `UnwrappedPropertyMapper.unwrappedPropertyDescriptors`); added a correct cache at `PropertyBuilderWrapper` keyed by (root type, property checker); `ReferencedPropertyMapper` cache re-keyed from name-String to `GenericType` |
| 2 | Long truncation | Fixed | `IntegerJsonPropertyMapper` dispatches on `Number` (Int/Long/Short/Byte/BigInteger → matching Jackson node) |
| 3 | Map garbage schemas, raw List | Fixed | New `PropertyType.MAP` + `MapJsonPropertyMapper` (`additionalProperties`); `GenericClass.isIterable` includes `Iterable`; raw collections/maps resolve contained type to `Any` |
| 4 | UUID/BigDecimal default crashes | Fixed | `StringJsonPropertyMapper` uses `toString()`; `NumberJsonPropertyMapper` handles all common `Number` subtypes incl. BigDecimal |
| 5 | Cyclic meta-annotation OOM | Fixed | `AnnotationCollector` visited set; null-safe package check |
| 6 | Polymorphic default crash, augmentSchema NPE | Fixed | Subtype valueAccessor returns the instance when it matches the subtype; null-safe `properties` lookup |
| 7 | Private methods, `get`/`is` crash | Fixed | Private-method filter; length guards in `getPropertyName`; `canAccess`-guarded invocation; `overridesObject` simplified (also fixes interface method leak) |
| 8 | Generics gaps | Fixed | `GenericType.of` handles `WildcardType` (upper bound) and `TypeVariable` (bound); `IllegalAccessError` → `IllegalStateException`; map value type via `containedType` |
| 9 | CodeQL workflow | Fixed | `languages: ['kotlin']` → `['java-kotlin']` (verify on next CI run) |
| 10 | Duplicate property names | Fixed | Dedup in `createChildProperties` (keep last, matching previous effective behavior) |
| low | Dead code, hashCode, version dup, README, `qualifiedName!!` | Fixed | Removed stray statement; `Objects.hash(rawType, type)`; dropped dead `gradle.properties` version; README example uses public fields; null-safe `qualifiedName` |
| low | Sonar on fork PRs, `$schema`/draft-04, `isAccessible` deprecation, duplicate unwrapper drop | Open | Not addressed |

Notes:
- Two pre-existing tests encoded the old buggy behavior and were updated: `GenericClassTest.shouldThrowWithoutContainedType` (expected `IllegalAccessError`) and `BasicPropertyBuilderTest.returnsIdentialTypeDescriptorsForSameType` (asserted cross-call descriptor identity, which was the bug). `UnwrappedPropertyMapperTest.cachesIntermediateProperties` was vacuous (compared an object with itself) and now asserts structural equivalence.
- The documented caching performance feature (README benchmarks) is preserved via the new `PropertyBuilderWrapper` cache; the removed caches were incorrect (context-dependent), not just slow.
- Known remaining limitation: raw (non-parameterized) collections/maps resolve their element/value type to `Any`, which renders as `{"type":"object","properties":{}}` rather than an unconstrained schema.
