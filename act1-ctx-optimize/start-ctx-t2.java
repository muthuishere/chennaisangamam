///usr/bin/env jbang "$0" "$@" ; exit $?
//SOURCES lib/Agent.java
class StartCtxT2 {
    public static void main(String[] args) throws Exception {
        Agent agent = new Agent("claude-sonnet-5-5")
            .task("Add GsonBuilder.setMaxNestingDepth(int) to Gson, from a 44 KB spec + a 1920x1080 diagram")
            .effort("medium")
            .in("ctx");

        agent.setup();
        agent.run();
        agent.check();
        agent.display();
        agent.teardown();
    }
}
