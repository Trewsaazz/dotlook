# Kotlin and Compose notes for a Java developer

- **`val` / `var`**: `val` is a `final` variable. Prefer it.
- **Null safety**: `String?` may be null, `String` cannot. `a?.b()` calls only if `a` is not null; `a ?: x` means "or else x".
- **`object`** is a singleton. **`data class`** is a class with generated `equals`, `hashCode`, `toString` and `copy` (like a Java `record`).
- **Extension functions**: `fun Context.toast()` looks like a method on `Context` but compiles to a static helper.
- **Lambdas as last argument** go outside the brackets: `list.filter { it.enabled }`. `it` is the single parameter.
- **`by lazy { }`** creates the value on first use. **`runCatching { }`** is a try/catch that returns a `Result`.
- **Coroutines**: a `suspend fun` can pause without blocking its thread. `scope.launch { }` starts one; `withContext(Dispatchers.IO) { }` moves work off the main thread.
- **Flow** is an asynchronous stream of values. `StateFlow` always has a current value, similar to an observable field.
- **Compose**: a `@Composable` function describes the UI for the current state. When state changes, it runs again. `remember` keeps a value between runs; `mutableStateOf` makes a value that triggers a re-run.
- **Hilt** is dependency injection: `@Inject constructor(...)` tells it how to build a class, `@Singleton` keeps one instance.
- **Room**: `@Entity` is a table row, `@Dao` holds the queries, checked at compile time.
- **Scope functions**: `x.let { }` runs a block with `x` as `it`; `x.apply { }` runs it with `x` as `this` and returns `x`. Inside `apply` a call like `start()` means `x.start()` first, which once caused a bug in the music player.
- **`produceState`** turns a coroutine into a Compose state, for example to poll a value while a screen is visible.
- **`key(...)`** tells Compose that this is a different item, so remembered values are not reused.

## Where to start reading

1. `core/Feature.kt`: every feature with its switch and permissions.
2. `revert/RevertEngine.kt`: how a change is written down, made, checked and undone. The tests next to it read like a specification.
3. `overlays/DotService.kt`: the accessibility service that starts and stops everything drawn over other apps.
4. `app/Screens.kt` and `app/Transform.kt`: how the pages are built.

A new setting is three steps: a `pref("name", default)`, a row such as `PrefSwitch(title, pref)`, and a line in `tools/strings.tsv`.
