//usr/bin/true; cd "$(dirname "$0")" && exec jbang "$(basename "$0")" "$@"
//SOURCES lib/Agent.java
class StartAct1 {
    public static void main(String[] args) throws Exception {
        Agent.reset("baseline");                       // sources back to the pinned commit
        Agent.reset("ctx");
        Agent.sideBySide("act1", "act1.tmuxp.yaml");   // terminal 1 left, terminal 2 right
    }
}
