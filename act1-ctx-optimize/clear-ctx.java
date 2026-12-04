///usr/bin/env jbang "$0" "$@" ; exit $?
//SOURCES lib/Agent.java
class ClearCtx {
    public static void main(String[] args) throws Exception {
        Agent.reset("baseline");   // sources back to the pinned commit; the copy stays
        Agent.reset("ctx");
        Agent.clearScreen();
    }
}
