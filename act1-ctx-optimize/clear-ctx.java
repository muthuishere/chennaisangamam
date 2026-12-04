///usr/bin/env jbang "$0" "$@" ; exit $?
//SOURCES lib/Agent.java
class ClearCtx {
    public static void main(String[] args) throws Exception {
        Agent.clean("baseline");
        Agent.clean("ctx");
        Agent.clearScreen();
    }
}
