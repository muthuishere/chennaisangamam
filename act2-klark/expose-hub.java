///usr/bin/env jbang "$0" "$@" ; exit $?
//SOURCES lib/Run.java
// Check the hub, then print the hub link for the three act2 agents.
class ExposeHub {
    public static void main(String[] args) throws Exception {
        Run status = new Run("klark", "hub", "status");
        status.setup(); status.run(); status.display(); status.teardown();
        if (status.exitCode != 0) System.exit(status.exitCode);

        Run step = new Run("klark", "--session", "act2-klark", "expose", "url",
                "--agents", "company-design,hrms,cms");
        step.setup();
        step.run();
        step.display();
        step.teardown();
    }
}
