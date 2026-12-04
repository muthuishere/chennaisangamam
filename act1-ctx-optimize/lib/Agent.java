//DEPS com.fasterxml.jackson.core:jackson-databind:2.18.2
// Runs the Gson task with one agent and prints what it cost.
// Run from inside act1-ctx-optimize. Uses:
//   ~/data/sangamam/gson   the one clean copy of Gson (pinned commit, history of 1)
//   codebase/baseline, codebase/ctx   fresh copies made from it on every setup (ignored by git)
//   assets/prompt.md       the prompt ({SPEC} and {DIAGRAM} are filled in)
//   assets/spec.md, assets/diagram.png, assets/tools/build.sh
//   assets/settings/<folder>.json   hooks (empty for baseline)

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class Agent {
  static final String PIN = "b3f4ca20087f9066de4c340522ff84e0558e1ad1";   // the one Gson commit

  final String model;
  String task = "";
  String folder = "baseline";

  public Agent(String model) { this.model = model; }
  public Agent task(String task) { this.task = task; return this; }
  public Agent in(String folder) { this.folder = folder; return this; }

  // state shared by the four steps
  Path assets, code, work, settings, store, logs;
  Process agent;
  JsonNode usage;
  int toolCalls;
  double seconds;
  final ObjectMapper json = new ObjectMapper();

  // 1. setup: show the task, copy a fresh Gson here, and for ctx build its code graph
  public void setup() throws Exception {
    assets = Path.of("assets").toAbsolutePath();
    code = Path.of("codebase", folder).toAbsolutePath();                  // codebase/baseline or codebase/ctx
    work = DATA;
    settings = assets.resolve("settings/" + folder + ".json");
    store = folder.equals("ctx") ? DATA.resolve("ctx-store") : DATA.resolve("no-store");
    logs = Files.createDirectories(DATA.resolve("live/" + folder));

    clearScreen();
    say("Task: " + task);
    say("Model: " + model);
    say("");
    if (dry()) { say("[DRY] would copy " + SOURCE + " to " + code + " and run the model."); return; }

    long start = System.currentTimeMillis();
    clean(folder);
    Files.createDirectories(code.getParent());
    sh(DATA, "cp", "-R", SOURCE.toString(), code.toString());
    if (folder.equals("ctx")) buildGraph();
    else if (!Files.exists(store)) Files.createFile(store);   // a file, not a folder: no graph for baseline
    say(String.format("Fresh copy of Gson ready (%.1f s). Starting the agent...", (System.currentTimeMillis() - start) / 1000.0));
    say("");
  }

  // ctx only: build the code graph and switch on output/image compression, in a private home
  void buildGraph() throws Exception {
    Path home = DATA.resolve("ctx-home");
    sh(DATA, "rm", "-rf", store.toString(), home.toString());
    Files.createDirectories(store);
    Files.createDirectories(home.resolve(".claude"));
    Files.createDirectories(home.resolve("xdg"));
    Map<String, String> env = Map.of("HOME", home.toString(), "XDG_CONFIG_HOME", home.resolve("xdg").toString(),
        "CLAUDE_CONFIG_DIR", home.resolve(".claude").toString(), "CTX_OPTIMIZE_STORE", store.toString());
    shEnv(code, env, "ctx-optimize", "up", "--yes");
    shEnv(code, env, "ctx-optimize", "config", "input-compress", "on", "--project");
    shEnv(code, env, "ctx-optimize", "config", "input-compress", "audit", "on", "--project");
  }

  // 2. run: start the agent and show one line per tool call until it finishes
  public void run() throws Exception {
    if (dry()) return;
    String prompt = Files.readString(assets.resolve("prompt.md"))
        .replace("{SPEC}", assets.resolve("spec.md").toString())
        .replace("{DIAGRAM}", assets.resolve("diagram.png").toString());

    ProcessBuilder pb = new ProcessBuilder("claude", "-p", prompt, "--model", model,
        "--setting-sources", "project", "--settings", settings.toString(),
        "--tools", "Bash,Read,Edit,Write,Grep,Glob", "--strict-mcp-config",
        "--dangerously-skip-permissions", "--output-format", "stream-json", "--verbose")
      .directory(code.toFile())
      .redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")))
      .redirectError(logs.resolve("stderr.txt").toFile());
    pb.environment().put("EXP_TOOLS", assets.resolve("tools").toString());
    pb.environment().put("CTX_OPTIMIZE_STORE", store.toString());
    pb.environment().put("CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC", "1");

    long start = System.currentTimeMillis();
    agent = pb.start();
    JsonNode result = null;
    try (BufferedReader in = new BufferedReader(new InputStreamReader(agent.getInputStream()));
         Writer log = Files.newBufferedWriter(logs.resolve("stream.jsonl"))) {
      for (String line; (line = in.readLine()) != null; ) {
        log.write(line + "\n");
        JsonNode event;
        try { event = json.readTree(line); } catch (Exception e) { continue; }

        if (event.path("type").asText().equals("result")) { result = event; break; }
        for (JsonNode block : event.path("message").path("content")) {
          if (block.path("type").asText().equals("tool_use")) say(step(++toolCalls, block));
        }
      }
    }
    agent.waitFor();
    seconds = (System.currentTimeMillis() - start) / 1000.0;
    if (result == null || result.path("is_error").asBoolean()) die("the run failed: see " + logs.resolve("stderr.txt"));
    usage = result.path("usage");                             // the final result holds the session totals
  }

  // 3. display: the four numbers
  public void display() {
    if (dry()) return;
    say("");
    say("Done.");
    say("");
    say("input tokens   " + input());
    say("output tokens  " + usage.path("output_tokens").asLong());
    say("tool calls     " + toolCalls);
    say(String.format("time taken     %.1f s", seconds));
  }

  // 4. teardown: stop the agent if still running, save the numbers next to the logs
  public void teardown() throws Exception {
    if (agent != null && agent.isAlive()) agent.destroy();
    if (dry() || usage == null) return;
    Map<String, Object> record = new LinkedHashMap<>();
    record.put("model", model);
    record.put("input_tokens", input());
    record.put("output_tokens", usage.path("output_tokens").asLong());
    record.put("tool_calls", toolCalls);
    record.put("seconds", seconds);
    record.put("usage", usage);
    json.writerWithDefaultPrettyPrinter().writeValue(logs.resolve("usage.json").toFile(), record);
  }

  long input() {
    return usage.path("input_tokens").asLong()
         + usage.path("cache_read_input_tokens").asLong()
         + usage.path("cache_creation_input_tokens").asLong();
  }

  static boolean dry() { return "1".equals(System.getenv("DRY")); }

  static final Path DATA = Path.of(System.getProperty("user.home"), "data", "sangamam");
  static final Path SOURCE = DATA.resolve("gson");

  // Remove one working copy (the agent's changes are saved as a patch first).
  public static void clean(String folder) throws Exception {
    Path code = Path.of("codebase", folder).toAbsolutePath();
    if (Files.isSymbolicLink(code)) { Files.delete(code); return; }
    if (!Files.exists(code)) return;
    String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
    Path backup = Files.createDirectories(DATA.resolve("backups")).resolve(folder + "-" + stamp + ".patch");
    git(code, backup, "diff", PIN, "--", "gson", "UserGuide.md");
    sh(DATA, "rm", "-rf", code.toString());
  }

  static void sh(Path dir, String... cmd) throws Exception { shEnv(dir, Map.of(), cmd); }
  static void shEnv(Path dir, Map<String, String> env, String... cmd) throws Exception {
    ProcessBuilder pb = new ProcessBuilder(cmd).directory(dir.toFile())
        .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD);
    pb.environment().putAll(env);
    if (pb.start().waitFor() != 0) die(String.join(" ", cmd) + " failed in " + dir);
  }

  // One line per tool call. Shell commands are hidden: in the ctx window they would name the tool.
  static String step(int n, JsonNode block) {
    String name = block.path("name").asText();
    JsonNode input = block.path("input");
    String target = "";
    if (input.hasNonNull("file_path")) target = Path.of(input.get("file_path").asText()).getFileName().toString();
    else if (input.hasNonNull("pattern")) target = input.get("pattern").asText();
    if (name.equals("Bash")) target = "";
    if (target.length() > 40) target = target.substring(0, 40);
    return String.format("  [%2d] %s %s", n, name, target).stripTrailing();
  }

  static void git(Path dir, Path output, String... args) throws Exception {
    List<String> cmd = new ArrayList<>(List.of("git"));
    cmd.addAll(List.of(args));
    ProcessBuilder pb = new ProcessBuilder(cmd).directory(dir.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
    pb.redirectOutput(output == null ? ProcessBuilder.Redirect.DISCARD : ProcessBuilder.Redirect.to(output.toFile()));
    if (pb.start().waitFor() != 0 && output == null) die("git " + String.join(" ", args) + " failed in " + dir);
  }

  public static void clearScreen() { System.out.print("\033[3J\033[H\033[2J"); }
  static void say(String s) { System.out.println(s); System.out.flush(); }
  static void die(String s) { System.err.println(s); System.exit(1); }
}
