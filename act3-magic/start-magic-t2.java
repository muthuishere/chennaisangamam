///usr/bin/env jbang "$0" "$@" ; exit $?
//SOURCES lib/Run.java
class StartMagicT2 {
    public static void main(String[] args) throws Exception {
        Run step = new Run("dmcp", "terminal", "status")
            .in("terminal2");

        step.setup();
        step.run();
        step.display();
        step.teardown();
    }
}
