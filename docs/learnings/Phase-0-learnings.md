# Phase 0 learnings: foundations

**Status:** complete (2026-12-25)

**[F]** is fresher-level material. **[S]** is what a 5-year engineer should add.

**How to revise:** answer the [questions](#questions) first, without looking. Read a
section only if you miss its question. Start with these, which needed a correction the
first time:

- [ ] Exit code 137 vs `OutOfMemoryError` ([section 7](#7-container-memory-and-shutdown))
- [ ] What liveness and readiness really ask ([section 5](#5-health-checks-liveness-and-readiness))
- [ ] Why `localhost` differs per container ([section 8](#8-container-networking-and-ports))
- [ ] Why a cached Docker layer is sometimes not reused ([section 6](#6-docker-images-and-layer-caching))

## The project in one line

PostgreSQL is the source of truth. Solr is a rebuildable copy, optimised for search.

## 1. JVM, JRE and JDK

- **[F]** The JVM runs bytecode. JRE = JVM + standard libraries. JDK = JRE + tools such as `javac`.
- **In our code:** `backend/Dockerfile` builds with a JDK image and runs on `eclipse-temurin:21-jre`,
  because a running app does not need a compiler.
- **[S]** The JVM interprets bytecode first, then the JIT compiles hot methods to machine code. New
  instances are therefore slow at first, so teams may warm them up before sending full traffic.

## 2. Maven

File: `backend/pom.xml`

- **[F] Lifecycle:** `compile → test → package → verify → install → deploy`. Running one phase runs
  all those before it.
- **[F] Scopes:** `compile` is the default. `runtime` is not needed to compile (our PostgreSQL
  driver). `test` never ships.
- **Parent:** `spring-boot-starter-parent` supplies tested versions, so most dependencies need no
  `<version>`.
- **Executable jar:** the Spring Boot plugin packs our code, the libraries and Tomcat into one file,
  so `java -jar app.jar` is enough.
- **[S] Version conflicts:** Maven picks the version **nearest** in the dependency tree, not the
  newest. This can cause `NoSuchMethodError` at runtime. Diagnose it with `mvn dependency:tree`.

## 3. How Spring Boot starts

File: `SearchSphereApplication.java`

`@SpringBootApplication` combines three annotations:

1. `@SpringBootConfiguration`: this class can define beans (objects that Spring creates and manages).
2. `@ComponentScan`: finds `@RestController`, `@Service` and so on in the main class's package
   **and the packages below it**.
3. `@EnableAutoConfiguration`: configures things based on what is on the classpath.

**[S] Auto-configuration** is a set of conditional classes. `@ConditionalOnClass` means "only if this
library is present". `@ConditionalOnMissingBean` means "only if you have not defined your own". Run
with `--debug` to see each decision.

### A class outside the scanned package

```text
com.searchsphere            ← main class, scanning starts here
├── com.searchsphere.product   found
com.payments                   never scanned
```

| Missing class | Who needs it? | What happens |
|---|---|---|
| `@Service` | A controller's constructor | App fails at startup: "required a bean of type ... that could not be found" |
| `@RestController` | Only outside HTTP requests | App starts normally, and the URL returns 404 |

**Fix:** move the class under `com.searchsphere`, or set `scanBasePackages`.

**[S] Failing fast:** a startup failure is better than a silent 404, because the broken version never
receives traffic. This is one reason to prefer constructor injection. A silent 404 has to be caught
by a test that calls the URL.

## 4. What happens on `GET /api/health`

```text
Tomcat thread → DispatcherServlet → HandlerMapping (finds the method)
→ HealthController.health() → HealthResponse record → Jackson → {"status":"UP"}
```

- **[F]** `@RestController` = `@Controller` + `@ResponseBody`: the return value becomes the response
  body, not a page name.
- **[S]** Controllers are **singletons** shared by all request threads (Tomcat's default maximum is
  200). Keep them free of mutable fields: a `private int count` would be a race condition.

## 5. Health checks: liveness and readiness

Both ask about **our app**, not about the database.

| Check | Question to the app | If it fails |
|---|---|---|
| Liveness | Are you broken in a way only a restart can fix? | Kubernetes **restarts** it |
| Readiness | Can you handle requests right now? | Kubernetes **stops sending traffic**, but leaves it running |

Picture a shop assistant. Liveness: "are you conscious?" Readiness: "can you serve customers right
now?" If the till is broken, pause the queue; do not replace the assistant.

**In our code:** `/api/health` never touches the database, so it behaves like a liveness check.
`/actuator/health` includes the database, so it must not be used for liveness.

**[S] Classic trap:** if liveness checks the database, a database outage restarts every healthy copy
of the app, again and again. A short database problem becomes a longer outage of everything.

**[S] Optional dependencies:** if Solr is down, browsing and editing products still work, and only
search fails. Readiness should therefore pass. `ApiExceptionHandler` returns a 503 for the search
request only. This is **graceful degradation**.

> Liveness never checks dependencies. Readiness fails only if this copy cannot do useful work without
> the dependency. For an optional one, keep serving and degrade that feature.

**[S] Trade-off:** if readiness checks a dependency shared by all copies, they all become unready
together and users get a generic 503. Many teams leave shared dependencies out and return clear
errors from the app instead.

## 6. Docker images and layer caching

File: `backend/Dockerfile`

**[F]** An image is a read-only template, and a container is a running instance of it. Containers
share the host's kernel, so they are lighter than virtual machines but less isolated.

| Our choice | Why |
|---|---|
| Two `FROM` stages | Maven and source code stay out of the final image: smaller, with less to attack |
| `COPY pom.xml` before `COPY src` | A code edit does not download the dependencies again |
| `USER appuser` | An attacker who breaks in does not get root in the container |
| `ENTRYPOINT ["java", ...]` | Java is process 1 and receives the stop signal directly |

### Layer caching

> A change on one line reruns that line and every line after it. Lines before it stay cached.

So put what changes least at the top.

| What changed | Cached | Runs again |
|---|---|---|
| Java code in `src` | `COPY pom.xml`, `go-offline` | `COPY src`, `package` |
| `pom.xml` | Only the lines before it | `COPY pom.xml`, `go-offline`, `COPY src`, `package` |

**Why isn't a cached step always reused?** The old layer is still stored, but it is saved as "this
instruction on top of exactly these previous layers". If an earlier layer changes, the key no longer
matches.

**Why is Docker this strict?** A `RUN` command can read any file already in the image, and Docker does
not analyse what it does:

```dockerfile
COPY prices.txt .
RUN sort prices.txt > sorted.txt
```

If `prices.txt` changes, reusing the cached `RUN` would leave an old, wrong `sorted.txt`. Docker
cannot tell `sort` from a harmless `echo`, so it reruns both. The order of the lines is how you tell
Docker what each command depends on.

**What it helps:** faster builds, and fewer builds that fail because Maven Central is unavailable. It
does **not** make the running app faster or the image smaller.

**[S]** CI runners often start with an empty cache. Store it somewhere shared, such as a registry,
with BuildKit's `--cache-from` and `--cache-to`.

## 7. Container memory and shutdown

| What ran out | Who notices | What you see |
|---|---|---|
| **Heap** (the JVM's area for objects) | The JVM | `OutOfMemoryError` in the logs |
| **The container's total memory limit** | The Linux kernel | `OOMKilled`, exit code 137, nothing in the logs |

**[S]** The heap is only part of a Java process. Example with a 512 MB limit:

```text
Heap in use                         400 MB   (below its 450 MB maximum)
Metaspace (class information)        80 MB
Thread stacks, buffers, JIT code     60 MB
Total                               540 MB   > 512 MB → the kernel sends SIGKILL
```

137 = 128 + 9, and signal 9 is `SIGKILL`. It cannot be caught, so Java logs nothing.

**What to check:**

1. Was it a memory kill? `docker inspect <container>` shows `"OOMKilled": true`, and
   `kubectl describe pod` shows `Reason: OOMKilled`. Exit code 137 alone proves only a `SIGKILL`.
2. Is the heap too large for the limit? By default the maximum heap is about 25% of the container's
   memory. When setting `-XX:MaxRAMPercentage`, 70-75% is a common starting point.
3. Is memory growing steadily? That suggests a leak, and raising the limit only delays the crash.

**[S] Shutdown:** `docker stop` sends `SIGTERM`, then `SIGKILL` after 10 seconds by default. With
`ENTRYPOINT java -jar app.jar` (no brackets), a shell may be process 1 and not forward the signal, so
requests in progress are cut off.

## 8. Container networking and ports

File: `compose.yaml`

**[F]** Every container has its own `localhost` and its own ports.

```text
YOUR MAC
  localhost:5432 ──(door made by "ports")──► db container:5432   works

BACKEND CONTAINER
  localhost:5432 ──► nothing is listening here                   refused
  db:5432 ──(Compose network)──────────────► db container:5432   works
```

| Where the app runs | Address | Why |
|---|---|---|
| Directly on the Mac | `localhost:5432` | The port mapping forwards it |
| In the backend container | `db:5432` | Docker's DNS turns the service name into an IP address |

### Reading a port mapping

The order is always `outside:inside`.

```text
"127.0.0.1 : 5433 : 5432"
 address     Mac    container
             port   port
```

- The Mac port is the one Docker reserves on the Mac. Only one program can listen on an address and
  port at a time.
- If the Mac port is taken, change the **middle** number. The last number must match what the program
  in the container listens on.
- Containers do not need `ports` to reach each other. It only opens a door on the Mac.
- `127.0.0.1` keeps the port off the local network. This matters because our API has no
  authentication yet.
- **[S]** Production databases are usually not published. Apps reach them over a private network.
- **[S]** In Kubernetes, containers in the **same Pod** do share `localhost`.

### Data and configuration

- Containers are disposable, so data lives in **volumes** such as `db-data`.
- **[S]** `SPRING_DATASOURCE_URL` overrides `spring.datasource.url`, so the same image runs in every
  environment with different configuration (a 12-factor principle). Production passwords belong in a
  secret manager.

## 9. The first test

File: `SearchSphereApplicationTests.java`

- `@SpringBootTest` starts the whole application context, so it also catches broken wiring.
- `MockMvc` sends requests through Spring MVC without opening a network port.
- **[S]** Full-context tests are slow, so keep many fast unit tests and fewer of these.

## What we would improve

- CI that runs the tests on every push
- A memory limit for the backend container
- Separate liveness and readiness probes (Phase 6)
- Passwords from a secret manager

## 60-second interview answer

> I started with a Spring Boot modular monolith on Java 21. It ships as a multi-stage Docker image: a
> JDK stage builds it, and a smaller JRE stage runs it as a non-root user. Dependencies are cached in
> their own layer, and configuration comes from environment variables, so the same image runs
> anywhere. A context-loading test catches wiring failures early. Next I'd add CI, memory limits, and
> separate liveness and readiness probes.

## Questions

Answer aloud, then open the answer.

<details>
<summary>1. You add a <code>@RestController</code> in package <code>com.payments</code>, and its URL returns 404. Why?</summary>

The main class is in `com.searchsphere`, and component scanning covers only that package and those
below it. The controller is never created, so its URL is never registered.
</details>

<details>
<summary>2. [S] What if it were a <code>@Service</code> that a scanned controller needs?</summary>

The app fails at startup, because Spring cannot supply the controller's constructor argument. That is
better than a silent 404: it fails fast.
</details>

<details>
<summary>3. What gets slower if <code>COPY src</code> comes before <code>COPY pom.xml</code>, and why?</summary>

Every rebuild after a code change. The `src` layer changes, so every line after it runs again,
including the dependency download.
</details>

<details>
<summary>4. You add a dependency to <code>pom.xml</code> but do not touch <code>src</code>. Does <code>COPY src</code> come from the cache?</summary>

No. It comes after the line that changed, so it runs again. All four steps rerun: `COPY pom.xml`,
`go-offline`, `COPY src` and `package`.
</details>

<details>
<summary>5. [S] The Dockerfile order is right, but CI builds are still slow. Why?</summary>

The runner probably starts with an empty Docker cache. Keep the cache in a shared place, such as a
registry.
</details>

<details>
<summary>6. The app works on the Mac, but in Docker it fails with "connection refused: localhost:5432". Why?</summary>

In the backend container, `localhost` is that container itself, and PostgreSQL runs in another one.
Use the service name: `db:5432`.
</details>

<details>
<summary>7. The db mapping becomes <code>127.0.0.1:5433:5432</code>. Which address does the app use on the Mac, and which in the backend container?</summary>

On the Mac `localhost:5433`, and in the backend container still `db:5432`, because containers do not
use the Mac's port.
</details>

<details>
<summary>8. PostgreSQL is already installed on the Mac and uses 5432. Why does <code>5432:5433</code> not fix the conflict?</summary>

Docker still asks for port 5432 on the Mac, which is taken. It also forwards to port 5433 in the
container, where nothing is listening. Use `5433:5432`.
</details>

<details>
<summary>9. [S] The container exits with code 137, but the logs show no <code>OutOfMemoryError</code>. What happened?</summary>

It was killed with `SIGKILL`. The likely cause is the kernel's OOM killer: heap plus metaspace,
threads and buffers exceeded the container's limit. Confirm with `OOMKilled`, then compare the heap
size with the limit and look for a leak.
</details>

<details>
<summary>10. [S] The database is down for 2 minutes. What should liveness and readiness report?</summary>

Liveness passes, because a restart does not repair the database. Readiness can fail, which pauses
traffic until the database returns. If liveness failed too, every copy would restart in a loop and
the outage would last longer.
</details>

<details>
<summary>11. [S] Solr is down, but the database is fine. Should liveness fail? Should readiness?</summary>

Neither. A restart does not repair Solr, and most of the app still works. Return a 503 for search
requests only. If the app did nothing except search, failing readiness would be sensible.
</details>
