// Runs one command on stage in four steps: setup, run, display, teardown.
// Run from inside the act folder; .in() is a folder here, or a path starting with ~.
import java.nio.file.*;
import java.util.*;

public class Run {
  final List<String> cmd;
  String folder = ".";
  Path dir;
  Process process;
  int exitCode;
  double seconds;

  public Run(String... cmd) { this.cmd = List.of(cmd); }
  public Run in(String folder) { this.folder = folder; return this; }

  // 1. setup: find the folder, clear the screen, show the command
  public void setup() throws Exception {
    dir = folder.startsWith("~") ? Path.of(System.getProperty("user.home") + folder.substring(1))
                                 : Path.of(folder).toAbsolutePath();
    if (!Files.isDirectory(dir)) die("run this from inside the act folder (missing " + dir + ")");
    System.out.print("\033[3J\033[H\033[2J");
    say("$ " + String.join(" ", cmd.stream().map(s -> s.contains(" ") ? "\"" + s + "\"" : s).toList()));
    Thread.sleep(1000);
  }

  // 2. run: the command, attached to this terminal
  public void run() throws Exception {
    long start = System.currentTimeMillis();
    process = new ProcessBuilder(cmd).directory(dir.toFile()).inheritIO().start();
    exitCode = process.waitFor();
    seconds = (System.currentTimeMillis() - start) / 1000.0;
  }

  // 3. display: how long it took (and the exit code if it failed)
  public void display() {
    say("");
    if (exitCode != 0) say("exit code      " + exitCode);
    say(String.format("time taken     %.1f s", seconds));
  }

  // 4. teardown: stop the command if it is still running
  public void teardown() {
    if (process != null && process.isAlive()) process.destroy();
  }

  static void say(String s) { System.out.println(s); System.out.flush(); }
  static void die(String s) { System.err.println(s); System.exit(1); }
}
