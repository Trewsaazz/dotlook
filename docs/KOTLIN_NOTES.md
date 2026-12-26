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
