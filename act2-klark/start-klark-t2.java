///usr/bin/env jbang "$0" "$@" ; exit $?
//SOURCES lib/Run.java
class StartKlarkT2 {
    public static void main(String[] args) throws Exception {
        Run step = new Run("klark", "msg", "send", "--wait-reply", "60",
                "deemwar-one-os/kaveri-design-system",
                "What does the Customer Management screen need?")
            .in("terminal2");

        step.setup();
        step.run();
        step.display();
        step.teardown();
    }
}
