import org.junit.runner.*; import org.junit.runner.notification.*; import java.nio.file.*; import java.util.*;
public class RunAll {
  public static void main(String[] a) throws Exception {
    List<Class<?>> cs = new ArrayList<>();
    for (String n : Files.readAllLines(Path.of(a[0]))) { try { Class<?> c = Class.forName(n); if (!java.lang.reflect.Modifier.isAbstract(c.getModifiers())) cs.add(c);} catch (Throwable t) {} }
    JUnitCore core = new JUnitCore();
    core.addListener(new RunListener() {
      Set<String> failed = new HashSet<>();
      public void testStarted(Description d) { }
      public void testFailure(Failure f) { failed.add(f.getDescription().getDisplayName()); System.out.println("FAILED  " + f.getDescription().getDisplayName() + " : " + String.valueOf(f.getMessage()).split("\n")[0]); }
      public void testFinished(Description d) { if (!failed.contains(d.getDisplayName())) System.out.println("PASSED  " + d.getDisplayName()); }
      public void testIgnored(Description d) { System.out.println("SKIPPED " + d.getDisplayName()); }
    });
    Result r = core.run(cs.toArray(new Class<?>[0]));
    System.out.println();
    System.out.println("Tests run: " + r.getRunCount() + ", Failures: " + r.getFailureCount() + ", Skipped: " + r.getIgnoreCount() + ", Time: " + r.getRunTime()/1000.0 + " s");
    System.out.println(r.wasSuccessful() ? "BUILD SUCCESS" : "BUILD FAILURE");
    System.exit(r.wasSuccessful() ? 0 : 1);
  }
}
