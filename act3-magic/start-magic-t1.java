///usr/bin/env jbang "$0" "$@" ; exit $?
//SOURCES lib/Run.java
class StartMagicT1 {
    public static void main(String[] args) throws Exception {
        Run step = new Run("./target/release/pq-mvp", "--demo-insecure")
            .in("~/muthu/gitworkspace/postquant/mvp");

        step.setup();
        step.run();
        step.display();
        step.teardown();
    }
}
