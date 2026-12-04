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
  String effort = "medium";

  public Agent(String model) { this.model = model; }
  public Agent task(String task) { this.task = task; return this; }
  public Agent in(String folder) { this.folder = folder; return this; }
  public Agent effort(String effort) { this.effort = effort; return this; }

  // state shared by the four steps
  Path assets, code, work, settings, store, logs;
  Process agent;
  JsonNode usage;
  int toolCalls;
  String testsLine = "";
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
    say("Model: " + model + " · effort " + effort);
    say("");
    if (dry()) { say("[DRY] would copy " + SOURCE + " to " + code + " and run the model."); return; }

    long start = System.currentTimeMillis();
    if (Files.isDirectory(code.resolve(".git"))) {
      resetSources();                                          // reuse the copy: only the agent's edits go
    } else {
      clean(folder);
      Files.createDirectories(code.getParent());
      sh(DATA, "cp", "-R", SOURCE.toString(), code.toString());
    }
    if (folder.equals("ctx")) buildGraph();                    // fresh graph of the clean sources every run (a few seconds)
    if (folder.equals("ctx")) useCodeMode();
    if (!folder.equals("ctx") && !Files.exists(store)) Files.createFile(store);   // a file, not a folder: no graph for baseline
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
    shEnv(code, env, "ctx-optimize", "config", "input-compress", "image-max-edge", "640", "--project");   // 1920x1080 -> 640x360
  }

  // ctx only: install ctx-optimize's skill in the copy and point the agent at code mode
  void useCodeMode() throws Exception {
    Path skills = Files.createDirectories(code.resolve(".claude/skills"));
    sh(DATA, "rm", "-rf", skills.resolve("ctx-optimize").toString());
    sh(DATA, "cp", "-R", assets.resolve("ctx/skill").toString(), skills.resolve("ctx-optimize").toString());
  }

  // 2. run: start the agent and show one line per tool call until it finishes
  public void run() throws Exception {
    if (dry()) return;
    String prompt = Files.readString(assets.resolve("prompt.md"))
        .replace("{SPEC}", assets.resolve("spec.md").toString())
        .replace("{DIAGRAM}", assets.resolve("diagram.png").toString());
    if (folder.equals("ctx")) prompt += "\n" + Files.readString(assets.resolve("ctx/code-mode.md"));   // ctx: adopt Code Mode

    ProcessBuilder pb = new ProcessBuilder("claude", "-p", prompt, "--model", model, "--effort", effort,
        "--setting-sources", "project", "--settings", settings.toString(),
        "--tools", "Bash,Read,Edit,Write,Grep,Glob,Skill", "--strict-mcp-config",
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
    seconds = (System.currentTimeMillis() - start) / 1000.0;   // stop the clock at the final result
    agent.destroy();                                            // claude -p can linger for minutes after its result
    if (result == null || result.path("is_error").asBoolean()) die("the run failed: see " + logs.resolve("stderr.txt"));
    usage = result.path("usage");                             // the final result holds the session totals
  }

  // 3. check: run the full test suite
  public void check() throws Exception {
    if (dry()) return;
    say("");
    say("Checking: running the tests...");
    String out = capture(code, null, "bash", assets.resolve("tools/test.sh").toString(), ".");
    for (String l : out.split("\n")) if (l.startsWith("Tests run:")) testsLine = l;
    if (testsLine.isEmpty()) testsLine = out.contains("COMPILE FAILED") ? "does not compile" : "test run failed";

  }


  static String capture(Path dir, Map<String, String> env, String... cmd) throws Exception {
    ProcessBuilder pb = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true);
    if (env != null) pb.environment().putAll(env);
    Process p = pb.start();
    String out = new String(p.getInputStream().readAllBytes());
    p.waitFor();
    return out;
  }

  // 4. display: the four numbers
  public void display() {
    if (dry()) return;
    List<String[]> rows = new ArrayList<>();
    rows.add(new String[]{"Input tokens", String.format("%,d", input())});
    rows.add(new String[]{"Output tokens", String.format("%,d", usage.path("output_tokens").asLong())});
    rows.add(new String[]{"Tool calls", String.valueOf(toolCalls)});
    rows.add(new String[]{"Time taken", String.format("%.1f s", seconds)});
    if (!testsLine.isEmpty()) {
      rows.add(null);
      rows.add(new String[]{"Tests", testsSummary()});
    }
    table(folder.equals("ctx") ? "Terminal 2" : "Terminal 1", rows);
  }

  // "4,497 passed · 0 failed" from the JUnit summary line
  String testsSummary() {
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("Tests run: (\\d+), Failures: (\\d+)").matcher(testsLine);
    if (!m.find()) return testsLine;
    int run = Integer.parseInt(m.group(1)), failed = Integer.parseInt(m.group(2));
    return String.format("%,d passed · %d failed", run - failed, failed);
  }

  static void table(String title, List<String[]> rows) {
    int a = title.length(), b = 0;
    for (String[] r : rows) if (r != null) { a = Math.max(a, r[0].length()); b = Math.max(b, r[1].length()); }
    String top = "┌" + "─".repeat(a + 2) + "┬" + "─".repeat(b + 2) + "┐";
    String mid = "├" + "─".repeat(a + 2) + "┼" + "─".repeat(b + 2) + "┤";
    String bot = "└" + "─".repeat(a + 2) + "┴" + "─".repeat(b + 2) + "┘";
    say("");
    say(top);
    say(String.format("│ %-" + a + "s │ %" + b + "s │", title, ""));
    say(mid);
    for (String[] r : rows) say(r == null ? mid : String.format("│ %-" + a + "s │ %" + b + "s │", r[0], r[1]));
    say(bot);
  }

  // 5. teardown: stop the agent if still running, save the numbers next to the logs
  public void teardown() throws Exception {
    if (agent != null && agent.isAlive()) agent.destroy();
    if (dry() || usage == null) return;
    Map<String, Object> record = new LinkedHashMap<>();
    record.put("model", model);
    record.put("input_tokens", input());
    record.put("output_tokens", usage.path("output_tokens").asLong());
    record.put("tool_calls", toolCalls);
    record.put("seconds", seconds);
    record.put("tests", testsLine);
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

  // Save the agent's last edits as a patch, then put Gson's sources back to the pinned commit.
  // Only tracked sources change: ignored build output and the code graph are kept for reuse.
  void resetSources() throws Exception { reset(folder); }

  public static void reset(String folder) throws Exception {
    Path code = Path.of("codebase", folder).toAbsolutePath();
    if (!Files.exists(code.resolve(".git"))) return;
    String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
    Path backup = Files.createDirectories(DATA.resolve("backups")).resolve(folder + "-" + stamp + ".patch");
    git(code, backup, "diff", PIN, "--", "gson", "UserGuide.md");
    git(code, null, "checkout", "-q", PIN, "--", "gson", "UserGuide.md");
    git(code, null, "clean", "-fdq", "--", "gson", "UserGuide.md");
  }

  // Two empty panes side by side: resume the tmux session if it is already there, else start it from the tmuxp layout.
  public static void sideBySide(String session, String layout) throws Exception {
    boolean exists = new ProcessBuilder("tmux", "has-session", "-t", session).redirectErrorStream(true)
        .redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor() == 0;
    ProcessBuilder pb = exists ? new ProcessBuilder("tmux", "attach", "-t", session)
        : new ProcessBuilder("tmuxp", "load", "-y", Path.of(layout).toAbsolutePath().toString());
    pb.inheritIO().start().waitFor();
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
